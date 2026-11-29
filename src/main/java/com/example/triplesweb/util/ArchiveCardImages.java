package com.example.triplesweb.util;

import com.example.triplesweb.service.UploadImageResizeService;

import java.util.regex.Pattern;

/** 아카이브 그리드 카드용 미리보기 URL. */
public final class ArchiveCardImages {
    private static final Pattern GIF_URL = Pattern.compile("^[^?#]*\\.gif(?:[?#].*)?$", Pattern.CASE_INSENSITIVE);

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
}
