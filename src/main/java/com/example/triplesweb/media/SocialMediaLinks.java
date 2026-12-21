package com.example.triplesweb.media;

import java.net.URI;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

public final class SocialMediaLinks {
    private static final Pattern STORAGE_KEY = Pattern.compile("(?:tt|ig):[A-Za-z0-9_-]{1,28}");

    private SocialMediaLinks() {}

    public static boolean isStorageKey(String value) {
        return value != null && STORAGE_KEY.matcher(value).matches();
    }

    public static boolean supports(MediaProvider provider) {
        return provider == MediaProvider.TIKTOK || provider == MediaProvider.INSTAGRAM;
    }

    public static String newToken() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 20);
    }

    public static String storageKey(MediaProvider provider, String token) {
        return (provider == MediaProvider.TIKTOK ? "tt:" : "ig:") + token;
    }

    public static String sourceUrl(MediaProvider provider, String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.strip();
        URI uri = null;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException ignored) {
            // 잘못된 주소에는 같은 입력 안내를 반환한다.
        }
        if (supports(provider) && value.length() <= 512 && uri != null
                && "https".equalsIgnoreCase(uri.getScheme()) && uri.getRawUserInfo() == null
                && uri.getHost() != null && (uri.getPort() == -1 || uri.getPort() == 443)) {
            String host = uri.getHost().toLowerCase(Locale.ROOT);
            String domain = provider == MediaProvider.TIKTOK ? "tiktok.com" : "instagram.com";
            if (host.equals(domain) || host.endsWith("." + domain)) return value;
        }
        throw new IllegalArgumentException("선택한 플랫폼의 HTTPS 원본 링크를 512자 이하로 입력해 주세요.");
    }
}
