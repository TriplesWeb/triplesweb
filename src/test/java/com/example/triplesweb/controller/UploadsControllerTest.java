package com.example.triplesweb.controller;

import com.example.triplesweb.service.UploadImageResizeService;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.awt.image.BufferedImage;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import javax.imageio.ImageIO;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class UploadsControllerTest {
    @TempDir Path temp;
    private UploadImageResizeService resize;

    @BeforeEach
    void setUp() {
        resize = new UploadImageResizeService(temp.toString(), task -> { });
    }

    @ParameterizedTest
    @CsvSource({"photo.jfif, image/jpeg", "photo.WEBP, image/webp"})
    void servesImageFormatsFromDisk(String filename, String expectedType) throws Exception {
        var controller = new UploadsController(temp.toString(), "", resize);
        var request = new MockHttpServletRequest("GET", "/uploads/" + filename);
        Files.write(temp.resolve(filename), new byte[]{1, 2, 3});
        assertThat(serve(controller, request).getHeaders().getContentType().toString()).isEqualTo(expectedType);
    }

    @Test
    void servesSocialVideoByteRanges() throws Exception {
        Path file = temp.resolve("videos/media-social/2026-12-21/" + "a".repeat(32) + ".webm");
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[]{0, 1, 2, 3});
        var mvc = MockMvcBuilders.standaloneSetup(new UploadsController(temp.toString(), "", resize)).build();
        mvc.perform(get("/uploads/videos/media-social/2026-12-21/" + file.getFileName())
                        .header(HttpHeaders.RANGE, "bytes=1-2"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 1-2/4"))
                .andExpect(content().bytes(new byte[]{1, 2}));
    }

    @Test void returnsNotFoundWhenLocalFileIsMissingWithoutFallback() {
        UploadsController controller = new UploadsController(temp.toString(), "", resize);
        var response = serve(controller, new MockHttpServletRequest("GET", "/uploads/board/a.jpg"));
        assertThat(response.getStatusCode().value()).isEqualTo(404);
    }

    @Test void downloadsActiveContentFromDisk() throws Exception {
        var controller = new UploadsController(temp.toString(), "", resize);
        Files.writeString(temp.resolve("page.html"), "<script>alert(1)</script>");
        var request = new MockHttpServletRequest("GET", "/uploads/page.html");
        var response = serve(controller, request);
        assertThat(response.getHeaders().getFirst("Content-Disposition")).isEqualTo("attachment");
        assertThat(response.getHeaders().getFirst("X-Content-Type-Options")).isEqualTo("nosniff");
    }

    @ParameterizedTest
    @CsvSource({
            "images/artist/0123456789abcdef0123456789abcdef.jpg, 'public, max-age=31536000, immutable'",
            "0123456789abcdef0123456789abcdef.card-1600.jpg, 'public, max-age=604800'",
            "0123456789abcdef0123456789abcdef.card2-1600.jpg, 'public, max-age=604800'",
            "banner1.jpg, 'public, max-age=86400'"
    })
    void validatesDiskCacheBeforeProcessingRange(String relativePath, String cacheControl) throws Exception {
        long modified = Instant.parse("2026-11-24T00:00:00.123Z").toEpochMilli();
        Path file = temp.resolve(relativePath);
        Files.createDirectories(file.getParent());
        Files.write(file, new byte[]{1, 2, 3});
        Files.setLastModifiedTime(file, FileTime.fromMillis(modified));
        var mvc = MockMvcBuilders.standaloneSetup(
                new UploadsController(temp.toString(), "", resize)).build();
        String url = "/uploads/" + relativePath;

        var initial = mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, cacheControl))
                .andExpect(header().dateValue(HttpHeaders.LAST_MODIFIED, modified / 1000 * 1000))
                .andReturn().getResponse();

        mvc.perform(get(url).header(HttpHeaders.RANGE, "bytes=1-2")
                        .header(HttpHeaders.IF_MODIFIED_SINCE, initial.getHeader(HttpHeaders.LAST_MODIFIED)))
                .andExpect(status().isNotModified())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, cacheControl))
                .andExpect(content().bytes(new byte[0]));

        mvc.perform(get(url).header(HttpHeaders.RANGE, "bytes=1-2"))
                .andExpect(status().isPartialContent())
                .andExpect(header().string(HttpHeaders.CONTENT_RANGE, "bytes 1-2/3"))
                .andExpect(content().bytes(new byte[]{2, 3}));
    }

    @Test void widthQueryUsesVariantCachePolicyAndVariantLastModified() throws Exception {
        String stem = "0123456789abcdef0123456789abcdef";
        String relative = "images/2026-11-25/" + stem;
        Path original = temp.resolve(relative + ".jpg");
        Path variant = temp.resolve("thumbs/" + relative + ".card2-1600.jpg");
        Files.createDirectories(original.getParent());
        Files.createDirectories(variant.getParent());
        Files.write(original, new byte[]{1, 2, 3});
        Files.write(variant, new byte[]{4, 5});
        long originalModified = Instant.parse("2026-11-24T00:00:00Z").toEpochMilli();
        long variantModified = originalModified + 1000;
        Files.setLastModifiedTime(original, FileTime.fromMillis(originalModified));
        Files.setLastModifiedTime(variant, FileTime.fromMillis(variantModified));
        var mvc = MockMvcBuilders.standaloneSetup(
                new UploadsController(temp.toString(), "", resize)).build();
        String url = "/uploads/" + relative + ".jpg";

        mvc.perform(get(url).param("w", "1600").param("cached", "1"))
                .andExpect(status().isOk())
                .andExpect(content().bytes(new byte[]{4, 5}));
        var response = mvc.perform(get(url).param("w", "1600"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "public, max-age=604800"))
                .andExpect(header().dateValue(HttpHeaders.LAST_MODIFIED, variantModified))
                .andExpect(content().bytes(new byte[]{4, 5}))
                .andReturn().getResponse();
        mvc.perform(get(url).param("w", "1600")
                        .header(HttpHeaders.IF_MODIFIED_SINCE, response.getHeader(HttpHeaders.LAST_MODIFIED)))
                .andExpect(status().isNotModified())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "public, max-age=604800"));
        mvc.perform(get(url))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "public, max-age=31536000, immutable"))
                .andExpect(header().dateValue(HttpHeaders.LAST_MODIFIED, originalModified));
    }

    @Test void cachedOnlyRequestDoesNotGenerateAnImageOnMiss() throws Exception {
        Path original = temp.resolve("cold.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(1800, 600,
                java.awt.image.BufferedImage.TYPE_INT_RGB), "png", original.toFile());
        var mvc = MockMvcBuilders.standaloneSetup(
                new UploadsController(temp.toString(), "", resize)).build();
        mvc.perform(get("/uploads/cold.png").param("w", "1600").param("cached", "1"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "public, no-cache"))
                .andExpect(content().bytes(Files.readAllBytes(original)));
        mvc.perform(get("/uploads/cold.png").param("w", "480").param("cached", "1"))
                .andExpect(status().isNotFound())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
        assertThat(temp.resolve("thumbs")).doesNotExist();
    }

    @Test void coldPreviewRespondsWithSmallCachedJpeg() throws Exception {
        Path original = temp.resolve("portrait.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(955, 1274,
                java.awt.image.BufferedImage.TYPE_INT_RGB), "png", original.toFile());
        var mvc = MockMvcBuilders.standaloneSetup(
                new UploadsController(temp.toString(), "", resize)).build();

        var response = mvc.perform(get("/uploads/portrait.png").param("w", "96"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/jpeg"))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "public, max-age=604800"))
                .andReturn().getResponse().getContentAsByteArray();
        assertThat(response.length).isLessThan(4096);
        Path cached = temp.resolve("thumbs/portrait.card2-96.jpg");
        assertThat(Files.readAllBytes(cached)).isEqualTo(response);
        var image = javax.imageio.ImageIO.read(cached.toFile());
        assertThat(image.getWidth()).isEqualTo(72);
        assertThat(image.getHeight()).isEqualTo(96);
        mvc.perform(get("/uploads/missing.png").param("w", "96"))
                .andExpect(status().isNotFound())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
    }

    @Test void cachedMissRegistersBackgroundGenerationOnce() throws Exception {
        Path original = temp.resolve("lazy.png");
        javax.imageio.ImageIO.write(new java.awt.image.BufferedImage(1800, 600,
                java.awt.image.BufferedImage.TYPE_INT_RGB), "png", original.toFile());
        var tasks = new java.util.ArrayList<Runnable>();
        var lazy = new UploadImageResizeService(temp.toString(), tasks::add);
        var mvc = MockMvcBuilders.standaloneSetup(new UploadsController(temp.toString(), "", lazy)).build();

        mvc.perform(get("/uploads/lazy.png").param("w", "480").param("cached", "1"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/uploads/lazy.png").param("w", "480").param("cached", "1"))
                .andExpect(status().isNotFound());
        mvc.perform(get("/uploads/lazy.png").param("w", "1600").param("cached", "1"))
                .andExpect(status().isOk());
        assertThat(tasks).hasSize(2);
        assertThat(temp.resolve("thumbs")).doesNotExist();

        tasks.forEach(Runnable::run);
        mvc.perform(get("/uploads/lazy.png").param("w", "480").param("cached", "1"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "public, max-age=604800"));
        assertThat(tasks).hasSize(2);
    }

    private static ResponseEntity<Resource> serve(
            UploadsController controller, MockHttpServletRequest request) {
        return controller.serve(request, new MockHttpServletResponse());
    }

    @Test void blocksTraversalAndPrivateSidecars() throws Exception {
        Path uploads = temp.resolve("uploads");
        Files.createDirectories(uploads);
        var controller = new UploadsController(
                uploads.toString(), "", new UploadImageResizeService(uploads.toString()));
        Files.writeString(temp.resolve("secret.txt"), "secret");
        assertThat(serve(controller, new MockHttpServletRequest("GET", "/uploads/%2e%2e/secret.txt")).getStatusCode().value()).isEqualTo(403);
        assertThat(serve(controller, new MockHttpServletRequest("GET", "/uploads/photo.jpg.orig")).getStatusCode().value()).isEqualTo(404);
    }

    @Test void blocksSymlinksOutsideUploadRoot() throws Exception {
        assumeSymbolicLinksSupported();
        Path uploads = Files.createDirectories(temp.resolve("uploads"));
        Path secret = Files.writeString(temp.resolve("secret.txt"), "secret");
        Files.createSymbolicLink(uploads.resolve("link.txt"), secret);
        var controller = new UploadsController(
                uploads.toString(), "", new UploadImageResizeService(uploads.toString()));
        assertThat(serve(controller, new MockHttpServletRequest("GET", "/uploads/link.txt")).getStatusCode().value()).isEqualTo(403);
    }

    private static void assumeSymbolicLinksSupported() throws IOException {
        Path probeDir = Files.createTempDirectory("symlink-capability");
        try {
            Path target = Files.writeString(probeDir.resolve("target.txt"), "probe");
            try {
                Files.createSymbolicLink(probeDir.resolve("link.txt"), target);
            } catch (UnsupportedOperationException | FileSystemException ex) {
                Assumptions.abort("심볼릭 링크를 생성할 수 없음: " + ex.getMessage());
            }
        } finally {
            try (var paths = Files.walk(probeDir)) {
                paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException ignored) {
                        // probe cleanup is best-effort
                    }
                });
            }
        }
    }

    @Test void fallsBackToOriginalWhenVariantWriteFailsWithIoException() throws Exception {
        Path original = temp.resolve("io-fail.png");
        ImageIO.write(new BufferedImage(1800, 600, BufferedImage.TYPE_INT_RGB), "png", original.toFile());
        var failing = mock(UploadImageResizeService.class);
        when(failing.requestJpegVariant(any(), anyInt())).thenThrow(new FileNotFoundException("cannot open"));
        when(failing.getOrCreatePreview(any())).thenThrow(new FileNotFoundException("cannot open"));
        var mvc = MockMvcBuilders.standaloneSetup(new UploadsController(temp.toString(), "", failing)).build();

        mvc.perform(get("/uploads/io-fail.png").param("w", "480"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "public, no-cache"))
                .andExpect(content().bytes(Files.readAllBytes(original)));
        mvc.perform(get("/uploads/io-fail.png").param("w", "96"))
                .andExpect(status().isNotFound())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"));
    }

    @Test void fallsBackToOriginalWithNoCacheWhenGenerationSlotsTimeOut() throws Exception {
        Path first = temp.resolve("busy1.png");
        Path second = temp.resolve("busy2.png");
        Path third = temp.resolve("busy3.png");
        BufferedImage image = new BufferedImage(1800, 600, BufferedImage.TYPE_INT_RGB);
        for (Path p : new Path[]{first, second, third}) ImageIO.write(image, "png", p.toFile());

        var deferred = new ArrayList<Runnable>();
        var occupied = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var service = new UploadImageResizeService(temp.toString(), deferred::add, 120) {
            @Override
            protected Path createJpegVariant(Path original, Path variant, int maxWidth) throws java.io.IOException {
                if (!third.equals(original)) {
                    occupied.countDown();
                    try {
                        if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Slot was not released");
                    } catch (InterruptedException ex) {
                        Thread.currentThread().interrupt();
                        throw new java.io.IOException(ex);
                    }
                }
                return super.createJpegVariant(original, variant, maxWidth);
            }
        };
        var mvc = MockMvcBuilders.standaloneSetup(new UploadsController(temp.toString(), "", service)).build();
        var executor = Executors.newFixedThreadPool(2);
        try {
            var job1 = executor.submit(() -> service.ensureJpegVariant(first, UploadImageResizeService.DETAIL_WIDTH));
            var job2 = executor.submit(() -> service.ensureJpegVariant(second, UploadImageResizeService.CARD_WIDTH));
            assertThat(occupied.await(5, TimeUnit.SECONDS)).isTrue();

            byte[] originalBytes = Files.readAllBytes(third);
            mvc.perform(get("/uploads/busy3.png").param("w", "1600"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "public, no-cache"))
                    .andExpect(content().bytes(originalBytes));
            mvc.perform(get("/uploads/busy3.png").param("w", "480"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "public, no-cache"))
                    .andExpect(content().bytes(originalBytes));
            assertThat(deferred).hasSize(2);

            release.countDown();
            assertThat(job1.get(5, TimeUnit.SECONDS)).isNotNull();
            assertThat(job2.get(5, TimeUnit.SECONDS)).isNotNull();

            deferred.forEach(Runnable::run);
            mvc.perform(get("/uploads/busy3.png").param("w", "480"))
                    .andExpect(status().isOk())
                    .andExpect(content().contentType("image/jpeg"))
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "public, max-age=604800"));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }
}
