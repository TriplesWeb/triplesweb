package com.example.triplesweb.service;

import jakarta.servlet.http.Part;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import javax.imageio.stream.MemoryCacheImageOutputStream;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;
import java.util.regex.Pattern;

@Service
@Slf4j
public class PublicArticlePhotos {
    public static final String DIRECTORY = "article-public";
    private static final String URL_ROOT = "/uploads/images/" + DIRECTORY;
    private static final Pattern PATH = Pattern.compile(URL_ROOT
            + "/[0-9]{4}-[0-9]{2}-[0-9]{2}/[0-9a-f]{32}[.]jpg");
    private static final String FIXED_NAME = "photo.jpg";
    private static final long MAX_FILE_BYTES = 5 * 1024L * 1024L;
    private static final int MAX_DIMENSION = 2048;
    private static final int MAX_JPEG_SCANS = 30;
    private static final Duration DEFAULT_ACQUIRE_TIMEOUT = Duration.ofSeconds(2);

    private final FileStorageService storage;
    private final ArticleFileService articleFiles;
    private final UploadSyncService sync;
    private final long maxTotal;
    private final Duration acquireTimeout;
    private final Semaphore processors = new Semaphore(2);
    private final Object sizeLock = new Object();
    private long storedBytes = -1;
    private long storageGeneration = 0;

    @Autowired
    public PublicArticlePhotos(FileStorageService storage, ArticleFileService articleFiles,
                               UploadSyncService sync,
                               @Value("${upload.public.max-total-size:2GB}") DataSize maxTotal) {
        this(storage, articleFiles, sync, maxTotal, DEFAULT_ACQUIRE_TIMEOUT);
    }

    PublicArticlePhotos(FileStorageService storage, ArticleFileService articleFiles,
                        UploadSyncService sync, DataSize maxTotal, Duration acquireTimeout) {
        this.storage = storage;
        this.articleFiles = articleFiles;
        this.sync = sync;
        this.maxTotal = maxTotal.toBytes();
        this.acquireTimeout = acquireTimeout;
    }

    public static boolean isPhotoPath(String url) {
        return url != null && PATH.matcher(url).matches();
    }

    public String upload(Part file) throws IOException {
        if (file.getSize() == 0) throw new RejectedPhoto(400, "빈 파일입니다.");
        if (file.getSize() > MAX_FILE_BYTES) throw new RejectedPhoto(413, "사진은 5MB까지 올릴 수 있습니다.");
        try {
            if (!processors.tryAcquire(acquireTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
                throw new RejectedPhoto(503, "사진을 처리 중입니다. 잠시 후 다시 시도해 주세요.");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new RejectedPhoto(503, "사진을 처리 중입니다. 잠시 후 다시 시도해 주세요.");
        }
        try {
            return save(reencode(file));
        } finally {
            processors.release();
        }
    }

    private byte[] reencode(Part file) throws IOException {
        byte[] rawBytes = readBounded(file);
        verifyJpegScans(rawBytes);
        BufferedImage pixels;
        try (var input = new MemoryCacheImageInputStream(new ByteArrayInputStream(rawBytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw unsupported();
            var reader = readers.next();
            try {
                if (!"JPEG".equalsIgnoreCase(reader.getFormatName())) throw unsupported();
                reader.setInput(input, true, true);
                int width = reader.getWidth(0);
                int height = reader.getHeight(0);
                if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
                    throw new RejectedPhoto(413, "사진의 가로·세로 크기가 너무 큽니다.");
                }
                pixels = reader.read(0);
            } finally {
                reader.dispose();
            }
        } catch (RejectedPhoto ex) {
            throw ex;
        } catch (IOException | RuntimeException ex) {
            throw unsupported();
        }
        if (pixels == null) throw unsupported();
        int width = pixels.getWidth();
        int height = pixels.getHeight();
        if (width <= 0 || height <= 0 || width > MAX_DIMENSION || height > MAX_DIMENSION) {
            throw new RejectedPhoto(413, "사진의 가로·세로 크기가 너무 큽니다.");
        }

        var sanitized = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        var graphics = sanitized.createGraphics();
        try {
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.drawImage(pixels, 0, 0, null);
        } finally {
            graphics.dispose();
        }
        var output = new ByteArrayOutputStream();
        try (var imageOutput = new MemoryCacheImageOutputStream(output)) {
            if (!ImageIO.write(sanitized, "JPEG", imageOutput)) throw new IOException("JPEG writer unavailable");
        }
        return output.toByteArray();
    }

    private static byte[] readBounded(Part file) throws IOException {
        try (var raw = file.getInputStream()) {
            var buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[8192];
            long total = 0;
            int read;
            while ((read = raw.read(chunk)) >= 0) {
                total += read;
                if (total > MAX_FILE_BYTES) {
                    throw new RejectedPhoto(413, "사진은 5MB까지 올릴 수 있습니다.");
                }
                buffer.write(chunk, 0, read);
            }
            if (total == 0) throw new RejectedPhoto(400, "빈 파일입니다.");
            return buffer.toByteArray();
        }
    }

    private static void verifyJpegScans(byte[] data) {
        if (data.length < 2 || (data[0] & 0xFF) != 0xFF || (data[1] & 0xFF) != 0xD8) {
            throw unsupported();
        }
        int scans = 0;
        int i = 2;
        while (i < data.length) {
            if ((data[i] & 0xFF) != 0xFF) {
                i++;
                continue;
            }
            while (i < data.length && (data[i] & 0xFF) == 0xFF) {
                i++;
            }
            if (i >= data.length) break;
            int marker = data[i++] & 0xFF;
            if (marker == 0x00 || marker == 0x01 || (marker >= 0xD0 && marker <= 0xD8)) {
                continue;
            }
            if (marker == 0xD9) {
                break;
            }
            if (marker == 0xDA) {
                if (++scans > MAX_JPEG_SCANS) throw unsupported();
            }
            if (i + 1 >= data.length) break;
            int length = ((data[i] & 0xFF) << 8) | (data[i + 1] & 0xFF);
            if (length < 2) throw unsupported();
            if (i + length > data.length) break;
            i += length;
        }
    }

    private String save(byte[] jpeg) throws IOException {
        Path root = photoRoot();
        synchronized (sizeLock) {
            if (storedBytes < 0) storedBytes = folderSize(root);
            long size = jpeg.length + FIXED_NAME.length();
            if (size > maxTotal - storedBytes) throw new RejectedPhoto(507, "사진 저장 공간이 부족합니다.");
            storedBytes += size;
            storageGeneration++;
        }
        // Keep the reservation if storage fails after writing any part of the file.
        return storage.saveWithMeta(new EncodedPhoto(jpeg), DIRECTORY).getUrl();
    }

    public boolean exists(String url) {
        return articleFiles.photoExists(url);
    }

    @Scheduled(initialDelay = 6, fixedDelay = 6, timeUnit = TimeUnit.HOURS)
    public void deleteExpiredPhotos() {
        if (sync.isActive()) return;
        try {
            Path root = photoRoot();
            Instant cutoff = Instant.now().minus(Duration.ofHours(24));
            // Finish the reference checks before removing any photos.
            articleFiles.deleteCheckedPhotos(expiredFiles(root, URL_ROOT, cutoff, PublicArticlePhotos::isPhotoPath));
            String videoUrl = SocialMediaUploadFiles.ARTICLE_VIDEO_ROOT;
            Path videos = storage.resolvePhysicalPath(videoUrl);
            articleFiles.deleteUnreferenced(expiredFiles(videos, videoUrl, cutoff,
                    SocialMediaUploadFiles::isArticleVideoUrl));
            long generationBefore;
            synchronized (sizeLock) {
                generationBefore = storageGeneration;
            }
            long measured = folderSize(root);
            synchronized (sizeLock) {
                storedBytes = (storageGeneration == generationBefore) ? measured : -1;
            }
        } catch (IOException | RuntimeException ex) {
            log.warn("오래된 게시글 사진을 정리하지 못했습니다.", ex);
        }
    }

    private List<String> expiredFiles(Path root, String urlRoot, Instant cutoff,
                                      Predicate<String> pathMatches) throws IOException {
        var expired = new ArrayList<String>();
        if (Files.isSymbolicLink(root.getParent()) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) return expired;
        try (var paths = Files.walk(root, 2)) {
            for (Path file : (Iterable<Path>) paths::iterator) {
                String url = urlRoot + "/" + root.relativize(file).toString().replace('\\', '/');
                if (!pathMatches.test(url)) continue;
                var attrs = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (attrs.isRegularFile() && attrs.lastModifiedTime().toInstant().isBefore(cutoff)
                        && !articleFiles.isReferenced(ArticleFileService.fileStem(url))) {
                    expired.add(url);
                }
            }
        }
        return expired;
    }

    private Path photoRoot() throws IOException {
        Path root = storage.resolvePhysicalPath(URL_ROOT);
        if (Files.isSymbolicLink(root) || Files.isSymbolicLink(root.getParent())) {
            throw new IOException("Unexpected photo storage directory");
        }
        return root;
    }

    private static long folderSize(Path root) throws IOException {
        if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) return 0;
        long size = 0;
        try (var files = Files.walk(root)) {
            for (Path file : (Iterable<Path>) files::iterator) {
                var attrs = Files.readAttributes(file, BasicFileAttributes.class, LinkOption.NOFOLLOW_LINKS);
                if (attrs.isRegularFile()) size += attrs.size();
            }
        }
        return size;
    }

    public static final class RejectedPhoto extends RuntimeException {
        private final int status;

        public RejectedPhoto(int status, String message) {
            super(message);
            this.status = status;
        }

        public int status() {
            return status;
        }
    }

    private static RejectedPhoto unsupported() {
        return new RejectedPhoto(415, "읽을 수 있는 사진을 선택해 주세요.");
    }

    private record EncodedPhoto(byte[] jpeg) implements MultipartFile {
        @Override public String getName() { return "file"; }
        @Override public String getOriginalFilename() { return FIXED_NAME; }
        @Override public String getContentType() { return "image/jpeg"; }
        @Override public boolean isEmpty() { return false; }
        @Override public long getSize() { return jpeg.length; }
        @Override public byte[] getBytes() { return jpeg.clone(); }
        @Override public ByteArrayInputStream getInputStream() { return new ByteArrayInputStream(jpeg); }
        @Override public void transferTo(File destination) throws IOException { Files.write(destination.toPath(), jpeg); }
    }
}
