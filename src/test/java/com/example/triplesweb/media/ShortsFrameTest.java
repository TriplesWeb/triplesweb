package com.example.triplesweb.media;

import org.junit.jupiter.api.Test;

import java.awt.image.BufferedImage;

import static org.assertj.core.api.Assertions.assertThat;

class ShortsFrameTest {
    @Test
    void verticalShortHasBlurredSides() {
        BufferedImage image = new BufferedImage(480, 360, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 360; y++) {
            for (int x = 140; x < 340; x++) {
                int tone = (x + y) % 2 == 0 ? 255 : 0;
                image.setRGB(x, y, (tone << 16) | (tone << 8) | tone);
            }
        }
        assertThat(ShortsFrame.blurredSides(image)).isTrue();
    }

    @Test
    void wideFrameKeepsDetailOnBothSides() {
        BufferedImage image = new BufferedImage(480, 360, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 360; y++) {
            for (int x = 0; x < 480; x++) {
                int tone = (x + y) % 2 == 0 ? 255 : 0;
                image.setRGB(x, y, (tone << 16) | (tone << 8) | tone);
            }
        }
        assertThat(ShortsFrame.blurredSides(image)).isFalse();
    }
}
