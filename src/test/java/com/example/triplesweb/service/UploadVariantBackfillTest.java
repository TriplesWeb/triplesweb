package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;

import static org.assertj.core.api.Assertions.assertThat;

class UploadVariantBackfillTest {
    @TempDir
    Path root;

    private Path image(String relative, int width, long modified) throws Exception {
        Path file = root.resolve(relative);
        Files.createDirectories(file.getParent());
        BufferedImage image = new BufferedImage(width, width / 2, BufferedImage.TYPE_INT_RGB);
        ImageIO.write(image, relative.endsWith(".png") ? "png" : "jpg", file.toFile());
        Files.setLastModifiedTime(file, FileTime.fromMillis(modified));
        return file;
    }

    private UploadVariantBackfill backfill(UploadImageResizeService resize, int limit) {
        return new UploadVariantBackfill(resize, root.toString(), true, limit, 0, 0);
    }

    @Test
    void createsMissingPreviewAndCardVariantsNewestFirstWithinTheLimit() throws Exception {
        var resize = new UploadImageResizeService(root.toString(), Runnable::run);
        Path oldest = image("archive/old.jpg", 1200, 1_000);
        Path newest = image("archive/new.png", 1200, 3_000);
        Path middle = image("article/mid.jpg", 1200, 2_000);

        var backfill = backfill(resize, 2);

        assertThat(backfill.missingVariants()).containsExactly(newest, middle);
        assertThat(backfill.run()).isEqualTo(2);
        assertThat(resize.findCachedJpegVariant(newest, UploadImageResizeService.CARD_WIDTH)).isNotNull();
        assertThat(resize.findCachedJpegVariant(newest, UploadImageResizeService.PREVIEW_WIDTH)).isNotNull();
        assertThat(resize.findCachedJpegVariant(middle, UploadImageResizeService.CARD_WIDTH)).isNotNull();
        assertThat(resize.findCachedJpegVariant(oldest, UploadImageResizeService.CARD_WIDTH)).isNull();

        // 이미 만든 사진은 다시 고르지 않고, 남은 사진부터 이어서 처리한다.
        assertThat(backfill.missingVariants()).containsExactly(oldest);
    }

    @Test
    void ignoresThumbsAndNonImagesAndReportsNothingWhenAlreadyDone() throws Exception {
        var resize = new UploadImageResizeService(root.toString(), Runnable::run);
        Path photo = image("archive/photo.jpg", 1200, 1_000);
        Files.createDirectories(root.resolve("thumbs/archive"));
        Files.writeString(root.resolve("thumbs/archive/stray.jpg"), "x");
        Files.writeString(root.resolve("archive/readme.txt"), "x");

        var backfill = backfill(resize, 10);
        assertThat(backfill.missingVariants()).containsExactly(photo);
        assertThat(backfill.run()).isEqualTo(1);
        assertThat(backfill.missingVariants()).isEmpty();
        assertThat(backfill.run()).isZero();
    }
}
