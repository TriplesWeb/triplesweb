package com.example.triplesweb.util;

import com.example.triplesweb.entity.Archive;
import com.example.triplesweb.service.UploadImageResizeService;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.regex.Pattern;

/** 아카이브 그리드 카드용 미리보기 URL. */
public final class ArchiveCardImages {
    private static final Pattern GIF_URL = Pattern.compile("^[^?#]*\\.gif(?:[?#].*)?$", Pattern.CASE_INSENSITIVE);
    private static final ObjectMapper JSON = new ObjectMapper();

    private ArchiveCardImages() {}

    public static boolean isGif(String url) {
        return url != null && GIF_URL.matcher(url.trim()).matches();
    }

    public static String reducedMotionGifUrl(String url) {
        if (!url.startsWith("/uploads/")) return ImageUrls.PLACEHOLDER;
        String uploadPath = url.split("[?#]", 2)[0];
        return previewUrl(uploadPath) + "&cached=1";
    }

    public static String previewUrl(String url) {
        if (url == null || url.isBlank()) return "";
        String value = url.trim();
        if (!value.startsWith("/uploads/")) return value;
        if (value.contains("?w=") || value.contains("&w=")) return value;
        return value + (value.contains("?") ? "&" : "?") + "w=" + UploadImageResizeService.CARD_WIDTH;
    }

    /** 아카이브 목록 카드({@code archive-photo-card.mustache}의 {@code previewUrl})와 같은 사진 미리보기 원본 URL. */
    public static String photoPreviewSource(Archive archive, List<String> imageUrls) {
        String coverUrl = archive == null || archive.getFile() == null || archive.getFile().getUrl() == null
                ? ""
                : archive.getFile().getUrl().trim();
        List<String> resolved = imageUrls == null ? List.of() : imageUrls;
        if (!coverUrl.isEmpty() && resolved.contains(coverUrl)) {
            return coverUrl;
        }
        String primary = ArchiveImages.primary(resolved);
        if (primary != null && !primary.isBlank()) {
            return primary;
        }
        return coverUrl;
    }

    public static String cardPreviewUrl(String previewSource) {
        if (previewSource == null || previewSource.isBlank()) return "";
        return isGif(previewSource) ? previewSource : previewUrl(previewSource);
    }

    /** 아카이브 목록 카드({@code archive-photo-card.mustache}의 {@code previewUrl})와 같은 사진 미리보기 URL. */
    public static String photoPreviewUrl(Archive archive) {
        return photoPreviewUrl(archive, JSON);
    }

    public static String photoPreviewUrl(Archive archive, ObjectMapper objectMapper) {
        if (archive == null) return "";
        List<String> imageUrls;
        try {
            imageUrls = ArchiveImages.resolve(archive, objectMapper);
        } catch (IllegalArgumentException ex) {
            imageUrls = List.of();
        }
        if (imageUrls.isEmpty() && archive.getFile() != null && archive.getFile().getUrl() != null) {
            imageUrls = List.of(archive.getFile().getUrl());
        }
        return cardPreviewUrl(photoPreviewSource(archive, imageUrls));
    }
}
