package se.petly.petlyid.pet;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.google.zxing.qrcode.encoder.ByteMatrix;
import com.google.zxing.qrcode.encoder.Encoder;
import com.google.zxing.qrcode.encoder.QRCode;
import org.springframework.stereotype.Service;

import java.awt.Shape;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.PathIterator;
import java.awt.geom.RoundRectangle2D;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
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
     * The start page's QR code, drawn cute: round dots and rounded "eyes" in the corners.
     * One unit per module and no quiet zone (the page's circle gives it one).
     */
    public Svg svg(String text) {
        QRCode code;
        try {
            code = Encoder.encode(text, ErrorCorrectionLevel.M, Map.of());
        } catch (WriterException e) {
            throw new IllegalStateException("Could not create QR code", e);
        }
        ByteMatrix matrix = code.getMatrix();
        int size = matrix.getWidth();

        StringBuilder dots = new StringBuilder();
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean inEye = (x < 7 || x >= size - 7) && y < 7 || x < 7 && y >= size - 7;
                if (matrix.get(x, y) == 1 && !inEye) {
                    // a zero-length line with a round cap is a dot (stroke-linecap: round)
                    dots.append('M').append(x).append(".5 ").append(y).append(".5h0");
                }
            }
        }

        Area eyes = new Area();
        for (int[] at : new int[][] {{0, 0}, {size - 7, 0}, {0, size - 7}}) {
            Area ring = new Area(new RoundRectangle2D.Double(at[0], at[1], 7, 7, 4.4, 4.4));
            ring.subtract(new Area(new RoundRectangle2D.Double(at[0] + 1, at[1] + 1, 5, 5, 2.6, 2.6)));
            eyes.add(ring);
            eyes.add(new Area(new Ellipse2D.Double(at[0] + 2, at[1] + 2, 3, 3)));
        }

        return new Svg(size, dots.toString(), path(eyes));
    }

    /** A Java2D shape as SVG path data, using only the absolute commands M, L, Q, C and Z. */
    private static String path(Shape shape) {
        StringBuilder d = new StringBuilder();
        double[] c = new double[6];
        for (PathIterator it = shape.getPathIterator(null); !it.isDone(); it.next()) {
            int type = it.currentSegment(c);
            switch (type) {
                case PathIterator.SEG_MOVETO -> d.append('M');
                case PathIterator.SEG_LINETO -> d.append('L');
                case PathIterator.SEG_QUADTO -> d.append('Q');
                case PathIterator.SEG_CUBICTO -> d.append('C');
                default -> d.append('Z');
            }
            int points = switch (type) {
                case PathIterator.SEG_MOVETO, PathIterator.SEG_LINETO -> 1;
                case PathIterator.SEG_QUADTO -> 2;
                case PathIterator.SEG_CUBICTO -> 3;
                default -> 0;
            };
            for (int i = 0; i < points * 2; i++) {
                if (i > 0) d.append(' ');
                d.append(BigDecimal.valueOf(c[i]).setScale(2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString());
            }
        }
        return d.toString();
    }

    /**
     * {@code size} modules wide and high. {@code dots} is drawn as a stroke with round caps,
     * {@code eyes} is filled.
     */
    public record Svg(int size, String dots, String eyes) {}
}
