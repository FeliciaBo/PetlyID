package se.petly.petlyid.pet;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

/** The EXIF orientation flag is applied the way phones and browsers do. */
class PhotoProcessorTest {

    private static final int RED = 0xFF0000;

    /** A 3x2 picture, white with a red top-left pixel. */
    private static BufferedImage marked() {
        BufferedImage image = new BufferedImage(3, 2, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 2; y++) for (int x = 0; x < 3; x++) image.setRGB(x, y, 0xFFFFFF);
        image.setRGB(0, 0, RED);
        return image;
    }

    /** Where the red pixel ends up for each orientation, and the size after turning. */
    @Test
    void everyOrientationPutsTheTopLeftCornerInTheRightPlace() {
        int[][] expected = { // orientation -> x, y, width, height
                null,
                {0, 0, 3, 2}, // 1 upright
                {2, 0, 3, 2}, // 2 mirrored
                {2, 1, 3, 2}, // 3 upside down
                {0, 1, 3, 2}, // 4 mirrored upside down
                {0, 0, 2, 3}, // 5 mirrored + quarter turn
                {1, 0, 2, 3}, // 6 quarter turn right
                {1, 2, 2, 3}, // 7 mirrored + quarter turn left
                {0, 2, 2, 3}, // 8 quarter turn left
        };
        for (int o = 1; o <= 8; o++) {
            BufferedImage out = PhotoProcessor.applyOrientation(marked(), o);
            assertThat(out.getWidth()).as("width, orientation %d", o).isEqualTo(expected[o][2]);
            assertThat(out.getHeight()).as("height, orientation %d", o).isEqualTo(expected[o][3]);
            assertThat(out.getRGB(expected[o][0], expected[o][1]) & 0xFFFFFF)
                    .as("red corner, orientation %d", o).isEqualTo(RED);
        }
    }

    @Test
    void transparentPartsBecomeWhite() {
        BufferedImage clear = new BufferedImage(2, 2, BufferedImage.TYPE_INT_ARGB);
        assertThat(PhotoProcessor.applyOrientation(clear, 1).getRGB(0, 0) & 0xFFFFFF).isEqualTo(0xFFFFFF);
    }
}
