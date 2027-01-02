package com.example.triplesweb.service;

import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.entity.SavedMeta;
import com.example.triplesweb.media.FileStorageException;
import jakarta.annotation.Nullable;
import jakarta.annotation.PreDestroy;
import lombok.SneakyThrows;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * {@link FileStorageService} 구현체. 업로드 루트 아래 이미지·영상·기타 파일을 날짜/하위폴더로 저장한다.
 * UUID 파일명, 공개 {@code /uploads/} URL, 경로 탈출 방지, 삭제 시 사이드카 정리를 수행한다.
 */
@Service
public class FileStorageServiceImpl implements FileStorageService {

    private final String uploadRoot;
    private final UploadSyncService uploadSyncService;
    private final UploadImageResizeService imageResizeService;
    /** 업로드 이미지 변형 미리 생성 전용. */
    private final Executor cardWarmExecutor;

    @Autowired
    public FileStorageServiceImpl(
            @Value("${file.upload-dir}") String uploadRoot,
            UploadSyncService uploadSyncService,
            UploadImageResizeService imageResizeService
    ) {
        this(uploadRoot, uploadSyncService, imageResizeService, defaultCardWarmExecutor());
    }

    /** 테스트용 생성자. */
    FileStorageServiceImpl(String uploadRoot, UploadSyncService uploadSyncService) {
        this(uploadRoot, uploadSyncService, null, Runnable::run);
    }

    FileStorageServiceImpl(
            String uploadRoot,
            UploadSyncService uploadSyncService,
            UploadImageResizeService imageResizeService,
            Executor cardWarmExecutor
    ) {
        this.uploadRoot = uploadRoot;
        this.uploadSyncService = uploadSyncService;
        this.imageResizeService = imageResizeService;
        this.cardWarmExecutor = cardWarmExecutor;
    }

    private static Executor defaultCardWarmExecutor() {
        return new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS, new ArrayBlockingQueue<>(64), r -> {
            Thread t = new Thread(r, "upload-card-warm");
            t.setDaemon(true);
            return t;
        }, (task, executor) -> org.slf4j.LoggerFactory.getLogger(FileStorageServiceImpl.class)
                .warn("이미지 변형 미리 생성 대기열이 가득 찼거나 종료됨"));
    }

    @PreDestroy
    void shutdownBackgroundExecutors() {
        if (cardWarmExecutor instanceof ExecutorService service) service.shutdown();
    }

    private static final Set<String> IMAGE_EXT = Set.of("jpg","jpeg","jfif","png","gif","webp","bmp");
    private static final Set<String> VIDEO_EXT = Set.of("mp4","mov","m4v","avi","mkv","webm");

    @Override
    public String save(MultipartFile file) {
        return saveFile(file, null, null).getUrl();
    }

    @Override
    public String save(MultipartFile file, MediaType type) {
        return saveFile(file, type, null).getUrl();
    }

    @Override
    public SavedMeta saveWithMeta(MultipartFile file) {
        return saveFile(file, null, null);
    }

    // ✅ 하위폴더 지정 저장
    @Override
    public SavedMeta saveWithMeta(MultipartFile file, @Nullable String subdir) {
        return saveFile(file, null, subdir);
    }

    // ✅ 기존 2-인자 오버로드 유지(내부에서 3-인자로 위임)
    private SavedMeta saveFile(MultipartFile file, @Nullable MediaType forceType) {
        return saveFile(file, forceType, null);
    }

    // ✅ 실제 저장 로직(하위폴더 지원)
    private SavedMeta saveFile(MultipartFile file, @Nullable MediaType forceType, @Nullable String subdir) {
        if (file == null || file.isEmpty()) throw new IllegalStateException("빈 파일 입니다.");

        String originalName = StringUtils.cleanPath(Objects.requireNonNull(file.getOriginalFilename()));
        String ext = getExtension(originalName);
        String today = LocalDate.now().toString();

        boolean isImage = IMAGE_EXT.contains(ext);
        boolean isVideo = VIDEO_EXT.contains(ext);
        MediaType type = (forceType != null) ? forceType : inferType(isImage, isVideo);

        String typeDir = switch (type) {
            case IMAGE -> "images";
            case VIDEO -> "videos";
            default -> "files";
        };
        Path root = Paths.get(uploadRoot)
                .toAbsolutePath()
                .normalize();

        Path dir = (subdir == null || subdir.isBlank())
                ? root.resolve(typeDir).resolve(today)
                : root.resolve(typeDir).resolve(subdir).resolve(today);
        dir = dir.normalize();
        if (!dir.startsWith(root)) throw new FileStorageException("잘못된 업로드 하위 경로");
        try {
            if ((PublicArticlePhotos.DIRECTORY.equals(subdir) || SocialMediaUploadFiles.ARTICLE_DIRECTORY.equals(subdir))
                    && (Files.isSymbolicLink(dir) || Files.isSymbolicLink(dir.getParent())
                    || Files.isSymbolicLink(dir.getParent().getParent()))) {
                throw new IOException("Unexpected photo storage directory");
            }
            Files.createDirectories(dir);
        } catch (IOException e) {
            throw new FileStorageException("업로드 파일 생성 실패: " + dir, e);
        }

        String uuid = UUID.randomUUID().toString().replace("-", "");
        String savedName = ext.isEmpty() ? uuid : uuid + "." + ext;
        Path newPath = dir.resolve(savedName);

        String url = toPublicUrl(newPath);
        try {
            file.transferTo(newPath.toFile());
            writeOriginalNameSidecar(newPath, originalName);
            // 공유 파일: 로컬 저장분을 원격 uploads에도 남긴다.
            uploadSyncService.pushRelative(normalizeSavedName(url));
            // 소셜 커버와 오브젝트 뒷면은 원본을 사용한다.
            if (!SocialMediaUploadFiles.DIRECTORY.equals(subdir) && !ObjektBackImageFiles.DIRECTORY.equals(subdir)
                    && !PublicArticlePhotos.DIRECTORY.equals(subdir)) {
                warmImageVariants(newPath, isImage);
            }
        } catch (IOException | RuntimeException ex) {
            if (SocialMediaUploadFiles.DIRECTORY.equals(subdir) || ObjektBackImageFiles.DIRECTORY.equals(subdir)
                    || PublicArticlePhotos.DIRECTORY.equals(subdir) || SocialMediaUploadFiles.ARTICLE_DIRECTORY.equals(subdir)) {
                try {
                    deleteFile(url);
                } catch (RuntimeException cleanup) {
                    ex.addSuppressed(cleanup);
                }
            }
            if (ex instanceof RuntimeException runtime) throw runtime;
            throw new FileStorageException("파일 저장 실패: " + originalName, ex);
        }

        return SavedMeta.builder()
                .originalName(originalName)
                .savedName(savedName)
                .url(url)
                .size(file.getSize())
                .fileType(guessContentType(ext, type))
                .mediaType(type)
                .build();
    }

    @SneakyThrows
    @Override
    public boolean deleteFile(String fileChannel) {
        String relative = normalizeSavedName(fileChannel);
        if (relative == null || relative.isBlank()) return false;

        Path root = Paths.get(uploadRoot).toAbsolutePath().normalize();
        Path target = root.resolve(relative).normalize();
        Path sidecar = target.resolveSibling(target.getFileName().toString() + ".orig");
        if (!target.startsWith(root)) throw new FileStorageException("잘못된 경로: " + relative);
        try {
            Files.deleteIfExists(sidecar);
            boolean deleted = Files.deleteIfExists(target);
            UploadImageResizeService.deleteJpegVariants(root, target);
            uploadSyncService.deleteRelative(relative);
            return deleted;
        } catch (IOException e) {
            throw new FileStorageException("파일 삭제 실패: " + relative, e);
        }
    }

    private void warmImageVariants(Path localFile, boolean isImage) {
        if (!isImage || imageResizeService == null || localFile == null || cardWarmExecutor == null) return;
        cardWarmExecutor.execute(() -> {
            try {
                boolean animatedGif = localFile.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".gif");
                if (!animatedGif) {
                    imageResizeService.ensureJpegVariant(localFile, UploadImageResizeService.PREVIEW_WIDTH);
                }
                imageResizeService.ensureJpegVariant(localFile, UploadImageResizeService.CARD_WIDTH);
                if (!animatedGif) {
                    imageResizeService.ensureJpegVariant(localFile, UploadImageResizeService.DETAIL_WIDTH);
                }
            } catch (Exception e) {
                org.slf4j.LoggerFactory.getLogger(FileStorageServiceImpl.class)
                        .warn("이미지 변형 미리 생성 실패 {}: {}", localFile.getFileName(), e.toString());
            }
        });
    }

    private String getExtension(String name) {
        if (name == null) return "";
        int idx = name.lastIndexOf('.');
        return (idx < 0 || idx == name.length()-1) ? "" : name.substring(idx+1).toLowerCase(Locale.ROOT);
    }
    private MediaType inferType(boolean isImage, boolean isVideo) {
        if (isImage) return MediaType.IMAGE;
        if (isVideo) return MediaType.VIDEO;
        return MediaType.OTHER;
    }
    private String toPublicUrl(Path absolutePath) {
        Path root = Paths.get(uploadRoot).toAbsolutePath().normalize();
        Path relative = root.relativize(absolutePath.toAbsolutePath().normalize());
        return "/uploads/" + relative.toString().replace("\\","/");
    }
    private String normalizeSavedName(String input) {
        if (input == null) return "";
        String s = input.replace("\\","/");
        return s.startsWith("/uploads/") ? s.substring("/uploads/".length()) : s;
    }
    private String guessContentType(String ext, MediaType type) {
        if (type == MediaType.IMAGE) return switch (ext) {
            case "", "jpg", "jpeg", "jfif" -> "image/jpeg";
            case "webp" -> "image/webp";
            default -> "image/" + ext;
        };
        if (type == MediaType.VIDEO) return "video/" + (ext.isEmpty() ? "mp4" : ext);
        return "application/octet-stream";
    }
    @Override
    public String toRelativePath(String fileChannel) {
        // 이미 구현해둔 normalize 로직 재사용
        return normalizeSavedName(fileChannel); // "/uploads/..." 시작하면 접두어 제거
    }
    @Override
    public Path resolvePhysicalPath(String fileChannel) {
        String relative = toRelativePath(fileChannel);
        Path root = Paths.get(uploadRoot).toAbsolutePath().normalize();
        Path target = root.resolve(relative).normalize();

        // 보안상 업로드 루트 밖으로 나가지 못하도록 확인
        if (!target.startsWith(root)) {
            throw new FileStorageException("잘못된 경로: " + fileChannel);
        }
        return target;
    }
    private void writeOriginalNameSidecar(Path savedPath, String originalName) {
        Path sidecar = savedPath.resolveSibling(savedPath.getFileName().toString() + ".orig");
        try {
            Files.writeString(sidecar, originalName == null ? "" : originalName,
                    StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING);
        } catch (IOException e) {
            // 로깅만 하고 지나가도 됨
        }
    }
    @Override
    public @Nullable String readOriginalName(String fileChannel) {
        String relative = toRelativePath(fileChannel);
        Path p = resolvePhysicalPath(relative);
        Path sidecar = p.resolveSibling(p.getFileName().toString() + ".orig");
        try {
            if (Files.exists(sidecar)) {
                return Files.readString(sidecar).trim();
            }
        } catch (IOException ignored) {}
        return null;
    }

    @Override
    public void deleteSidecar(String fileChannel) {
        String relative = toRelativePath(fileChannel);
        Path p = resolvePhysicalPath(relative);
        Path sidecar = p.resolveSibling(p.getFileName().toString() + ".orig");
        try { Files.deleteIfExists(sidecar); } catch (IOException ignored) {}
    }
}
