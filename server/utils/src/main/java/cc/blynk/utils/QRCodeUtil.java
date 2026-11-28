package cc.blynk.utils;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;

/**
 * Generates QR code images (black on white) with ZXing.
 *
 * Created by Gabriele Lauricella, 2026.
 */
public final class QRCodeUtil {

    private static final int DEFAULT_SIZE = 125;
    private static final int BLACK = 0x000000;
    private static final int WHITE = 0xFFFFFF;

    private QRCodeUtil() {
    }

    public static byte[] png(String text) {
        return png(text, DEFAULT_SIZE);
    }

    public static byte[] png(String text, int size) {
        return image(text, size, "png");
    }

    public static byte[] jpg(String text) {
        return jpg(text, DEFAULT_SIZE);
    }

    public static byte[] jpg(String text, int size) {
        return image(text, size, "jpg");
    }

    private static byte[] image(String text, int size, String format) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size);
            BufferedImage image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < matrix.getWidth(); x++) {
                for (int y = 0; y < matrix.getHeight(); y++) {
                    image.setRGB(x, y, matrix.get(x, y) ? BLACK : WHITE);
                }
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, format, out);
            return out.toByteArray();
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("Error generating QR code.", e);
        }
    }

}
