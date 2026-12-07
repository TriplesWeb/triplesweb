package com.example.triplesweb.media;

import java.awt.image.BufferedImage;

/**
 * 유튜브 hqdefault 썸네일에서 쇼츠 형식을 가른다.
 * 세로 영상은 가운데만 선명하고 좌우가 흐리다. 가로 롱폼은 좌우에도 윤곽이 있다.
 */
public final class ShortsFrame {
    private ShortsFrame() {}

    public static boolean blurredSides(BufferedImage image) {
        if (image == null) return false;
        int width = image.getWidth();
        int height = image.getHeight();
        if (width < 320 || height < 180 || width < height) return false;
        double left = edge(image, 0, (int) (width * 0.22));
        double mid = edge(image, (int) (width * 0.34), (int) (width * 0.66));
        double right = edge(image, (int) (width * 0.78), width);
        if (mid < 12) return false;
        double ratio = (left + right) / 2 / mid;
        return left < mid * 0.45 && right < mid * 0.45 && ratio < 0.40;
    }

    private static double edge(BufferedImage image, int x0, int x1) {
        int height = image.getHeight();
        x1 = Math.min(image.getWidth() - 1, x1);
        long sum = 0;
        int count = 0;
        for (int y = 1; y < height - 1; y += 2) {
            for (int x = Math.max(1, x0); x < x1; x += 2) {
                int center = image.getRGB(x, y);
                int across = image.getRGB(x + 1, y);
                int down = image.getRGB(x, y + 1);
                sum += channelGap(center, across);
                sum += channelGap(center, down);
                count++;
            }
        }
        return count == 0 ? 0 : sum / (double) count;
    }

    private static int channelGap(int left, int right) {
        return Math.abs(((left >> 16) & 255) - ((right >> 16) & 255))
                + Math.abs(((left >> 8) & 255) - ((right >> 8) & 255))
                + Math.abs((left & 255) - (right & 255));
    }
}
