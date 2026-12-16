package m.co.rh.id.a_medic_log.app.provider.component;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import androidx.room.Room;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Date;
import java.util.List;

import m.co.rh.id.a_medic_log.base.AppDatabase;
import m.co.rh.id.a_medic_log.base.dao.DrugLookupCacheDao;
import m.co.rh.id.a_medic_log.base.entity.DrugLookupCache;
import m.co.rh.id.a_medic_log.base.provider.BaseProviderModule;
import m.co.rh.id.a_medic_log.base.room.converter.LinkedHashSetConverter;
import m.co.rh.id.alogger.ILogger;
import m.co.rh.id.aprovider.Provider;
import m.co.rh.id.aprovider.ProviderModule;
import m.co.rh.id.aprovider.ProviderRegistry;

/**
 * Instrumented tests for the drug lookup service: the code normalization
 * (ported from the removed NdcCodeTest) plus the offline-deterministic
 * pipeline cases. No test asserts a live RxNorm network result, the network
 * answers are nondeterministic in CI; the cache case seeds a name RxNorm
 * would never return, so a regressed cache-first that slips through to the
 * network fails loudly instead of passing by luck.
 */
@RunWith(AndroidJUnit4.class)
public class DrugLookupServiceTest {

    // worked example: NDC 0093-7146-98 -> package EAN-13 030093714698C (C=8)
    // -> NDC10 0093714698 -> the three zero-padded NDC-11 interpretations
    private static final String[] NDC_0093_7146_98_CANDIDATES = {
            "00093714698", // 4-4-2
            "00937014698", // 5-3-2
            "00937146908", // 5-4-1
    };

    private Provider mProvider;
    private DrugLookupService mService;
    private AppSharedPreferences mPreferences;
    private DrugLookupCacheDao mDrugLookupCacheDao;

    @Before
    public void init() {
        mProvider = Provider.createProvider(
                InstrumentationRegistry.getInstrumentation().getTargetContext(),
                new TestProviderModule());
        mService = new DrugLookupService(mProvider);
        mPreferences = mProvider.get(AppSharedPreferences.class);
        mDrugLookupCacheDao = mProvider.get(DrugLookupCacheDao.class);
    }

    @After
    public void cleanup() {
        mProvider.dispose();
    }

    private static void assertCandidates(List<String> actual, String... expected) {
        assertEquals(expected.length, actual.size());
        for (int i = 0; i < expected.length; i++) {
            assertEquals(expected[i], actual.get(i));
        }
    }

    @Test
    public void ean13_fromNdcPackage_mapsToThreeNdc11Candidates() {
        assertCandidates(mService.normalizeToCandidates("0300937146988"),
                NDC_0093_7146_98_CANDIDATES);
    }

    @Test
    public void upca_fromNdcPackage_mapsToThreeNdc11Candidates() {
        assertCandidates(mService.normalizeToCandidates("300937146988"),
                NDC_0093_7146_98_CANDIDATES);
    }

    @Test
    public void gtin14_withIndicatorDigit_mapsToThreeNdc11Candidates() {
        assertCandidates(mService.normalizeToCandidates("10300937146985"),
                NDC_0093_7146_98_CANDIDATES);

        // indicator digit 0
        assertCandidates(mService.normalizeToCandidates("00300937146988"),
                NDC_0093_7146_98_CANDIDATES);
    }

    @Test
    public void gs1ElementString_withFnc1Separator_mapsToThreeNdc11Candidates() {
        // zxing decodes the GS1 FNC1 as \u001D between element strings
        List<String> candidates =
                mService.normalizeToCandidates("0110300937146985\u001D10B1234");
        assertCandidates(candidates, NDC_0093_7146_98_CANDIDATES);
    }

    @Test
    public void gs1HumanReadable_ai01Prefix_mapsToThreeNdc11Candidates() {
        assertCandidates(mService.normalizeToCandidates("(01)10300937146985"),
                NDC_0093_7146_98_CANDIDATES);

        assertCandidates(mService.normalizeToCandidates("0110300937146985"),
                NDC_0093_7146_98_CANDIDATES);
    }

    @Test
    public void code128_withRawNdcText_mapsToThreeNdc11Candidates() {
        assertCandidates(mService.normalizeToCandidates("NDC0093-7146-98"),
                NDC_0093_7146_98_CANDIDATES);

        assertCandidates(mService.normalizeToCandidates("NDC 0093-7146-98"),
                NDC_0093_7146_98_CANDIDATES);
    }

    @Test
    public void code128_withRawElevenDigitNdcText_mapsToSingleCandidate() {
        List<String> candidates = mService.normalizeToCandidates("NDC00093-7146-98");
        assertEquals(1, candidates.size());
        assertEquals("00093714698", candidates.get(0));
    }

    @Test
    public void alreadyElevenDigitNdc_isPassedThrough() {
        List<String> candidates = mService.normalizeToCandidates("00093714698");
        assertEquals(1, candidates.size());
        assertEquals("00093714698", candidates.get(0));
    }

    @Test
    public void tenDigitNdc_producesAllThreeInterpretations() {
        assertCandidates(mService.normalizeToCandidates("0093714698"),
                NDC_0093_7146_98_CANDIDATES);
    }

    @Test
    public void upcE_expandsThroughLegacyUpcaConstruction() {
        // UPC-E 06512343 expands to UPC-A 065120000033 = "0" + NDC10
        // 6512000003 (5-4-1) + check digit, the NDC-11 is "0" + NDC10
        List<String> candidates = mService.normalizeToCandidates("06512343");
        assertEquals(1, candidates.size());
        assertEquals("06512000003", candidates.get(0));
    }

    @Test
    public void upca_withLegacyZeroPrefix_mapsToSingleNdc11() {
        List<String> candidates = mService.normalizeToCandidates("065120000033");
        assertEquals(1, candidates.size());
        assertEquals("06512000003", candidates.get(0));
    }

    @Test
    public void retailUpc_isUnmappable() {
        // retail EAN-13 (non-0/3 pharma construction)
        assertEquals(0, mService.normalizeToCandidates("5901234123457").size());
        // retail UPC-A number system 7, valid check digit so the check-digit
        // branch passes and the number-system rejection is what maps nothing
        assertEquals(0, mService.normalizeToCandidates("725272730706").size());
    }

    @Test
    public void invalidCheckDigit_isUnmappable() {
        assertEquals(0, mService.normalizeToCandidates("0300937146980").size());
    }

    @Test
    public void garbageInput_isUnmappable() {
        assertEquals(0, mService.normalizeToCandidates(null).size());
        assertEquals(0, mService.normalizeToCandidates("").size());
        assertEquals(0, mService.normalizeToCandidates("   ").size());
        assertEquals(0, mService.normalizeToCandidates("hello world").size());
        assertEquals(0, mService.normalizeToCandidates("12345").size());
        List<String> candidates = mService.normalizeToCandidates("(01)10ABC123");
        assertEquals(0, candidates.size());
    }

    @Test
    public void lookup_toggleOff_returnsDisabled() {
        mPreferences.setOnlineLookupEnabled(false);
        DrugLookupService.LookupResult result = mService.lookup("0300937146988");
        assertEquals(DrugLookupService.LookupResult.Kind.DISABLED,
                result.getKind());
    }

    @Test
    public void lookup_preSeededCache_returnsFoundWithoutNetwork() {
        mPreferences.setOnlineLookupEnabled(true);
        DrugLookupCache cached = new DrugLookupCache();
        cached.ndc11 = "00093714698";
        // a name RxNorm would never return, so a regressed cache-first that
        // slips through to the network fails this assertion loudly
        cached.name = "cache-only amoxicillin 500 MG Oral Capsule";
        cached.strength = "500 MG";
        cached.lastLookedUpDateTime = new Date();
        mDrugLookupCacheDao.upsert(cached);

        DrugLookupService.LookupResult result = mService.lookup("0300937146988");
        assertTrue(result.isFound());
        assertEquals("00093714698", result.getMatchedNdc());
        assertEquals("cache-only amoxicillin 500 MG Oral Capsule", result.getName());
        assertEquals("500 MG", result.getStrength());
    }

    @Test
    public void lookup_unmappableCode_returnsUnmappable() {
        mPreferences.setOnlineLookupEnabled(true);
        DrugLookupService.LookupResult result = mService.lookup("5901234123457");
        assertEquals(DrugLookupService.LookupResult.Kind.UNMAPPABLE,
                result.getKind());
    }

    /**
     * Provider module for the lookup service instrumented tests: real base
     * components (executor, main handler, logger) around an in-memory
     * database and the real preferences on the app target context. The whole
     * graph is released with provider.dispose().
     */
    static class TestProviderModule implements ProviderModule {

        private volatile AppDatabase mAppDatabase;

        @Override
        public void provides(ProviderRegistry providerRegistry, Provider provider) {
            providerRegistry.registerModule(new BaseProviderModule());
            providerRegistry.registerAsync(AppDatabase.class, () -> {
                AppDatabase appDatabase = Room.inMemoryDatabaseBuilder(
                                provider.getContext(), AppDatabase.class)
                        .addTypeConverter(new LinkedHashSetConverter(
                                provider.get(ILogger.class)))
                        .allowMainThreadQueries()
                        .build();
                mAppDatabase = appDatabase;
                return appDatabase;
            });
            // register the Dao separately to decouple from AppDatabase,
            // mirrors the DatabaseProviderModule registration
            providerRegistry.registerAsync(DrugLookupCacheDao.class,
                    () -> provider.get(AppDatabase.class).drugLookupCacheDao());
            providerRegistry.registerAsync(AppSharedPreferences.class,
                    () -> new AppSharedPreferences(provider));
        }

        @Override
        public void dispose(Provider provider) {
            AppDatabase appDatabase = mAppDatabase;
            if (appDatabase != null) {
                appDatabase.close();
            }
        }
    }
}
