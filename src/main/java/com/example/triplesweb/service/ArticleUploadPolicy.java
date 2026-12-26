package com.example.triplesweb.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Locale;
import java.util.Set;

@Component
public final class ArticleUploadPolicy {
    private static final Set<String> IMAGES = Set.of("jpg", "jpeg", "jfif", "png", "gif", "webp", "bmp", "heic", "heif", "avif");
    private static final Set<String> VIDEOS = Set.of("mp4", "mov", "m4v", "avi", "mkv", "webm");

    private final DataSize imageLimit;
    private final DataSize videoLimit;

    public ArticleUploadPolicy(@Value("${upload.public.max-image-size:20MB}") DataSize imageLimit,
                               @Value("${upload.public.max-video-size:100MB}") DataSize videoLimit) {
        if (imageLimit.toBytes() <= 0 || videoLimit.toBytes() <= 0) {
            throw new IllegalArgumentException("Public article file limits must be positive");
        }
        this.imageLimit = imageLimit;
        this.videoLimit = videoLimit;
    }

    public Rejection checkFormFiles(List<MultipartFile> files) {
        if (files == null) return null;
        for (MultipartFile file : files) {
            if (file == null || (file.isEmpty() && !StringUtils.hasLength(file.getOriginalFilename()))) continue;
            Rejection rejection = check(file);
            if (rejection != null) return rejection;
        }
        return null;
    }

    public Rejection check(MultipartFile file) {
        String filename = file.getOriginalFilename();
        String extension = filename == null ? null : StringUtils.getFilenameExtension(StringUtils.cleanPath(filename));
        String normalized = extension == null ? "" : extension.toLowerCase(Locale.ROOT);
        if (IMAGES.contains(normalized)) {
            return checkSize(file, imageLimit, "이미지 파일의 크기 한도를 초과했습니다.");
        }
        if (VIDEOS.contains(normalized)) {
            return checkSize(file, videoLimit, "영상 파일의 크기 한도를 초과했습니다.");
        }
        return new Rejection(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "지원하지 않는 파일 형식입니다.");
    }

    private Rejection checkSize(MultipartFile file, DataSize limit, String message) {
        return file.getSize() > limit.toBytes() ? new Rejection(HttpStatus.PAYLOAD_TOO_LARGE, message) : null;
    }

    public record Rejection(HttpStatus status, String message) {}
}
