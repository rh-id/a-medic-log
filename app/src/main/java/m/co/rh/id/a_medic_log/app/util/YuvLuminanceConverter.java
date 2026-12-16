package m.co.rh.id.a_medic_log.app.util;

import android.annotation.SuppressLint;

import androidx.annotation.Nullable;
import androidx.camera.core.ImageProxy;

import com.google.zxing.PlanarYUVLuminanceSource;

import java.nio.ByteBuffer;

/**
 * Converts a CameraX {@link ImageProxy} frame (YUV_420_888) into a zxing
 * luminance source. Only the Y plane is needed for barcode decoding, the
 * frame is rotated to the upright orientation and a centered crop window is
 * applied. The image proxy is ALWAYS closed, the caller must not close it.
 */
public final class YuvLuminanceConverter {

    private YuvLuminanceConverter() {
    }

    /**
     * @param cropWidthFraction  width of the centered crop window relative to
     *                           the upright frame width (0..1]
     * @param cropHeightFraction height of the centered crop window relative
     *                           to the upright frame height (0..1]
     * @return the luminance source for the crop window, or null when the
     * frame carries no usable Y plane
     */
    @Nullable
    @SuppressLint("UnsafeOptInUsageError")
    public static PlanarYUVLuminanceSource convert(ImageProxy imageProxy,
                                                   float cropWidthFraction,
                                                   float cropHeightFraction) {
        try {
            ImageProxy.PlaneProxy[] planes = imageProxy.getPlanes();
            if (planes == null || planes.length == 0) {
                return null;
            }
            ImageProxy.PlaneProxy yPlane = planes[0];
            int sensorWidth = imageProxy.getWidth();
            int sensorHeight = imageProxy.getHeight();
            int rotationDegrees = imageProxy.getImageInfo().getRotationDegrees();
            // rotating 90/270 swaps the frame dimensions
            boolean rotated = rotationDegrees == 90 || rotationDegrees == 270;
            int dataWidth = rotated ? sensorHeight : sensorWidth;
            int dataHeight = rotated ? sensorWidth : sensorHeight;

            ByteBuffer yBuffer = yPlane.getBuffer();
            yBuffer.rewind();
            int rowStride = yPlane.getRowStride();
            int pixelStride = yPlane.getPixelStride();

            // tightly packed copy of the sensor Y plane (rowStride may carry
            // padding the luminance source must not see)
            byte[] sensorY = new byte[sensorWidth * sensorHeight];
            if (pixelStride == 1) {
                for (int row = 0; row < sensorHeight; row++) {
                    yBuffer.position(row * rowStride);
                    yBuffer.get(sensorY, row * sensorWidth, sensorWidth);
                }
            } else {
                for (int row = 0; row < sensorHeight; row++) {
                    for (int col = 0; col < sensorWidth; col++) {
                        sensorY[row * sensorWidth + col] =
                                yBuffer.get(row * rowStride + col * pixelStride);
                    }
                }
            }

            byte[] luminance = new byte[dataWidth * dataHeight];
            switch (rotationDegrees) {
                case 90:
                    // 90 degrees clockwise: upright(row, col) = sensor(height-1-col, row)
                    for (int row = 0; row < dataHeight; row++) {
                        for (int col = 0; col < dataWidth; col++) {
                            luminance[row * dataWidth + col] =
                                    sensorY[(sensorHeight - 1 - col) * sensorWidth + row];
                        }
                    }
                    break;
                case 180:
                    for (int row = 0; row < dataHeight; row++) {
                        int sensorRow = sensorHeight - 1 - row;
                        for (int col = 0; col < dataWidth; col++) {
                            luminance[row * dataWidth + col] =
                                    sensorY[sensorRow * sensorWidth + (sensorWidth - 1 - col)];
                        }
                    }
                    break;
                case 270:
                    // 90 degrees counter-clockwise: upright(row, col) = sensor(col, width-1-row)
                    for (int row = 0; row < dataHeight; row++) {
                        for (int col = 0; col < dataWidth; col++) {
                            luminance[row * dataWidth + col] =
                                    sensorY[col * sensorWidth + (sensorWidth - 1 - row)];
                        }
                    }
                    break;
                default:
                    for (int row = 0; row < dataHeight; row++) {
                        for (int col = 0; col < dataWidth; col++) {
                            luminance[row * dataWidth + col] = sensorY[row * sensorWidth + col];
                        }
                    }
                    break;
            }

            int cropWidth = Math.min(dataWidth,
                    Math.max(1, (int) (dataWidth * cropWidthFraction)));
            int cropHeight = Math.min(dataHeight,
                    Math.max(1, (int) (dataHeight * cropHeightFraction)));
            int cropLeft = (dataWidth - cropWidth) / 2;
            int cropTop = (dataHeight - cropHeight) / 2;
            return new PlanarYUVLuminanceSource(luminance, dataWidth, dataHeight,
                    cropLeft, cropTop, cropWidth, cropHeight, false);
        } finally {
            imageProxy.close();
        }
    }
}
