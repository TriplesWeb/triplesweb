package com.example.triplesweb.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.regex.Pattern;

@Component
@RequiredArgsConstructor
@Slf4j
public class SocialMediaUploadFiles {
    public static final String DIRECTORY = "media-social";
    public static final String ARTICLE_DIRECTORY = "article-admin";
    public static final String ARTICLE_VIDEO_ROOT = "/uploads/videos/" + ARTICLE_DIRECTORY;
    private static final Pattern ARTICLE_VIDEO_URL = Pattern.compile(ARTICLE_VIDEO_ROOT
            + "/[0-9]{4}-[0-9]{2}-[0-9]{2}/[a-f0-9]{32}\\.(mp4|m4v|mov|webm)");
    private static final long MAX_VIDEO_BYTES = 500L * 1024 * 1024;
    private static final long MAX_COVER_BYTES = 10L * 1024 * 1024;
    private static final String FILE_PATH = "/media-social/[0-9]{4}-[0-9]{2}-[0-9]{2}/[a-f0-9]{32}";
    private static final Pattern VIDEO_URL = Pattern.compile("/uploads/videos" + FILE_PATH + "\\.(mp4|m4v|mov|webm)");
    private static final Pattern COVER_URL = Pattern.compile("/uploads/images" + FILE_PATH + "\\.(jpg|jpeg|png|webp)");

    private final FileStorageService storage;

    @Value("${media.social.max-video-bytes:" + MAX_VIDEO_BYTES + "}")
    private long configuredVideoBytes = MAX_VIDEO_BYTES;

    public long maxVideoBytes() {
        return Math.min(configuredVideoBytes, MAX_VIDEO_BYTES);
    }

    public long maxCoverBytes() {
        return MAX_COVER_BYTES;
    }

    public void validate(MultipartFile file, boolean cover) throws IOException {
        String label = cover ? "커버 이미지" : "영상 파일";
        if (file == null || file.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, label + "을 선택해 주세요.");
        }
        long limit = cover ? maxCoverBytes() : maxVideoBytes();
        if (file.getSize() > limit) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    label + "의 크기 상한은 " + limit / 1024 / 1024 + "MB입니다.");
        }
        String name = file.getOriginalFilename();
        int dot = name == null ? -1 : name.lastIndexOf('.');
        String extension = dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        byte[] header;
        try (var input = file.getInputStream()) {
            header = input.readNBytes(12);
        }
        boolean valid = cover ? switch (extension) {
            case "jpg", "jpeg" -> header.length >= 3 && header[0] == (byte) 0xff
                    && header[1] == (byte) 0xd8 && header[2] == (byte) 0xff;
            case "png" -> Arrays.equals(header, 0, Math.min(8, header.length),
                    new byte[]{(byte) 0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a}, 0, 8);
            case "webp" -> signature(header, 0, "RIFF") && signature(header, 8, "WEBP");
            default -> false;
        } : switch (extension) {
            case "mp4", "m4v", "mov" -> signature(header, 4, "ftyp");
            case "webm" -> header.length >= 4 && header[0] == 0x1a && header[1] == 0x45
                    && header[2] == (byte) 0xdf && header[3] == (byte) 0xa3;
            default -> false;
        };
        if (!valid) {
            throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, label + "의 형식을 확인해 주세요.");
        }
    }

    private static boolean signature(byte[] header, int offset, String value) {
        return header.length >= offset + value.length()
                && value.equals(new String(header, offset, value.length(), StandardCharsets.US_ASCII));
    }

    public String save(MultipartFile file) throws IOException {
        return storage.saveWithMeta(file, DIRECTORY).getUrl();
    }

    public String saveArticleVideo(MultipartFile file) throws IOException {
        validate(file, false);
        return storage.saveWithMeta(file, ARTICLE_DIRECTORY).getUrl();
    }

    public static boolean isArticleVideoUrl(String url) {
        return url != null && ARTICLE_VIDEO_URL.matcher(url).matches();
    }

    public void delete(String video, String cover) {
        if (isVideoUrl(video)) delete(video);
        if (isCoverUrl(cover)) delete(cover);
    }

    public static boolean isVideoUrl(String url) {
        return url != null && VIDEO_URL.matcher(url).matches();
    }

    public static boolean isCoverUrl(String url) {
        return url != null && COVER_URL.matcher(url).matches();
    }

    private void delete(String path) {
        try {
            if (!storage.deleteFile(path)) log.warn("릴스·틱톡 업로드 파일을 찾을 수 없습니다. {}", path);
        } catch (RuntimeException ex) {
            log.warn("릴스·틱톡 업로드 파일을 삭제하지 못했습니다. {}", path, ex);
        }
    }
}
