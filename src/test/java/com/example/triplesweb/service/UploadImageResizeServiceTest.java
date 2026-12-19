package com.example.triplesweb.service;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.FileSystemException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFileAttributeView;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class UploadImageResizeServiceTest {
    @TempDir Path temp;

    @Test void scheduleRegistersOneBackgroundTaskPerFileAndWidth() throws Exception {
        Path source = temp.resolve("images/lazy.png");
        Files.createDirectories(source.getParent());
        ImageIO.write(new BufferedImage(1800, 600, BufferedImage.TYPE_INT_RGB), "png", source.toFile());
        var tasks = new ArrayList<Runnable>();
        var service = new UploadImageResizeService(temp.toString(), tasks::add);

        assertThat(service.scheduleJpegVariant(source, 480)).isTrue();
        assertThat(service.scheduleJpegVariant(source, 480)).isFalse();
        assertThat(service.scheduleJpegVariant(source, 1600)).isTrue();
        assertThat(tasks).hasSize(2);
        assertThat(service.findCachedJpegVariant(source, 480)).isNull();

        tasks.forEach(Runnable::run);
        assertThat(service.findCachedJpegVariant(source, 480)).isNotNull();
        assertThat(service.findCachedJpegVariant(source, 1600)).isNotNull();
        // 이미 만들어졌으면 다시 등록하지 않는다.
        assertThat(service.scheduleJpegVariant(source, 480)).isFalse();
        assertThat(tasks).hasSize(2);
    }

    @Test void scheduleDropsWorkWhenQueueRejects() throws Exception {
        Path source = temp.resolve("images/full.png");
        Files.createDirectories(source.getParent());
        ImageIO.write(new BufferedImage(900, 600, BufferedImage.TYPE_INT_RGB), "png", source.toFile());
        var service = new UploadImageResizeService(temp.toString(), task -> {
            throw new java.util.concurrent.RejectedExecutionException();
        });
        assertThat(service.scheduleJpegVariant(source, 480)).isFalse();
        assertThat(service.scheduleJpegVariant(source, 480)).isFalse();
    }

    @Test void createsCachedJpegVariantSmallerThanSource() throws Exception {
        Path source = temp.resolve("images/2026-11-25/big.png");
        Files.createDirectories(source.getParent());
        BufferedImage image = new BufferedImage(1600, 1200, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setColor(Color.CYAN);
        g.fillRect(0, 0, 1600, 1200);
        g.dispose();
        ImageIO.write(image, "png", source.toFile());

        UploadImageResizeService service = new UploadImageResizeService(temp.toString());
        Path variant = service.ensureJpegVariant(source, UploadImageResizeService.CARD_WIDTH);

        assertThat(variant).isEqualTo(temp.resolve("thumbs/images/2026-11-25/big.card2-480.jpg"));
        assertThat(source.resolveSibling("big.card2-480.jpg")).doesNotExist();
        assertThat(Files.size(variant)).isLessThan(Files.size(source));
        BufferedImage out = ImageIO.read(variant.toFile());
        assertThat(out.getWidth()).isEqualTo(480);
        assertThat(service.ensureJpegVariant(source, UploadImageResizeService.CARD_WIDTH)).isEqualTo(variant);
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rejectsSourcesOutsideUploadRootOrInsideThumbs(boolean viaSymlink) throws Exception {
        Path uploads = Files.createDirectories(temp.resolve("uploads"));
        Path thumbs = Files.createDirectories(uploads.resolve("thumbs"));
        Path outside = temp.resolve("outside.png");
        Path cached = thumbs.resolve("cached.png");
        var image = new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB);
        ImageIO.write(image, "png", outside.toFile());
        ImageIO.write(image, "png", cached.toFile());
        var service = new UploadImageResizeService(uploads.toString());

        for (Path target : new Path[]{outside, cached}) {
            Path source = viaSymlink ? createSymlinkOrSkip(uploads.resolve(target.getFileName()), target) : target;
            assertThat(service.ensureJpegVariant(source, 480)).isNull();
        }
        try (var files = Files.list(thumbs)) {
            assertThat(files.toList()).containsExactly(cached);
        }
    }

    @Test void rejectsMirroredDirectoriesThatResolveOutsideTheUploadRoot() throws Exception {
        Path uploads = Files.createDirectories(temp.resolve("uploads"));
        Path sourceDirectory = Files.createDirectories(uploads.resolve("images"));
        Path outside = Files.createDirectories(temp.resolve("elsewhere"));
        createSymlinkOrSkip(uploads.resolve("thumbs"), outside);
        Path source = sourceDirectory.resolve("photo.png");
        ImageIO.write(new BufferedImage(10, 10, BufferedImage.TYPE_INT_RGB), "png", source.toFile());

        assertThat(new UploadImageResizeService(uploads.toString()).ensureJpegVariant(source, 480)).isNull();
        assertThat(outside.resolve("images")).doesNotExist();
    }

    private static Path createSymlinkOrSkip(Path link, Path target) throws IOException {
        assumeSymbolicLinksSupported();
        return Files.createSymbolicLink(link, target);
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

    @Test void variantIsReadableByOtherAccounts() throws Exception {
        Path source = temp.resolve("perm.png");
        ImageIO.write(new BufferedImage(1800, 600, BufferedImage.TYPE_INT_RGB), "png", source.toFile());

        Path variant = new UploadImageResizeService(temp.toString()).ensureJpegVariant(source, 1600);

        assertThat(variant).isNotNull();
        if (Files.getFileAttributeView(variant, PosixFileAttributeView.class) != null) {
            assertThat(PosixFilePermissions.toString(Files.getPosixFilePermissions(variant))).isEqualTo("rw-r--r--");
        }
    }

    @ParameterizedTest
    @CsvSource({"6401, 1600, 150", "1800, 1600, 533"})
    void generatesDetailVariantWithoutUpscaling(int originalWidth, int expectedWidth, int expectedHeight) throws Exception {
        Path source = temp.resolve("detail.png");
        ImageIO.write(new BufferedImage(originalWidth, 600, BufferedImage.TYPE_INT_RGB), "png", source.toFile());

        Path variant = new UploadImageResizeService(temp.toString()).ensureJpegVariant(source, 1600);
        assertThat(variant).isEqualTo(temp.resolve("thumbs/detail.card2-1600.jpg"));
        BufferedImage output = ImageIO.read(variant.toFile());
        assertThat(output.getWidth()).isEqualTo(expectedWidth);
        assertThat(output.getHeight()).isEqualTo(expectedHeight);
    }

    @ParameterizedTest
    @ValueSource(ints = {800, 1600})
    void skipsDetailEncodingWhenOriginalFits(int width) throws Exception {
        Path source = temp.resolve("fits.png");
        ImageIO.write(new BufferedImage(width, 600, BufferedImage.TYPE_INT_RGB), "png", source.toFile());
        var service = new UploadImageResizeService(temp.toString());
        assertThat(service.ensureJpegVariant(source, UploadImageResizeService.DETAIL_WIDTH)).isNull();
        assertThat(temp.resolve("thumbs")).doesNotExist();
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void rotatesExifJpegAndResizesByDisplayedWidth(boolean app1First) throws Exception {
        Path source = temp.resolve("oriented.jpg");
        BufferedImage input = new BufferedImage(1200, 2400, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = input.createGraphics();
        try {
            graphics.setColor(Color.RED);
            graphics.fillRect(0, 0, 600, 2400);
            graphics.setColor(Color.BLUE);
            graphics.fillRect(600, 0, 600, 2400);
        } finally {
            graphics.dispose();
        }
        ImageIO.write(input, "jpg", source.toFile());
        input.flush();

        byte[] jpeg = Files.readAllBytes(source);
        // APP1 Exif, big-endian TIFF, one IFD entry (Orientation = 6, rotate clockwise).
        byte[] app1 = {
                (byte) 0xff, (byte) 0xe1, 0, 34, 'E', 'x', 'i', 'f', 0, 0,
                'M', 'M', 0, 42, 0, 0, 0, 8, 0, 1,
                1, 0x12, 0, 3, 0, 0, 0, 1, 0, 6, 0, 0, 0, 0, 0, 0
        };
        int offset = app1First ? 2 : 4 + Short.toUnsignedInt(ByteBuffer.wrap(jpeg).getShort(4));
        Files.write(source, ByteBuffer.allocate(jpeg.length + app1.length)
                .put(jpeg, 0, offset).put(app1).put(jpeg, offset, jpeg.length - offset).array());

        var service = new UploadImageResizeService(temp.toString());
        for (int width : new int[]{480, 1600}) {
            Files.write(temp.resolve("oriented.card-" + width + ".jpg"), jpeg);
            Files.write(temp.resolve("oriented.card2-" + width + ".jpg"), jpeg);
            Path variant = service.ensureJpegVariant(source, width);
            assertThat(variant).isEqualTo(temp.resolve("thumbs/oriented.card2-" + width + ".jpg"));
            BufferedImage output = ImageIO.read(variant.toFile());
            assertThat(output.getWidth()).isEqualTo(width);
            assertThat(output.getHeight()).isEqualTo(width / 2);
            assertThat(new Color(output.getRGB(width / 2, output.getHeight() / 4)).getRed()).isGreaterThan(200);
            assertThat(new Color(output.getRGB(width / 2, output.getHeight() * 3 / 4)).getBlue()).isGreaterThan(200);
            output.flush();
        }
    }

    @Test void interactivePreviewWaitsForASlotAndSharesInFlightGeneration() throws Exception {
        Path first = temp.resolve("first.jpg");
        Path second = temp.resolve("second.jpg");
        Path third = temp.resolve("third.jpg");
        var input = new BufferedImage(192, 240, BufferedImage.TYPE_INT_RGB);
        for (Path source : new Path[]{first, second, third}) ImageIO.write(input, "jpg", source.toFile());
        var deferred = new ArrayList<Runnable>();
        var service = spy(new UploadImageResizeService(temp.toString(), deferred::add));
        var occupied = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        doAnswer(invocation -> {
            if (!third.equals(invocation.getArgument(0))) {
                occupied.countDown();
                if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Preview slot was not released");
            }
            return invocation.callRealMethod();
        }).when(service).createJpegVariant(any(), any(), eq(UploadImageResizeService.PREVIEW_WIDTH));

        var executor = Executors.newFixedThreadPool(4);
        try {
            // Upload warming and interactive generation use the same preview slots.
            var warming = executor.submit(() -> service.ensureJpegVariant(first, UploadImageResizeService.PREVIEW_WIDTH));
            var interactive = executor.submit(() -> service.getOrCreatePreview(second));
            assertThat(occupied.await(5, TimeUnit.SECONDS)).isTrue();
            assertThat(executor.submit(() -> service.getOrCreatePreview(third)).get(1, TimeUnit.SECONDS)).isNull();
            assertThat(deferred).hasSize(1);

            var waiting = executor.submit(() -> service.getOrCreatePreview(third));
            var sharing = executor.submit(() -> service.getOrCreatePreview(first));
            assertThatExceptionOfType(TimeoutException.class).isThrownBy(() -> waiting.get(50, TimeUnit.MILLISECONDS));
            assertThatExceptionOfType(TimeoutException.class).isThrownBy(() -> sharing.get(50, TimeUnit.MILLISECONDS));
            release.countDown();

            assertThat(waiting.get(5, TimeUnit.SECONDS)).isEqualTo(temp.resolve("thumbs/third.card2-96.jpg"));
            assertThat(sharing.get(5, TimeUnit.SECONDS)).isEqualTo(warming.get(5, TimeUnit.SECONDS));
            assertThat(interactive.get(5, TimeUnit.SECONDS)).isNotNull();
            verify(service, times(1)).createJpegVariant(eq(first), any(), eq(UploadImageResizeService.PREVIEW_WIDTH));
            assertThat(deferred).hasSize(1);
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test void concurrentRequestsGenerateTheSameDetailVariantOnce() throws Exception {
        Path source = temp.resolve("concurrent.png");
        Path variant = temp.resolve("thumbs/concurrent.card2-1600.jpg");
        ImageIO.write(new BufferedImage(3200, 1600, BufferedImage.TYPE_INT_RGB), "png", source.toFile());
        var service = spy(new UploadImageResizeService(temp.toString()));
        int requestCount = 8;
        var start = new CyclicBarrier(requestCount);
        var executor = Executors.newFixedThreadPool(requestCount);
        try {
            var requests = new ArrayList<Future<Path>>();
            for (int i = 0; i < requestCount; i++) {
                requests.add(executor.submit(() -> {
                    start.await(10, TimeUnit.SECONDS);
                    return service.ensureJpegVariant(source, 1600);
                }));
            }
            for (Future<Path> request : requests) {
                assertThat(request.get(10, TimeUnit.SECONDS)).isEqualTo(variant);
            }
            verify(service, times(1)).createJpegVariant(source, variant, 1600);
            assertThat(ImageIO.read(variant.toFile()).getWidth()).isEqualTo(1600);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test void writeJpegThrowsIoExceptionWhenTargetCannotBeOpened() throws Exception {
        BufferedImage image = new BufferedImage(32, 32, BufferedImage.TYPE_INT_RGB);
        Path directory = Files.createDirectory(temp.resolve("not-a-file"));
        Path missingParent = temp.resolve("no-such-dir/out.jpg");

        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> UploadImageResizeService.writeJpeg(image, directory, 0.82f));
        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> UploadImageResizeService.writeJpeg(image, missingParent, 0.82f));

        Path valid = temp.resolve("valid.jpg");
        UploadImageResizeService.writeJpeg(image, valid, 0.82f);
        BufferedImage decoded = ImageIO.read(valid.toFile());
        assertThat(decoded.getWidth()).isEqualTo(32);
        assertThat(decoded.getHeight()).isEqualTo(32);

        // 기존 OutputStream 기반 ImageIO 출력과 바이트 단위로 동일한 JPEG를 생성한다.
        Path baseline = temp.resolve("baseline.jpg");
        var writer = ImageIO.getImageWritersByFormatName("jpg").next();
        var param = writer.getDefaultWriteParam();
        param.setCompressionMode(javax.imageio.ImageWriteParam.MODE_EXPLICIT);
        param.setCompressionQuality(0.82f);
        try (var out = Files.newOutputStream(baseline);
             var ios = ImageIO.createImageOutputStream(out)) {
            writer.setOutput(ios);
            writer.write(null, new javax.imageio.IIOImage(image, null, null), param);
        } finally {
            writer.dispose();
        }
        assertThat(Files.readAllBytes(valid)).isEqualTo(Files.readAllBytes(baseline));
    }

    @Test void globalSlotsLimitCardDetailAndPreviewTogetherAndScheduleOverflow() throws Exception {
        Path first = temp.resolve("first.png");
        Path second = temp.resolve("second.png");
        Path third = temp.resolve("third.png");
        var input = new BufferedImage(1800, 600, BufferedImage.TYPE_INT_RGB);
        for (Path source : new Path[]{first, second, third}) ImageIO.write(input, "png", source.toFile());

        var deferred = new ArrayList<Runnable>();
        var service = spy(new UploadImageResizeService(temp.toString(), deferred::add, 2_000));
        var occupied = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var active = new AtomicInteger();
        var maxActive = new AtomicInteger();
        doAnswer(invocation -> {
            int current = active.incrementAndGet();
            maxActive.accumulateAndGet(current, Math::max);
            try {
                if (!third.equals(invocation.getArgument(0))) {
                    occupied.countDown();
                    if (!release.await(5, TimeUnit.SECONDS)) throw new AssertionError("Variant slot was not released");
                }
                return invocation.callRealMethod();
            } finally {
                active.decrementAndGet();
            }
        }).when(service).createJpegVariant(any(), any(), anyInt());

        var executor = Executors.newFixedThreadPool(5);
        try {
            var detail = executor.submit(() -> service.ensureJpegVariant(first, UploadImageResizeService.DETAIL_WIDTH));
            var card = executor.submit(() -> service.requestJpegVariant(second, UploadImageResizeService.CARD_WIDTH));
            assertThat(occupied.await(5, TimeUnit.SECONDS)).isTrue();

            var timedOutDetail = executor.submit(
                    () -> service.requestJpegVariant(third, UploadImageResizeService.DETAIL_WIDTH)).get(5, TimeUnit.SECONDS);
            assertThat(timedOutDetail.path()).isNull();
            assertThat(timedOutDetail.timedOut()).isTrue();
            assertThat(deferred).hasSize(1);

            // 96px 미리보기도 480·1600과 같은 전역 슬롯을 공유한다.
            assertThat(executor.submit(() -> service.getOrCreatePreview(third)).get(2, TimeUnit.SECONDS)).isNull();
            assertThat(deferred).hasSize(2);

            // 폴백을 확인한 뒤에는 짧은 요청 제한 시간과 무관하게 슬롯 대기와 생성 공유를 검증한다.
            var waitingCard = executor.submit(() -> service.ensureJpegVariant(third, UploadImageResizeService.CARD_WIDTH));
            var sharingDetail = executor.submit(() -> service.ensureJpegVariant(first, UploadImageResizeService.DETAIL_WIDTH));
            assertThatExceptionOfType(TimeoutException.class).isThrownBy(() -> waitingCard.get(40, TimeUnit.MILLISECONDS));
            assertThatExceptionOfType(TimeoutException.class).isThrownBy(() -> sharingDetail.get(40, TimeUnit.MILLISECONDS));
            release.countDown();

            assertThat(waitingCard.get(5, TimeUnit.SECONDS)).isEqualTo(temp.resolve("thumbs/third.card2-480.jpg"));
            assertThat(sharingDetail.get(5, TimeUnit.SECONDS)).isEqualTo(detail.get(5, TimeUnit.SECONDS));
            assertThat(card.get(5, TimeUnit.SECONDS).path()).isEqualTo(temp.resolve("thumbs/second.card2-480.jpg"));
            assertThat(maxActive.get()).isLessThanOrEqualTo(2);
            verify(service, times(1)).createJpegVariant(eq(first), any(), eq(UploadImageResizeService.DETAIL_WIDTH));
        } finally {
            release.countDown();
            executor.shutdownNow();
        }
    }

    @Test void unboundedConcurrentDifferentFilesNeverExceedGlobalLimit() throws Exception {
        int fileCount = 6;
        var sources = new ArrayList<Path>();
        var input = new BufferedImage(1800, 600, BufferedImage.TYPE_INT_RGB);
        for (int i = 0; i < fileCount; i++) {
            Path source = temp.resolve("batch-" + i + ".png");
            ImageIO.write(input, "png", source.toFile());
            sources.add(source);
        }

        var service = spy(new UploadImageResizeService(temp.toString()));
        var active = new AtomicInteger();
        var maxActive = new AtomicInteger();
        doAnswer(invocation -> {
            int current = active.incrementAndGet();
            maxActive.accumulateAndGet(current, Math::max);
            try {
                Thread.sleep(30);
                return invocation.callRealMethod();
            } finally {
                active.decrementAndGet();
            }
        }).when(service).createJpegVariant(any(), any(), eq(UploadImageResizeService.DETAIL_WIDTH));

        var start = new CyclicBarrier(fileCount);
        var executor = Executors.newFixedThreadPool(fileCount);
        try {
            var futures = new ArrayList<Future<Path>>();
            for (Path source : sources) {
                futures.add(executor.submit(() -> {
                    start.await(5, TimeUnit.SECONDS);
                    return service.ensureJpegVariant(source, UploadImageResizeService.DETAIL_WIDTH);
                }));
            }
            for (Future<Path> future : futures) {
                assertThat(future.get(10, TimeUnit.SECONDS)).isNotNull();
            }
            assertThat(maxActive.get()).isLessThanOrEqualTo(2);
        } finally {
            executor.shutdownNow();
        }
    }

    @Test void detailRequestWhenOriginalFitsDoesNotScheduleBackground() throws Exception {
        Path source = temp.resolve("small.png");
        ImageIO.write(new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB), "png", source.toFile());
        var deferred = new ArrayList<Runnable>();
        var service = new UploadImageResizeService(temp.toString(), deferred::add, 150);

        var result = service.requestJpegVariant(source, UploadImageResizeService.DETAIL_WIDTH);
        assertThat(result.path()).isNull();
        assertThat(result.timedOut()).isFalse();
        assertThat(deferred).isEmpty();
    }
}
