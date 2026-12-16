package m.co.rh.id.a_medic_log.app.provider.component;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Serializable;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import m.co.rh.id.a_medic_log.base.dao.DrugLookupCacheDao;
import m.co.rh.id.a_medic_log.base.entity.DrugLookupCache;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderValue;

/**
 * Owns the full drug lookup pipeline: toggle policy, cache, RxNorm network
 * (NLM RxNorm ndcstatus endpoint, keyless, US medicines). The lookup is
 * opt-in online: it only runs while the user keeps the online lookup switch
 * enabled. The endpoint carries no strength field, the strength is embedded
 * in the concept name text and parsed best-effort for display only.
 */
public class DrugLookupService {

    private static final String NDC_STATUS_URL =
            "https://rxnav.nlm.nih.gov/REST/ndcstatus.json?ndc=";
    private static final int CONNECT_TIMEOUT_MS = 10000;
    private static final int READ_TIMEOUT_MS = 10000;
    private static final long CACHE_RETENTION_MS = 90L * 24 * 60 * 60 * 1000;

    /**
     * GS1 FNC1 separator as decoded by zxing between GS1 element string parts
     */
    private static final char GS1_GROUP_SEPARATOR = '\u001D';
    private static final String GS1_AI_01 = "(01)";

    /**
     * Matches the strength inside an RxNorm concept name, e.g. the
     * "500 MG" (or "500 MG/5 ML") inside "amoxicillin 500 MG Oral Capsule".
     * Best-effort for display only.
     */
    private static final Pattern STRENGTH_PATTERN = Pattern.compile(
            "\\d+(?:\\.\\d+)?\\s*(?:MG|MCG|ML|G|UNT|MEQ|IU|ACTUAT|L|%)"
                    + "(?:\\s*/\\s*\\d+(?:\\.\\d+)?\\s*(?:MG|MCG|ML|G|UNT|MEQ|IU|ACTUAT|L))?");

    private final ProviderValue<DrugLookupCacheDao> mDrugLookupCacheDao;
    private final ProviderValue<AppSharedPreferences> mAppSharedPreferences;

    public DrugLookupService(Provider provider) {
        mDrugLookupCacheDao = provider.lazyGet(DrugLookupCacheDao.class);
        mAppSharedPreferences = provider.lazyGet(AppSharedPreferences.class);
    }

    /**
     * Single entry point for the whole pipeline, takes the RAW scanned or
     * typed code and normalizes it internally ({@link #normalizeToCandidates},
     * so every caller gets the identical candidate handling). Blocking, must
     * run on a background thread (the command wraps it in the shared
     * executor).
     */
    public LookupResult lookup(String code) {
        // defense vs stale UI: the opt-in switch may have changed since
        // the scan page was opened
        if (!mAppSharedPreferences.get().isOnlineLookupEnabled()) {
            return LookupResult.disabled();
        }
        List<String> ndc11Candidates = normalizeToCandidates(code);
        if (ndc11Candidates.isEmpty()) {
            return LookupResult.unmappable();
        }
        DrugLookupCacheDao drugLookupCacheDao = mDrugLookupCacheDao.get();
        // the cache is only a convenience, purge entries older than 90
        // days, this runs on cache hits too (cache-only users never
        // reach the network path below)
        drugLookupCacheDao.deleteOlderThan(
                System.currentTimeMillis() - CACHE_RETENTION_MS);
        // cache first, a repeat scan of the same package stays offline
        for (String ndc11 : ndc11Candidates) {
            DrugLookupCache cached = drugLookupCacheDao.findByNdc11(ndc11);
            if (cached != null) {
                return LookupResult.found(ndc11, cached.name, cached.strength, null);
            }
        }
        LookupResult result = lookupCandidates(ndc11Candidates);
        if (result.isFound()) {
            cacheLookupResult(drugLookupCacheDao, result);
        }
        return result;
    }

    /**
     * Normalizes a scanned barcode payload or a manually entered code into
     * NDC-11 candidates.
     *
     * @param rawCode raw decoded barcode text or a manually typed code
     * @return 0..3 NDC-11 candidates, empty when the code is not mappable to
     * a US medicine package code
     */
    public List<String> normalizeToCandidates(String rawCode) {
        List<String> candidates = new ArrayList<>();
        if (rawCode == null) {
            return candidates;
        }
        String cleaned = clean(rawCode);
        if (cleaned.isEmpty()) {
            return candidates;
        }
        String ndcDigits = parseRawNdcText(cleaned);
        if (ndcDigits != null) {
            addGtinCandidates(candidates, ndcDigits);
            return candidates;
        }
        String gtinDigits = extractGtinDigits(cleaned);
        if (gtinDigits != null) {
            addGtinCandidates(candidates, gtinDigits);
        }
        return candidates;
    }

    /**
     * Strips the GS1 FNC1 group separators (only the first element string
     * part can carry the AI (01) package code, the separators mark where the
     * following elements start) and the human-readable AI itself.
     */
    private static String clean(String scan) {
        String cleaned = scan.trim();
        int separatorIndex = cleaned.indexOf(GS1_GROUP_SEPARATOR);
        if (separatorIndex >= 0) {
            cleaned = cleaned.substring(0, separatorIndex);
        }
        if (cleaned.startsWith(GS1_AI_01)) {
            cleaned = cleaned.substring(GS1_AI_01.length());
        } else if (cleaned.length() == 16 && cleaned.startsWith("01")
                && isDigits(cleaned.substring(2))) {
            // raw AI (01) without parentheses, the AI is fixed length so the
            // 14 digits after it are the GTIN-14
            cleaned = cleaned.substring(2);
        }
        cleaned = cleaned.replace("-", "").replace(" ", "");
        return cleaned.trim();
    }

    /**
     * Medicine package labels often print the code as text, e.g. a Code128
     * carrying "NDC 0093-7146-98". Returns the digits (10 or 11) that follow
     * the "NDC" marker, or null when the code carries no such marker.
     */
    private static String parseRawNdcText(String cleaned) {
        // ROOT on purpose, the marker is plain ASCII
        int ndcIndex = cleaned.toUpperCase(Locale.ROOT).indexOf("NDC");
        if (ndcIndex < 0) {
            return null;
        }
        StringBuilder digits = new StringBuilder();
        for (int i = ndcIndex + 3; i < cleaned.length(); i++) {
            char c = cleaned.charAt(i);
            if (c >= '0' && c <= '9') {
                digits.append(c);
            }
        }
        String ndcDigits = digits.toString();
        if (ndcDigits.length() == 10 || ndcDigits.length() == 11) {
            return ndcDigits;
        }
        return null;
    }

    /**
     * Extracts the GTIN digits from an already cleaned scan, or null when the
     * scan carries no plain digit code.
     */
    private static String extractGtinDigits(String cleaned) {
        if (cleaned.isEmpty()) {
            return null;
        }
        if (!isDigits(cleaned)) {
            // e.g. "(01)0300937146988(10)ABC" where a leading digit run is
            // the code, anything else is not a plain code
            String leadingDigits = leadingDigits(cleaned);
            return leadingDigits.isEmpty() ? null : leadingDigits;
        }
        return cleaned;
    }

    private static String leadingDigits(String value) {
        StringBuilder digits = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                break;
            }
            digits.append(c);
        }
        return digits.toString();
    }

    /**
     * Maps a GTIN / plain NDC digit string onto NDC-11 candidates per the US
     * pharma GTIN construction.
     */
    private static void addGtinCandidates(List<String> candidates, String digits) {
        switch (digits.length()) {
            case 14:
                // GTIN-14 = indicator digit + "03" + NDC10 + check digit
                if (hasValidGtinCheckDigit(digits)
                        && digits.charAt(1) == '0' && digits.charAt(2) == '3') {
                    addNdc10Candidates(candidates, digits.substring(3, 13));
                }
                break;
            case 13:
                // EAN-13; a leading zero is a UPC-A in its 13-digit form
                if (hasValidGtinCheckDigit(digits) && digits.charAt(0) == '0') {
                    addGtinCandidates(candidates, digits.substring(1));
                }
                break;
            case 12:
                // UPC-A = number system + NDC10 + check digit, the number
                // system 3 marks the US pharma construction, number system 0
                // is the legacy construction where the NDC10 has the fixed
                // 5-4-1 layout (labeler-product-package) and the NDC-11 is
                // the zero number system digit + the NDC10
                if (hasValidGtinCheckDigit(digits)) {
                    char numberSystem = digits.charAt(0);
                    if (numberSystem == '3') {
                        addNdc10Candidates(candidates, digits.substring(1, 11));
                    } else if (numberSystem == '0') {
                        candidates.add(digits.substring(0, 11));
                    }
                }
                break;
            case 8:
                // UPC-E = number system + 6 data digits + check digit,
                // expand back to UPC-A first
                if (digits.charAt(0) == '0') {
                    addGtinCandidates(candidates, expandUpcE(digits));
                }
                break;
            case 11:
                // already an NDC-11
                candidates.add(digits);
                break;
            case 10:
                // plain NDC-10 as printed on the label
                addNdc10Candidates(candidates, digits);
                break;
            default:
                break;
        }
    }

    /**
     * Emits the three zero-padded NDC-11 interpretations of an ambiguous
     * 10-digit NDC: the 10-digit segments (4-4-2, 5-3-2, 5-4-1) are each
     * zero-padded to the NDC-11 layout (5-4-2).
     */
    private static void addNdc10Candidates(List<String> candidates, String ndc10) {
        // 4-4-2: label code padded to 5 digits
        candidates.add(padLeft(ndc10.substring(0, 4), 5)
                + ndc10.substring(4, 8)
                + ndc10.substring(8));
        // 5-3-2: product code padded to 4 digits
        candidates.add(ndc10.substring(0, 5)
                + padLeft(ndc10.substring(5, 8), 4)
                + ndc10.substring(8));
        // 5-4-1: package code padded to 2 digits
        candidates.add(ndc10.substring(0, 5)
                + ndc10.substring(5, 9)
                + padLeft(ndc10.substring(9), 2));
    }

    /**
     * Expands an 8-digit UPC-E into its 12-digit UPC-A equivalent. Port of
     * the zero-suppression rules zxing uses (the 6th data digit determines
     * where the manufacturer/item digits are compressed).
     */
    private static String expandUpcE(String upce) {
        char d1 = upce.charAt(1);
        char d2 = upce.charAt(2);
        char d3 = upce.charAt(3);
        char d4 = upce.charAt(4);
        char d5 = upce.charAt(5);
        char d6 = upce.charAt(6);
        StringBuilder result = new StringBuilder(12);
        result.append(upce.charAt(0));
        switch (d6) {
            case '0':
            case '1':
            case '2':
                result.append(d1).append(d2).append(d6)
                        .append("0000").append(d3).append(d4).append(d5);
                break;
            case '3':
                result.append(d1).append(d2).append(d3)
                        .append("00000").append(d4).append(d5);
                break;
            case '4':
                result.append(d1).append(d2).append(d3).append(d4)
                        .append("00000").append(d5);
                break;
            default:
                result.append(d1).append(d2).append(d3).append(d4).append(d5)
                        .append("0000").append(d6);
                break;
        }
        result.append(upce.charAt(7));
        return result.toString();
    }

    /**
     * GTIN mod-10 check digit validation, shared by UPC-E (on its expanded
     * UPC-A), UPC-A, EAN-13 and GTIN-14.
     */
    private static boolean hasValidGtinCheckDigit(String digits) {
        int sum = 0;
        int weight = 3;
        for (int i = digits.length() - 2; i >= 0; i--) {
            sum += (digits.charAt(i) - '0') * weight;
            weight = weight == 3 ? 1 : 3;
        }
        int checkDigit = (10 - (sum % 10)) % 10;
        return checkDigit == digits.charAt(digits.length() - 1) - '0';
    }

    private static boolean isDigits(String value) {
        if (value.isEmpty()) {
            return false;
        }
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c < '0' || c > '9') {
                return false;
            }
        }
        return true;
    }

    private static String padLeft(String value, int length) {
        StringBuilder padded = new StringBuilder(length);
        for (int i = value.length(); i < length; i++) {
            padded.append('0');
        }
        return padded.append(value).toString();
    }

    /**
     * Tries the given NDC-11 candidates in order, the first candidate with a
     * mapped concept wins.
     */
    private LookupResult lookupCandidates(List<String> ndc11Candidates) {
        LookupResult unknownResult = null;
        LookupResult errorResult = null;
        for (String ndc11 : ndc11Candidates) {
            LookupResult result = lookupNdc11(ndc11);
            if (result.isFound()) {
                return result;
            }
            switch (result.getKind()) {
                case OFFLINE:
                    // the network is down, the remaining candidates cannot
                    // succeed either
                    return result;
                case UNKNOWN:
                    if (unknownResult == null) {
                        unknownResult = result;
                    }
                    break;
                default:
                    if (errorResult == null) {
                        errorResult = result;
                    }
                    break;
            }
        }
        // a definitive no-match beats a transport error on another candidate
        if (unknownResult != null) {
            return unknownResult;
        }
        if (errorResult != null) {
            return errorResult;
        }
        return LookupResult.unmappable();
    }

    private LookupResult lookupNdc11(String ndc11) {
        HttpURLConnection connection = null;
        try {
            URL url = new URL(NDC_STATUS_URL + ndc11);
            connection = (HttpURLConnection) url.openConnection();
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setRequestProperty("Accept", "application/json");
            int statusCode = connection.getResponseCode();
            if (statusCode == HttpURLConnection.HTTP_NOT_FOUND) {
                // the endpoint answers 404 for an unknown NDC
                return LookupResult.unknown();
            }
            if (statusCode < HttpURLConnection.HTTP_OK
                    || statusCode >= HttpURLConnection.HTTP_MULT_CHOICE) {
                return LookupResult.error();
            }
            return parseNdcStatus(ndc11, readStream(connection.getInputStream()));
        } catch (UnknownHostException e) {
            // DNS resolution failed without the network state permission,
            // this is the closest offline signal available
            return LookupResult.offline();
        } catch (IOException | JSONException e) {
            return LookupResult.error();
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private LookupResult parseNdcStatus(String ndc11, String body) throws JSONException {
        JSONObject root = new JSONObject(body);
        JSONObject ndcStatus = root.optJSONObject("ndcStatus");
        if (ndcStatus == null) {
            return LookupResult.unknown();
        }
        String conceptName = ndcStatus.optString("conceptName", "");
        String rxcui = ndcStatus.optString("rxcui", "");
        if (conceptName.isEmpty() || rxcui.isEmpty()) {
            return LookupResult.unknown();
        }
        return LookupResult.found(ndc11, conceptName, parseStrength(conceptName), rxcui);
    }

    /**
     * Best-effort strength parsed out of the concept name text for display,
     * null when the name carries none.
     */
    public static String parseStrength(String conceptName) {
        if (conceptName == null || conceptName.isEmpty()) {
            return null;
        }
        Matcher matcher = STRENGTH_PATTERN.matcher(conceptName);
        if (matcher.find()) {
            return matcher.group().toUpperCase(Locale.US);
        }
        return null;
    }

    private static String readStream(InputStream inputStream) throws IOException {
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(inputStream, StandardCharsets.UTF_8));
        StringBuilder body = new StringBuilder();
        String line;
        while ((line = reader.readLine()) != null) {
            body.append(line);
        }
        return body.toString();
    }

    private void cacheLookupResult(DrugLookupCacheDao drugLookupCacheDao,
                                   LookupResult result) {
        DrugLookupCache drugLookupCache = new DrugLookupCache();
        drugLookupCache.ndc11 = result.getMatchedNdc();
        drugLookupCache.name = result.getName();
        drugLookupCache.strength = result.getStrength();
        drugLookupCache.lastLookedUpDateTime = new Date();
        drugLookupCacheDao.upsert(drugLookupCache);
    }

    /**
     * Outcome of a lookup, {@link #mKind} tells a found result from the
     * failure kinds the UI reports.
     */
    public static class LookupResult implements Serializable {
        public enum Kind {
            FOUND, UNKNOWN, OFFLINE, ERROR, DISABLED, UNMAPPABLE
        }

        private final Kind mKind;
        private final String mMatchedNdc;
        private final String mName;
        private final String mStrength;
        private final String mRxcui;

        private LookupResult(Kind kind, String matchedNdc,
                             String name, String strength, String rxcui) {
            mKind = kind;
            mMatchedNdc = matchedNdc;
            mName = name;
            mStrength = strength;
            mRxcui = rxcui;
        }

        public static LookupResult found(String matchedNdc, String name,
                                         String strength, String rxcui) {
            return new LookupResult(Kind.FOUND, matchedNdc, name, strength, rxcui);
        }

        public static LookupResult unknown() {
            return new LookupResult(Kind.UNKNOWN, null, null, null, null);
        }

        public static LookupResult offline() {
            return new LookupResult(Kind.OFFLINE, null, null, null, null);
        }

        public static LookupResult error() {
            return new LookupResult(Kind.ERROR, null, null, null, null);
        }

        public static LookupResult disabled() {
            return new LookupResult(Kind.DISABLED, null, null, null, null);
        }

        public static LookupResult unmappable() {
            return new LookupResult(Kind.UNMAPPABLE, null, null, null, null);
        }

        public Kind getKind() {
            return mKind;
        }

        public boolean isFound() {
            return mKind == Kind.FOUND;
        }

        /**
         * The NDC-11 the concept was matched on, null when not found
         */
        public String getMatchedNdc() {
            return mMatchedNdc;
        }

        /**
         * RxNorm concept name, e.g. "amoxicillin 500 MG Oral Capsule"
         */
        public String getName() {
            return mName;
        }

        /**
         * best-effort strength for display, e.g. "500 MG", nullable
         */
        public String getStrength() {
            return mStrength;
        }

        /**
         * RxNorm rxcui of the matched concept, null on a cache hit
         */
        public String getRxcui() {
            return mRxcui;
        }
    }
}
