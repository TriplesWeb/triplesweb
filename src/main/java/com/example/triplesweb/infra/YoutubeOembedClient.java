package com.example.triplesweb.infra;

import com.example.triplesweb.util.YoutubeIdExtractor;
import lombok.Data;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * YouTube oEmbed HTTP API로 제목·썸네일 등 메타데이터를 조회한다(외부 API, DB 미사용).
 */
@Component
public class YoutubeOembedClient {
    private final RestTemplate rest;

    public YoutubeOembedClient() {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2_000);
        factory.setReadTimeout(3_000);
        this.rest = new RestTemplate(factory);
    }

    public OembedResponse fetch(String urlOrId) {
        String videoId = YoutubeIdExtractor.extract(urlOrId);
        if (videoId == null || !videoId.matches("^[a-zA-Z0-9_-]{11}$")) return null;

        try {
            String targetUrl = "https://www.youtube.com/watch?v=" + videoId;
            String requestUrl = "https://www.youtube.com/oembed?format=json&url="
                    + URLEncoder.encode(targetUrl, StandardCharsets.UTF_8);
            OembedResponse response = rest.getForObject(URI.create(requestUrl), OembedResponse.class);
            if (response == null || response.getTitle() == null || response.getTitle().isBlank()) return null;
            if (response.getThumbnail_url() == null || response.getThumbnail_url().isBlank()) {
                response.setThumbnail_url("https://img.youtube.com/vi/" + videoId + "/hqdefault.jpg");
            }
            return response;
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    @Data
    public static class OembedResponse {
        private String title;
        private String author_name;
        private String thumbnail_url;
        private int thumbnail_width;
        private int thumbnail_height;
    }
}