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

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * The start page shows a QR code instead of the paw. Scanning it must open the start page
 * itself, at the site's public address (app.base-url), so the test reads the code back.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class StartPageQrTest {

    @Autowired MockMvc mvc;

    @Test
    void startPageQrCodeOpensTheStartPage() throws Exception {
        String page = mvc.perform(get("/")).andReturn().getResponse().getContentAsString();
        Matcher viewBox = Pattern.compile("viewBox=\"0 0 (\\d+) \\1\"").matcher(page);
        Matcher path = Pattern.compile("<div class=\"hero-qr\">\\s*<svg[^>]*><path d=\"([^\"]+)\"").matcher(page);
        assertThat(viewBox.find()).isTrue();
        assertThat(path.find()).isTrue();

        assertThat(decode(Integer.parseInt(viewBox.group(1)), path.group(1))).isEqualTo("http://localhost:5080/");
    }

    @Test
    void svgReadsBackAsTheSameText() throws Exception {
        QrCodeService.Svg svg = new QrCodeService().svg("https://tags.example.se/");
        assertThat(decode(svg.size(), svg.path())).isEqualTo("https://tags.example.se/");
    }

    /** Draws the path the way a browser would (dark modules, with a quiet zone) and scans it. */
    private static String decode(int size, String d) throws Exception {
        int scale = 8, margin = 4;
        int px = (size + 2 * margin) * scale;
        BufferedImage image = new BufferedImage(px, px, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.WHITE);
        g.fillRect(0, 0, px, px);
        g.setColor(Color.BLACK);
        // the path is only runs of "Mx yhWv1h-Wz"
        Matcher run = Pattern.compile("M(\\d+) (\\d+)h(\\d+)v1h-\\3z").matcher(d);
        int matched = 0;
        while (run.find()) {
            matched += run.group().length();
            g.fillRect((Integer.parseInt(run.group(1)) + margin) * scale,
                    (Integer.parseInt(run.group(2)) + margin) * scale,
                    Integer.parseInt(run.group(3)) * scale, scale);
        }
        g.dispose();
        assertThat(matched).isEqualTo(d.length());
        BinaryBitmap bitmap = new BinaryBitmap(new HybridBinarizer(new BufferedImageLuminanceSource(image)));
        return new QRCodeReader().decode(bitmap).getText();
    }
}
