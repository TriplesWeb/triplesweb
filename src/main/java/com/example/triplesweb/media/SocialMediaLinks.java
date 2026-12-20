package com.example.triplesweb.media;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.beans.factory.annotation.Value;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class SocialMediaLinks {
    private static final Set<String> TIKTOK = Set.of("tiktok.com", "www.tiktok.com");
    private static final Set<String> TIKTOK_SHARE = Set.of("vm.tiktok.com", "vt.tiktok.com");
    private static final Set<String> INSTAGRAM = Set.of("instagram.com", "www.instagram.com");
    private static final Pattern TIKTOK_VIDEO = Pattern.compile("/(@[a-zA-Z0-9._]+)/video/([0-9]{1,28})/?");
    private static final Pattern TIKTOK_CODE = Pattern.compile("/[a-zA-Z0-9_-]{1,64}/?");
    private static final Pattern INSTAGRAM_REEL = Pattern.compile("/reel/([a-zA-Z0-9_-]{1,28})/?");
    private static final Duration TIMEOUT = Duration.ofSeconds(3);
    private static final int MAX_EMBED_SIZE = 96_000;

    private final ObjectMapper json;
    private final HttpClient http;
    private final String instagramToken;

    @Autowired
    public SocialMediaLinks(ObjectMapper json,
                            @Value("${media.instagram.oembed-token:${MEDIA_INSTAGRAM_OEMBED_TOKEN:}}") String instagramToken) {
        this(json, HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build(),
                instagramToken);
    }

    SocialMediaLinks(ObjectMapper json, HttpClient http) {
        this(json, http, "");
    }

    private SocialMediaLinks(ObjectMapper json, HttpClient http, String instagramToken) {
        this.json = json;
        this.http = http;
        this.instagramToken = instagramToken.strip();
    }

    public record Post(MediaProvider provider, String id, String url) {
        public String storageKey() {
            return (provider == MediaProvider.TIKTOK ? "tt:" : "ig:") + id;
        }
    }

    public static boolean isStorageKey(String key) {
        return key != null && key.matches("(?:tt:[0-9]{1,28}|ig:[A-Za-z0-9_-]{1,28})");
    }

    public static Post canonicalPost(MediaProvider provider, String raw) {
        URI url = safeUri(raw);
        Post post = directPost(provider, url);
        if (post == null) throw invalid();
        return post;
    }

    public Post resolve(MediaProvider provider, String raw) {
        URI url = safeUri(raw);
        Post post = directPost(provider, url);
        if (post != null) return post;
        if (provider == MediaProvider.TIKTOK) {
            for (int i = 0; i <= 3; i++) {
                Post direct = tiktokVideo(url);
                if (direct != null) return direct;
                if (i == 3 || !TIKTOK_SHARE.contains(host(url)) || !TIKTOK_CODE.matcher(url.getRawPath()).matches()) break;
                url = followTikTokShare(url);
            }
        }
        throw invalid();
    }

    private static Post directPost(MediaProvider provider, URI url) {
        if (provider == MediaProvider.INSTAGRAM && INSTAGRAM.contains(host(url))) {
            var match = INSTAGRAM_REEL.matcher(url.getRawPath());
            if (match.matches()) {
                String id = match.group(1);
                return new Post(provider, id, "https://www.instagram.com/reel/" + id + "/");
            }
        }
        return provider == MediaProvider.TIKTOK ? tiktokVideo(url) : null;
    }

    private static Post tiktokVideo(URI url) {
        if (!TIKTOK.contains(host(url))) return null;
        var match = TIKTOK_VIDEO.matcher(url.getRawPath());
        return match.matches() ? new Post(MediaProvider.TIKTOK, match.group(2),
                "https://www.tiktok.com/" + match.group(1) + "/video/" + match.group(2)) : null;
    }

    private URI followTikTokShare(URI url) {
        try {
            URI endpoint = URI.create("https://" + host(url) + url.getRawPath());
            var response = http.send(HttpRequest.newBuilder(endpoint).timeout(TIMEOUT).GET().build(),
                    HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                if (Set.of(301, 302, 303, 307, 308).contains(response.statusCode())) {
                    return safeUri(endpoint.resolve(response.headers().firstValue("location").orElseThrow(SocialMediaLinks::invalid)).toString());
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | IllegalArgumentException ignored) {
            // A full post URL can still be registered if the short link cannot be expanded.
        }
        throw new IllegalArgumentException("TikTok 공유 링크를 열 수 없습니다. 전체 동영상 주소를 입력해 주세요.");
    }

    private record EmbedResult(boolean available, long checkedAt) {}
    private static final long EMBED_TTL = Duration.ofMinutes(10).toNanos();
    private final Map<String, EmbedResult> embedCache = new LinkedHashMap<>(16, 0.75f, true);

    public boolean instagramEmbeddable(String canonicalUrl) {
        synchronized (embedCache) {
            EmbedResult previous = embedCache.get(canonicalUrl);
            if (previous != null && System.nanoTime() - previous.checkedAt() < EMBED_TTL) {
                return previous.available();
            }
        }
        boolean available = checkInstagramEmbed(canonicalUrl);
        synchronized (embedCache) {
            embedCache.put(canonicalUrl, new EmbedResult(available, System.nanoTime()));
            if (embedCache.size() > 500) embedCache.remove(embedCache.keySet().iterator().next());
        }
        return available;
    }

    /** Verify the public Instagram embed and use only its validated permalink. */
    private boolean checkInstagramEmbed(String canonicalUrl) {
        URI endpoint = URI.create("https://graph.facebook.com/v27.0/instagram_oembed?omitscript=true&url=" +
                URLEncoder.encode(canonicalUrl, StandardCharsets.UTF_8));
        try {
            HttpRequest.Builder request = HttpRequest.newBuilder(endpoint).timeout(TIMEOUT).GET();
            if (!instagramToken.isEmpty()) request.header("Authorization", "Bearer " + instagramToken);
            var response = http.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
            try (var body = response.body()) {
                if (response.statusCode() != 200) return false;
                byte[] payload = body.readNBytes(MAX_EMBED_SIZE + 1);
                if (payload.length > MAX_EMBED_SIZE) return false;
                var document = json.readTree(payload);
                if (document == null) return false;
                String html = document.path("html").asText();
                var block = Jsoup.parse(html).selectFirst("blockquote[data-instgrm-permalink]");
                return block != null && canonicalUrl.equals(resolve(MediaProvider.INSTAGRAM,
                        block.attr("data-instgrm-permalink")).url());
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (IOException | IllegalArgumentException ignored) {
            // The original link remains usable when Instagram cannot be embedded.
        }
        return false;
    }

    private static URI safeUri(String raw) {
        if (raw == null || raw.isBlank() || raw.length() > 2048) throw invalid();
        URI url;
        try {
            url = URI.create(raw.trim());
        } catch (IllegalArgumentException ex) {
            throw invalid();
        }
        if (!"https".equalsIgnoreCase(url.getScheme()) || url.getHost() == null
                || url.getRawUserInfo() != null || (url.getPort() != -1 && url.getPort() != 443)
                || url.getRawPath() == null) throw invalid();
        return url;
    }

    private static String host(URI url) {
        return url.getHost().toLowerCase(Locale.ROOT);
    }

    private static IllegalArgumentException invalid() {
        return new IllegalArgumentException("선택한 플랫폼의 TikTok 동영상 또는 Instagram 릴스 주소를 입력해 주세요.");
    }
}
