package se.petly.petlyid;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.client.j2se.BufferedImageLuminanceSource;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import se.petly.petlyid.pet.QrCodeService;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.util.Arrays;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * The start page shows a QR code instead of the paw. Scanning it must open the start page
 * itself, at the site's public address (app.base-url), so the test reads the code back,
 * drawn the cute way (round dots, rounded eyes, a paw in the middle).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StartPageQrTest {

    @Autowired MockMvc mvc;

    @Test
    void startPageQrCodeOpensTheStartPage() throws Exception {
        String page = mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        Matcher svg = Pattern.compile("<div class=\"hero-qr\">\\s*<svg[^>]*viewBox=\"0 0 (\\d+) \\1\"[^>]*>"
                + "<path class=\"qr-dots\" d=\"([^\"]+)\"/><path d=\"([^\"]+)\"/><path class=\"qr-paw\" d=\"([^\"]+)\"/></svg>")
                .matcher(page);
        assertThat(svg.find()).isTrue();

        QrCodeService.Svg qr = new QrCodeService.Svg(Integer.parseInt(svg.group(1)), svg.group(2), svg.group(3), svg.group(4));
        assertThat(decode(qr)).isEqualTo("http://localhost:5080/");
    }

    @Test
    void svgReadsBackAsTheSameText() throws Exception {
        for (String url : new String[] {"https://petlyid.se/", "https://petly-id.onrender.com/",
                "https://tags.a-longer-domain-for-pet-tags.example.se/"}) {
            QrCodeService.Svg svg = new QrCodeService().svg(url);
            assertThat(svg.paw()).isNotEmpty();
            assertThat(decode(svg)).isEqualTo(url);
        }
    }

    @Test
    void everyAddressLengthWithAPawStillScans() throws Exception {
        // the paw covers about a third of the width; check it at every QR size that gets one
        for (int length = 1; length <= 60; length++) {
            String url = "https://" + "p".repeat(length) + ".se/";
            QrCodeService.Svg svg = new QrCodeService().svg(url);
            assertThat(decode(svg)).as(url).isEqualTo(url);
        }
    }

    @Test
    void veryLongAddressGetsNoPawButStillScans() throws Exception {
        String url = "https://" + "x".repeat(150) + ".se/";
        QrCodeService.Svg svg = new QrCodeService().svg(url);
        assertThat(svg.paw()).isEmpty();
        assertThat(decode(svg)).isEqualTo(url);
    }

    /**
     * Draws the code the way the page does (same pinks, round dots, the paw on top) with a quiet
     * zone around it, and scans it.
     */
    private static String decode(QrCodeService.Svg svg) throws Exception {
        int scale = 12, margin = 4;
        int px = (svg.size() + 2 * margin) * scale;
        BufferedImage image = new BufferedImage(px, px, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        g.setColor(new Color(0xfde4ec)); // --pink-soft
        g.fillRect(0, 0, px, px);
        g.translate(margin * scale, margin * scale);
        g.scale(scale, scale);
        g.setColor(new Color(0x8f1146)); // --pink-ink

        // dots: "Mx yh0", drawn with round caps 0.86 wide
        Matcher dot = Pattern.compile("M([\\d.]+) ([\\d.]+)h0").matcher(svg.dots());
        int matched = 0;
        while (dot.find()) {
            matched += dot.group().length();
            double x = Double.parseDouble(dot.group(1)), y = Double.parseDouble(dot.group(2));
            g.fill(new Ellipse2D.Double(x - .43, y - .43, .86, .86));
        }
        assertThat(matched).isEqualTo(svg.dots().length());
        g.fill(parse(svg.eyes()));
        if (!svg.paw().isEmpty()) {
            g.setColor(new Color(0xf7b2c8)); // --pink, with a thin --pink-ink edge
            g.fill(parse(svg.paw()));
            g.setColor(new Color(0x8f1146));
            g.setStroke(new BasicStroke(.3f));
            g.draw(parse(svg.paw()));
        }
        g.dispose();
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        return new QRCodeReader().decode(bitmap).getText();
    }

    /** Reads SVG path data made of absolute M, L, Q, C and Z commands. */
    private static Path2D parse(String d) {
        Path2D path = new Path2D.Double();
        Matcher m = Pattern.compile("([MLQCZ])([^MLQCZ]*)").matcher(d);
        while (m.find()) {
            String args = m.group(2).trim();
            double[] n = args.isEmpty() ? new double[0]
                    : Arrays.stream(args.split(" ")).mapToDouble(Double::parseDouble).toArray();
            switch (m.group(1)) {
                case "M" -> path.moveTo(n[0], n[1]);
                case "L" -> path.lineTo(n[0], n[1]);
                case "Q" -> path.quadTo(n[0], n[1], n[2], n[3]);
                case "C" -> path.curveTo(n[0], n[1], n[2], n[3], n[4], n[5]);
                default -> path.closePath();
            }
        }
        return path;
    }
}
