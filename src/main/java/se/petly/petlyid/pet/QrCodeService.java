package se.petly.petlyid.pet;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Map;

@Service
public class QrCodeService {

    /** Returns a PNG image of a QR code containing the given text (a URL). */
    public byte[] png(String text, int size) {
        try {
            BitMatrix matrix = new QRCodeWriter().encode(
                    text, BarcodeFormat.QR_CODE, size, size, Map.of(EncodeHintType.MARGIN, 1));
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            MatrixToImageWriter.writeToStream(matrix, "PNG", out);
            return out.toByteArray();
        } catch (WriterException | IOException e) {
            throw new IllegalStateException("Could not create QR code", e);
        }
    }

    /**
     * A QR code as SVG path data, one unit per module and no quiet zone (the page's
     * padding gives it one). Drawn inline on the page, so it needs no extra request.
     */
    public Svg svg(String text) {
        BitMatrix matrix;
        try {
            matrix = new QRCodeWriter().encode(
                    text, BarcodeFormat.QR_CODE, 0, 0, Map.of(EncodeHintType.MARGIN, 0));
        } catch (WriterException e) {
            throw new IllegalStateException("Could not create QR code", e);
        }
        int size = matrix.getWidth();
        StringBuilder path = new StringBuilder();
        for (int y = 0; y < size; y++) {
            int x = 0;
            while (x < size) {
                if (!matrix.get(x, y)) { x++; continue; }
                int start = x;
                while (x < size && matrix.get(x, y)) x++;
                // one rectangle for each run of dark modules in the row
                path.append('M').append(start).append(' ').append(y)
                    .append('h').append(x - start).append("v1h-").append(x - start).append('z');
            }
        }
        return new Svg(size, path.toString());
    }

    /** {@code size} modules wide and high; {@code path} is the d attribute of one path. */
    public record Svg(int size, String path) {}
}
