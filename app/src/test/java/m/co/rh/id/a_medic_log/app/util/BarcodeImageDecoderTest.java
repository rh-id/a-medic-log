package m.co.rh.id.a_medic_log.app.util;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.Result;
import com.google.zxing.common.BitMatrix;

import org.junit.Test;

import java.util.Random;

public class BarcodeImageDecoderTest {
    private static final int BLACK = 0xFF000000;
    private static final int WHITE = 0xFFFFFFFF;

    private static int[] toPixels(BitMatrix matrix) {
        int width = matrix.getWidth();
        int height = matrix.getHeight();
        int[] pixels = new int[width * height];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                pixels[y * width + x] = matrix.get(x, y) ? BLACK : WHITE;
            }
        }
        return pixels;
    }

    private static int[] rotate90(int[] pixels, int width, int height) {
        // transpose (90-degree rotation), the dimensions swap
        int[] rotated = new int[pixels.length];
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                rotated[x * height + y] = pixels[y * width + x];
            }
        }
        return rotated;
    }

    /**
     * zxing reports a leading-zero EAN-13 either as the full 13-digit code
     * or as its 12-digit UPC-A equivalent, both are the same code
     */
    private static boolean isExpectedEan13Text(String text) {
        return "0007812613053".equals(text)
                || "007812613053".equals(text);
    }

    @Test
    public void ean13Image_decodesToTheEncodedCode() throws Exception {
        BitMatrix matrix = new MultiFormatWriter().encode(
                "000781261305", BarcodeFormat.EAN_13, 400, 200);
        int[] pixels = toPixels(matrix);
        Result result = BarcodeImageDecoder.decode(
                pixels, matrix.getWidth(), matrix.getHeight());
        assertNotNull(result);
        assertTrue(isExpectedEan13Text(result.getText()));
    }

    @Test
    public void rotatedEan13Image_stillDecodes() throws Exception {
        BitMatrix matrix = new MultiFormatWriter().encode(
                "000781261305", BarcodeFormat.EAN_13, 400, 200);
        int width = matrix.getWidth();
        int height = matrix.getHeight();
        int[] rotated = rotate90(toPixels(matrix), width, height);
        Result result = BarcodeImageDecoder.decode(rotated, height, width);
        assertNotNull(result);
        assertTrue(isExpectedEan13Text(result.getText()));
    }

    @Test
    public void noiseImageWithoutBarcode_returnsNull() {
        Random random = new Random(42);
        int width = 300;
        int height = 200;
        int[] noise = new int[width * height];
        for (int i = 0; i < noise.length; i++) {
            noise[i] = random.nextBoolean() ? BLACK : WHITE;
        }
        assertNull(BarcodeImageDecoder.decode(noise, width, height));
    }

    @Test
    public void emptyAndDegenerateInput_returnsNullWithoutThrowing() {
        assertNull(BarcodeImageDecoder.decode(new int[0], 0, 0));
        // dimension/pixel-array mismatch must not throw either
        assertNull(BarcodeImageDecoder.decode(new int[10], 4, 4));
    }
}
