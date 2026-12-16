package m.co.rh.id.a_medic_log.app.util;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.LuminanceSource;
import com.google.zxing.MultiFormatReader;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.common.GlobalHistogramBinarizer;
import com.google.zxing.common.HybridBinarizer;

import java.util.EnumMap;
import java.util.EnumSet;
import java.util.Map;

/**
 * Decodes a barcode from an in-memory image (the gallery path on the scan
 * page). Pure-Java core on an int[] pixel array, no android.graphics in the
 * API, so it stays JVM-unit-testable. A decoded photo is often taken
 * sideways: after the upright attempts the pixel array is rotated 90
 * degrees and both binarizers are retried. Never throws, null means no
 * barcode found.
 */
public final class BarcodeImageDecoder {

    private BarcodeImageDecoder() {
    }

    /**
     * Single source of truth for the supported barcode formats, shared by
     * the live camera analyzer (ScanMedicineCodePage) and this image
     * decoder so the accepted list can never drift apart.
     */
    public static Map<DecodeHintType, Object> buildHints() {
        Map<DecodeHintType, Object> hints = new EnumMap<>(DecodeHintType.class);
        hints.put(DecodeHintType.POSSIBLE_FORMATS, EnumSet.of(
                BarcodeFormat.EAN_13, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E,
                BarcodeFormat.EAN_8, BarcodeFormat.CODE_128, BarcodeFormat.ITF,
                BarcodeFormat.DATA_MATRIX));
        return hints;
    }

    public static Result decode(int[] pixels, int width, int height) {
        return decode(pixels, width, height, buildHints());
    }

    public static Result decode(int[] pixels, int width, int height,
                                Map<DecodeHintType, Object> hints) {
        try {
            // one reader for the whole attempt chain
            MultiFormatReader reader = new MultiFormatReader();
            reader.setHints(hints);
            RGBLuminanceSource source = new RGBLuminanceSource(width, height, pixels);
            Result result = tryBothBinarizers(reader, source);
            if (result == null) {
                // RGBLuminanceSource cannot rotate itself, rebuild from a
                // rotated pixel copy instead
                RGBLuminanceSource rotatedSource = new RGBLuminanceSource(
                        height, width, rotate90(pixels, width, height));
                result = tryBothBinarizers(reader, rotatedSource);
            }
            return result;
        } catch (Exception e) {
            // never leak a decode failure to the caller
            return null;
        }
    }

    private static Result tryBothBinarizers(MultiFormatReader reader,
                                            LuminanceSource source) {
        // hybrid first (better on photos), global histogram as the cheaper
        // fallback
        Result result = tryDecode(reader,
                new BinaryBitmap(new HybridBinarizer(source)));
        if (result == null) {
            result = tryDecode(reader,
                    new BinaryBitmap(new GlobalHistogramBinarizer(source)));
        }
        return result;
    }

    private static Result tryDecode(MultiFormatReader reader, BinaryBitmap bitmap) {
        try {
            return reader.decode(bitmap);
        } catch (NotFoundException e) {
            return null;
        } catch (Exception e) {
            // a binarizer/reader hiccup must not abort the remaining attempts
            return null;
        }
    }

    /**
     * 90-degree counter-clockwise rotation as a fresh pixel array, the new
     * dimensions are (height, width)
     */
    private static int[] rotate90(int[] pixels, int width, int height) {
        int[] rotated = new int[pixels.length];
        for (int row = 0; row < height; row++) {
            for (int col = 0; col < width; col++) {
                rotated[(width - 1 - col) * height + row] = pixels[row * width + col];
            }
        }
        return rotated;
    }
}
