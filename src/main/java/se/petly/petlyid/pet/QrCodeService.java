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
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.geom.PathIterator;
import java.awt.geom.Rectangle2D;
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
     * The start page's QR code, drawn cute: round dots, rounded "eyes" in the corners and a
     * paw cut out of the middle. One unit per module and no quiet zone (the page's circle gives it one).
     * The paw removes a few modules, so the code uses the highest error correction (H, 30%).
     */
    public Svg svg(String text) {
        QRCode code;
        try {
            // at least version 5 (37 x 37): more, smaller dots, so the paw cut out of them has
            // enough detail to read as a paw
            code = Encoder.encode(text, ErrorCorrectionLevel.H, Map.of(EncodeHintType.QR_VERSION, 5));
        } catch (WriterException tooLongForVersion5) {
            try {
                code = Encoder.encode(text, ErrorCorrectionLevel.H, Map.of());
            } catch (WriterException e) {
                throw new IllegalStateException("Could not create QR code", e);
            }
        }
        ByteMatrix matrix = code.getMatrix();
        int size = matrix.getWidth();
        // a paw cut out of the middle, as negative space: about a third of the width. From
        // version 7 the middle holds an alignment pattern, so no paw there.
        int pawSize = size < 45 ? (int) (size * .36) | 1 : 0;
        Area paw = new Area();
        if (pawSize > 0) {
            // the same paw that used to be on the start page, scaled to fill a square in the middle
            Area shape = pawShape();
            Rectangle2D bounds = shape.getBounds2D();
            double scale = pawSize / Math.max(bounds.getWidth(), bounds.getHeight());
            AffineTransform fit = new AffineTransform();
            fit.translate(size / 2.0, size / 2.0);
            fit.scale(scale, scale);
            fit.translate(-bounds.getCenterX(), -bounds.getCenterY());
            paw = shape.createTransformedArea(fit);
        }

        StringBuilder dots = new StringBuilder();
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean inEye = (x < 7 || x >= size - 7) && y < 7 || x < 7 && y >= size - 7;
                // leave out the dots the paw would mostly cover, and draw every dot right around
                // it (error correction covers both). The paw is drawn on top in the background
                // colour, which cuts the dots on its edge, so its outline is crisp.
                boolean inPaw = paw.contains(x + .5, y + .5);
                boolean aroundPaw = !inPaw && paw.intersects(x - .3, y - .3, 1.6, 1.6);
                if ((matrix.get(x, y) == 1 || aroundPaw) && !inEye && !inPaw) {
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

        return new Svg(size, dots.toString(), path(eyes), path(paw));
    }

    private static Area pawShape() {
        Path2D pad = new Path2D.Double();
        pad.moveTo(12, 11.5);
        pad.curveTo(8.8, 11.5, 5.5, 15.1, 5.5, 17.9);
        pad.curveTo(5.5, 19.8, 6.9, 20.9, 8.8, 20.9);
        pad.curveTo(10.1, 20.9, 11, 20.1, 12, 20.1);
        pad.curveTo(13, 20.1, 13.9, 20.9, 15.2, 20.9);
        pad.curveTo(17.1, 20.9, 18.5, 19.8, 18.5, 17.9);
        pad.curveTo(18.5, 15.1, 15.2, 11.5, 12, 11.5);
        pad.closePath();
        Area paw = new Area(pad);
        paw.add(toe(5.2, 9.2, 2.3, 2.9, -20));
        paw.add(toe(12, 5.2, 2.4, 3, 0));
        paw.add(toe(18.8, 9.2, 2.3, 2.9, 20));
        return paw;
    }

    private static Area toe(double cx, double cy, double rx, double ry, double degrees) {
        Area toe = new Area(new Ellipse2D.Double(cx - rx, cy - ry, 2 * rx, 2 * ry));
        return toe.createTransformedArea(AffineTransform.getRotateInstance(Math.toRadians(degrees), cx, cy));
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
     * {@code eyes} is filled. {@code paw} is filled in the background colour on top, so it
     * reads as a paw-shaped hole (empty when the code is too big for a paw).
     */
    public record Svg(int size, String dots, String eyes, String paw) {}
}
