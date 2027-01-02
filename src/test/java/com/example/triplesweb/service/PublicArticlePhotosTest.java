package com.example.triplesweb.service;

import com.example.triplesweb.controller.PublicArticlePhotoController;
import com.example.triplesweb.repository.ArticleFileRepository;
import com.example.triplesweb.repository.ArticleRepository;
import jakarta.servlet.http.Part;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockPart;
import org.springframework.util.unit.DataSize;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class PublicArticlePhotosTest {
    @TempDir Path uploads;
    private final ArticleRepository articles = mock(ArticleRepository.class);
    private final ArticleFileRepository files = mock(ArticleFileRepository.class);
    private final UploadSyncService sync = mock(UploadSyncService.class);

    private FileStorageService storage() {
        return new FileStorageServiceImpl(uploads.toString(), sync);
    }

    private PublicArticlePhotos photos(long bytes) {
        var storage = storage();
        return new PublicArticlePhotos(storage, new ArticleFileService(articles, files, storage, null), sync,
                DataSize.ofBytes(bytes));
    }

    private PublicArticlePhotos photos(long bytes, Duration acquireTimeout) {
        var storage = storage();
        return new PublicArticlePhotos(storage, new ArticleFileService(articles, files, storage, null), sync,
                DataSize.ofBytes(bytes), acquireTimeout);
    }

    @Test
    void stripsGpsAndTrailingHtmlAndZipAndKeepsOnlyFixedName() throws Exception {
        byte[] jpeg = picture("JPEG", 20, 10, BufferedImage.TYPE_INT_RGB);
        // Little-endian TIFF with a GPSInfo IFD and GPSLatitudeRef.
        byte[] gps = java.util.HexFormat.of().parseHex(
                "45786966000049492a0008000000010025880400010000001a00000000000000010001000200020000004e00000000000000");
        var original = new ByteArrayOutputStream();
        original.write(jpeg, 0, 2);
        original.write(new byte[]{(byte) 0xff, (byte) 0xe1, 0, (byte) (gps.length + 2)});
        original.write(gps);
        original.write(jpeg, 2, jpeg.length - 2);
        original.write("<html>unique-trailer</html>".getBytes(StandardCharsets.US_ASCII));
        var zip = new ByteArrayOutputStream();
        try (var packed = new ZipOutputStream(zip)) {
            packed.putNextEntry(new ZipEntry("trailer.txt"));
            packed.write(123);
        }
        original.write(zip.toByteArray());

        String url = photos(10_000).upload(new MockPart("file", "location.svg", original.toByteArray()));
        assertThat(PublicArticlePhotos.isPhotoPath(url)).isTrue();
        byte[] bytes = Files.readAllBytes(storage().resolvePhysicalPath(url));
        assertThat(bytes).isNotEqualTo(original.toByteArray());
        assertThat(new String(bytes, StandardCharsets.ISO_8859_1))
                .doesNotContain("Exif", "unique-trailer", "trailer.txt", "PK\u0005\u0006", "location.svg");
        assertThat(bytes[bytes.length - 2]).isEqualTo((byte) 0xff);
        assertThat(bytes[bytes.length - 1]).isEqualTo((byte) 0xd9);
        assertThat(storage().readOriginalName(url)).isEqualTo("photo.jpg");
    }

    @Test
    void rejectsNonJpegBrokenFilesAndDimensionsOver2048() throws Exception {
        var service = photos(200_000);
        for (byte[] content : new byte[][]{
                "<html></html>".getBytes(StandardCharsets.US_ASCII),
                "<svg/>".getBytes(StandardCharsets.US_ASCII),
                picture("PNG", 10, 10, BufferedImage.TYPE_INT_ARGB),
                picture("GIF", 1, 1, BufferedImage.TYPE_INT_RGB),
                java.util.Base64.getDecoder().decode("UklGRh4AAABXRUJQVlA4TBEAAAAvAAAAAAfQ//73v/+BiOh/AAA="),
                {(byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xe0}
        }) {
            rejected(415, "읽을 수 있는 사진을 선택해 주세요.",
                    () -> service.upload(new MockPart("file", "disguised.jpg", content)));
        }

        byte[] wideHeader = patchJpegDimensions(picture("JPEG", 8, 8, BufferedImage.TYPE_INT_RGB), 2049, 8);
        byte[] tallHeader = patchJpegDimensions(picture("JPEG", 8, 8, BufferedImage.TYPE_INT_RGB), 8, 2049);
        byte[] hugeHeader = patchJpegDimensions(picture("JPEG", 8, 8, BufferedImage.TYPE_INT_RGB), 10_000, 10_000);
        rejected(413, () -> service.upload(new MockPart("file", "wide.jpg", wideHeader)));
        rejected(413, () -> service.upload(new MockPart("file", "tall.jpg", tallHeader)));
        rejected(413, () -> service.upload(new MockPart("file", "huge.jpg", hugeHeader)));

        String url = service.upload(new MockPart("file", "exact.jpg", picture("JPEG", 2048, 16, BufferedImage.TYPE_INT_RGB)));
        var output = ImageIO.read(storage().resolvePhysicalPath(url).toFile());
        assertThat(output.getWidth()).isEqualTo(2048);
        assertThat(output.getHeight()).isEqualTo(16);

        rejected(400, () -> service.upload(new MockPart("file", "empty.jpg", new byte[0])));
        rejected(413, () -> service.upload(new MockPart("file", "large.jpg", new byte[5 * 1024 * 1024 + 1])));

        var lyingPart = mock(Part.class);
        when(lyingPart.getSize()).thenReturn(100L);
        when(lyingPart.getInputStream()).thenReturn(new ByteArrayInputStream(new byte[5 * 1024 * 1024 + 1]));
        rejected(413, () -> service.upload(lyingPart));
    }

    @Test
    void rejectsExcessiveJpegScansWithinOneSecond() throws Exception {
        var service = photos(100_000);
        byte[] manyScans = jpegWithRepeatedSosScans(30_000);
        assertThat(manyScans.length).isLessThan(5 * 1024 * 1024);

        long startNanos = System.nanoTime();
        rejected(415, "읽을 수 있는 사진을 선택해 주세요.",
                () -> service.upload(new MockPart("file", "flood.jpg", manyScans)));
        long elapsedMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
        assertThat(elapsedMs).isLessThan(1000L);

        byte[] thirtyOneScans = jpegWithRepeatedSosScans(31);
        rejected(415, "읽을 수 있는 사진을 선택해 주세요.",
                () -> service.upload(new MockPart("file", "31scans.jpg", thirtyOneScans)));
    }

    @Test
    void countsExistingFilesAndRejectsFurtherWritesAtLimit() throws Exception {
        var photo = new MockPart("file", "tiny.jpg", picture("JPEG", 1, 1, BufferedImage.TYPE_INT_RGB));
        var service = photos(1100);
        String url = service.upload(photo);
        assertThat(storage().resolvePhysicalPath(url)).exists();
        rejected(507, () -> service.upload(photo));
        rejected(507, () -> photos(1100).upload(photo));
    }

    @Test
    void waitsForProcessingSlotBefore503AndRestoresInterruptFlag() throws Exception {
        var started = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var image = picture("JPEG", 1, 1, BufferedImage.TYPE_INT_RGB);
        var slowPhoto = mock(Part.class);
        when(slowPhoto.getSize()).thenReturn((long) image.length);
        when(slowPhoto.getInputStream()).thenAnswer(invocation -> {
            started.countDown();
            if (!release.await(10, TimeUnit.SECONDS)) throw new IOException("test release timed out");
            return new ByteArrayInputStream(image);
        });
        var fastPhoto = new MockPart("file", "fast.jpg", image);
        var service = photos(50_000, Duration.ofMillis(250));
        var executor = Executors.newFixedThreadPool(4);
        try {
            var first = executor.submit(() -> service.upload(slowPhoto));
            var second = executor.submit(() -> service.upload(slowPhoto));
            assertThat(started.await(10, TimeUnit.SECONDS)).isTrue();

            long waitStart = System.nanoTime();
            rejected(503, () -> service.upload(fastPhoto));
            assertThat(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - waitStart)).isGreaterThanOrEqualTo(200L);

            var interruptThreadFlag = new AtomicBoolean(false);
            var interruptStatus = new java.util.concurrent.atomic.AtomicInteger();
            Thread waiter = new Thread(() -> {
                try {
                    service.upload(fastPhoto);
                } catch (PublicArticlePhotos.RejectedPhoto ex) {
                    interruptStatus.set(ex.status());
                    interruptThreadFlag.set(Thread.currentThread().isInterrupted());
                } catch (IOException ignored) {}
            });
            waiter.start();
            Thread.sleep(50);
            waiter.interrupt();
            waiter.join(5000);
            assertThat(interruptStatus.get()).isEqualTo(503);
            assertThat(interruptThreadFlag.get()).isTrue();

            var queued = executor.submit(() -> service.upload(fastPhoto));
            Thread.sleep(60);
            release.countDown();
            String firstUrl = first.get(10, TimeUnit.SECONDS);
            String secondUrl = second.get(10, TimeUnit.SECONDS);
            String queuedUrl = queued.get(10, TimeUnit.SECONDS);
            assertThat(firstUrl).isNotEqualTo(secondUrl).isNotEqualTo(queuedUrl);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void controllerRejectsWhenDisabledAndSetsRetryAfterOn503() {
        var controller = new PublicArticlePhotoController(photos(10_000), new AboutAdminAuth(null), null, false);
        var disabled = controller.upload(new MockHttpServletRequest("POST", "/api/cosmo/trade/files"));
        assertThat(disabled.getStatusCode().value()).isEqualTo(403);
        assertThat(disabled.getHeaders().getCacheControl()).isEqualTo("no-store");
    }

    @Test
    void disabledSwitchStillAcceptsAdminPhotos() throws Exception {
        var controller = new PublicArticlePhotoController(photos(10_000), new AboutAdminAuth(null), null, false);
        var request = new MockHttpServletRequest("POST", "/api/cosmo/trade/files");
        request.getSession().setAttribute(AboutAdminAuth.SESSION_ADMIN, true);
        byte[] image = picture("JPEG", 4, 4, BufferedImage.TYPE_INT_RGB);
        request.addPart(new MockPart("file", "test.jpg", image));
        assertThat(controller.upload(request).getStatusCode().value()).isEqualTo(200);
    }

    @Test
    void cleanupRemovesOnlyExpiredUnreferencedAdminVideos() throws Exception {
        var files = uploads.resolve("videos/article-admin/2026-12-28");
        Files.createDirectories(files);
        Path expired = Files.write(files.resolve("a".repeat(32) + ".mp4"), new byte[]{1});
        Path shared = Files.write(files.resolve("b".repeat(32) + ".mov"), new byte[]{1});
        Path fresh = Files.write(files.resolve("c".repeat(32) + ".webm"), new byte[]{1});
        var old = FileTime.from(Instant.now().minus(Duration.ofHours(25)));
        Files.setLastModifiedTime(expired, old);
        Files.setLastModifiedTime(shared, old);
        when(articles.existsByContentContainingIgnoreCase("b".repeat(32))).thenReturn(true);
        photos(10_000).deleteExpiredPhotos();
        assertThat(expired).doesNotExist();
        assertThat(shared).exists();
        assertThat(fresh).exists();
    }

    @Test
    void cleansOnlyExpiredUnreferencedCanonicalPhotos() throws Exception {
        Path old = file("article-public/2026-12-28/" + "a".repeat(32) + ".jpg", 25);
        Path fresh = file("article-public/2026-12-28/" + "b".repeat(32) + ".jpg", 23);
        Path shared = file("article-public/2026-12-28/" + "c".repeat(32) + ".jpg", 25);
        Path referencedFile = file("article-public/2026-12-28/" + "f".repeat(32) + ".jpg", 25);
        Path other = file("trade/2026-12-28/" + "d".repeat(32) + ".jpg", 25);
        Path invalid = file("article-public/2026-12-28/unrelated.jpg", 25);
        Path link = old.resolveSibling("e".repeat(32) + ".jpg");
        boolean symlink;
        try {
            Files.createSymbolicLink(link, other);
            symlink = true;
        } catch (IOException | UnsupportedOperationException ex) {
            symlink = false;
        }
        when(articles.existsByContentContainingIgnoreCase("c".repeat(32))).thenReturn(true);
        when(files.existsByFileUrlContainingIgnoreCaseOrFileSavedNameContainingIgnoreCase("f".repeat(32), "f".repeat(32)))
                .thenReturn(true);

        photos(10_000).deleteExpiredPhotos();

        assertThat(old).doesNotExist();
        assertThat(fresh).exists();
        assertThat(shared).exists();
        assertThat(referencedFile).exists();
        assertThat(other).exists();
        assertThat(invalid).exists();
        if (symlink) assertThat(Files.isSymbolicLink(link)).isTrue();
    }

    @Test
    void keepsAllPhotosWhenSyncActiveOrReferenceQueryFails() throws Exception {
        Path first = file("article-public/2026-12-28/" + "a".repeat(32) + ".jpg", 25);
        Path second = file("article-public/2026-12-28/" + "b".repeat(32) + ".jpg", 25);
        var service = photos(10_000);
        when(sync.isActive()).thenReturn(true);
        service.deleteExpiredPhotos();
        verifyNoInteractions(articles, files);
        verify(sync, never()).deleteRelative(anyString());
        assertThat(first).exists();
        assertThat(second).exists();

        when(sync.isActive()).thenReturn(false);
        when(articles.existsByContentContainingIgnoreCase(anyString()))
                .thenReturn(false).thenThrow(new IllegalStateException("DB unavailable"));
        service.deleteExpiredPhotos();
        verify(sync, never()).deleteRelative(anyString());
        assertThat(first).exists();
        assertThat(second).exists();
    }

    private Path file(String relative, long hoursOld) throws IOException {
        Path target = uploads.resolve("images").resolve(relative);
        Files.createDirectories(target.getParent());
        Files.write(target, new byte[]{1});
        Files.setLastModifiedTime(target, FileTime.from(Instant.now().minus(Duration.ofHours(hoursOld))));
        return target;
    }

    private static byte[] picture(String type, int width, int height, int color) throws IOException {
        var bytes = new ByteArrayOutputStream();
        assertThat(ImageIO.write(new BufferedImage(width, height, color), type, bytes)).isTrue();
        return bytes.toByteArray();
    }

    private static byte[] patchJpegDimensions(byte[] jpeg, int width, int height) {
        byte[] copy = jpeg.clone();
        int i = 2;
        while (i + 3 < copy.length) {
            if ((copy[i] & 0xFF) != 0xFF) {
                i++;
                continue;
            }
            while (i < copy.length && (copy[i] & 0xFF) == 0xFF) i++;
            if (i >= copy.length) break;
            int marker = copy[i++] & 0xFF;
            if (marker == 0xC0 || marker == 0xC1 || marker == 0xC2) {
                copy[i + 3] = (byte) ((height >>> 8) & 0xFF);
                copy[i + 4] = (byte) (height & 0xFF);
                copy[i + 5] = (byte) ((width >>> 8) & 0xFF);
                copy[i + 6] = (byte) (width & 0xFF);
                return copy;
            }
            int length = ((copy[i] & 0xFF) << 8) | (copy[i + 1] & 0xFF);
            i += length;
        }
        throw new AssertionError("SOF marker not found");
    }

    private static byte[] jpegWithRepeatedSosScans(int scanCount) throws IOException {
        byte[] base = picture("JPEG", 8, 8, BufferedImage.TYPE_INT_RGB);
        int sosIndex = -1;
        for (int i = 2; i + 1 < base.length; i++) {
            if ((base[i] & 0xFF) == 0xFF && (base[i + 1] & 0xFF) == 0xDA) {
                sosIndex = i;
                break;
            }
        }
        assertThat(sosIndex).isGreaterThan(0);
        int eoiIndex = base.length - 2;
        var out = new ByteArrayOutputStream();
        out.write(base, 0, sosIndex);
        for (int s = 0; s < scanCount; s++) {
            out.write(base, sosIndex, eoiIndex - sosIndex);
        }
        out.write(0xFF);
        out.write(0xD9);
        return out.toByteArray();
    }

    private static void rejected(int status, org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(PublicArticlePhotos.RejectedPhoto.class,
                error -> assertThat(error.status()).isEqualTo(status));
    }

    private static void rejected(int status, String message,
                                 org.assertj.core.api.ThrowableAssert.ThrowingCallable action) {
        assertThatThrownBy(action).isInstanceOfSatisfying(PublicArticlePhotos.RejectedPhoto.class, error -> {
            assertThat(error.status()).isEqualTo(status);
            assertThat(error.getMessage()).isEqualTo(message);
        });
    }
}
