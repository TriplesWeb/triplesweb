package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;

/**
 * Persistent address <-> nickname cache ({@code cosmo_user_cache}) backed by
 * COSMO official {@code /bff/v3/users/search?nickname=...} (authenticated via {@link CosmoTokenProvider})
 * with safe fallback to local cache prefix search.
 */
@Service
public class CosmoUserCacheService {

    public record CachedUser(String address, String nickname, String profileImageUrl) {}

    private final JdbcTemplate jdbc;
    private final CosmoTokenProvider tokens;
    private final RestClient cosmo;

    @Autowired
    public CosmoUserCacheService(
            JdbcTemplate jdbc,
            CosmoTokenProvider tokens,
            @Value("${gravity.cosmo-api-base-url:https://api.cosmo.fans}") String cosmoUrl) {
        this.jdbc = jdbc;
        this.tokens = tokens;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.cosmo = RestClient.builder().baseUrl(cosmoUrl).requestFactory(factory).build();
    }

    CosmoUserCacheService(JdbcTemplate jdbc, CosmoTokenProvider tokens, RestClient cosmo) {
        this.jdbc = jdbc;
        this.tokens = tokens;
        this.cosmo = cosmo;
    }

    public void remember(String address, String nickname, String profileImageUrl) {
        if (jdbc == null) return;
        String addr = normalizeAddress(address);
        String name = nickname == null ? "" : nickname.trim();
        if (addr == null || name.isBlank() || name.length() > 120) return;
        String image = profileImageUrl == null ? "" : profileImageUrl.trim();
        if (image.length() > 500) image = "";
        long now = System.currentTimeMillis();
        jdbc.update("""
                INSERT INTO cosmo_user_cache (address, nickname, profile_image_url, updated_at_ms)
                VALUES (?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE
                    nickname = VALUES(nickname),
                    profile_image_url = CASE WHEN VALUES(profile_image_url) <> '' THEN VALUES(profile_image_url) ELSE profile_image_url END,
                    updated_at_ms = VALUES(updated_at_ms)
                """, addr, name, image, now);
    }

    public Optional<String> findNicknameByAddress(String address) {
        if (jdbc == null) return Optional.empty();
        String addr = normalizeAddress(address);
        if (addr == null) return Optional.empty();
        String found = jdbc.query("""
                SELECT nickname FROM cosmo_user_cache WHERE address = ? LIMIT 1
                """, rs -> rs.next() ? rs.getString("nickname") : null, addr);
        return found == null || found.isBlank() ? Optional.empty() : Optional.of(found);
    }

    public List<CachedUser> searchPrefixFromCache(String prefix, int limit) {
        if (jdbc == null) return List.of();
        String term = prefix == null ? "" : prefix.trim();
        if (term.isBlank()) return List.of();
        int cap = Math.max(1, Math.min(limit, 50));
        String pattern = escapeLike(term.toLowerCase(Locale.ROOT)) + "%";
        return jdbc.query("""
                SELECT address, nickname, profile_image_url
                FROM cosmo_user_cache
                WHERE LOWER(nickname) LIKE ? ESCAPE '\\'
                ORDER BY updated_at_ms DESC
                LIMIT ?
                """, (rs, rowNum) -> new CachedUser(
                rs.getString("address"),
                rs.getString("nickname"),
                rs.getString("profile_image_url")), pattern, cap);
    }

    public List<CachedUser> searchCosmoOfficial(String prefix, int limit) {
        String term = prefix == null ? "" : prefix.trim();
        if (term.isBlank() || term.contains("/") || term.contains(" ")) {
            return List.of();
        }
        int cap = Math.max(1, Math.min(limit, 20));
        if (tokens != null && tokens.isConfigured()) {
            try {
                JsonNode response = fetchOfficialSearch(term, cap);
                List<CachedUser> parsed = parseUsers(response, cap);
                for (CachedUser user : parsed) {
                    remember(user.address(), user.nickname(), user.profileImageUrl());
                }
                if (!parsed.isEmpty()) {
                    return parsed;
                }
            } catch (RuntimeException ignored) {
                // Fall back to local cache so autocomplete stays available on upstream/auth hiccups.
            }
        }
        return searchPrefixFromCache(term, cap);
    }

    private JsonNode fetchOfficialSearch(String term, int cap) {
        String token = tokens.accessToken();
        try {
            return executeSearch(term, cap, token);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() != 401) throw ex;
            String refreshed = tokens.afterUnauthorized(token);
            return executeSearch(term, cap, refreshed);
        }
    }

    private JsonNode executeSearch(String term, int cap, String token) {
        return cosmo.get().uri(builder -> builder
                        .path("/bff/v3/users/search")
                        .queryParam("nickname", term)
                        .queryParam("skip", 0)
                        .queryParam("take", cap)
                        .build())
                .header("Authorization", "Bearer " + token)
                .header("User-Agent", "triplesweb/1.0")
                .exchange((request, reply) -> {
                    if (!reply.getStatusCode().is2xxSuccessful()) {
                        throw new RestClientResponseException("COSMO user search failed",
                                reply.getStatusCode().value(), "", null, new byte[0], StandardCharsets.UTF_8);
                    }
                    String body = new String(reply.getBody().readAllBytes(), StandardCharsets.UTF_8);
                    return tokens.decodeResponse(body, "1".equals(reply.getHeaders().getFirst("x-cosmo-encrypted")));
                });
    }

    private static List<CachedUser> parseUsers(JsonNode root, int cap) {
        if (root == null) return List.of();
        JsonNode array = root.path("results").isArray() ? root.path("results")
                : (root.path("users").isArray() ? root.path("users") : null);
        if (array == null) return List.of();
        List<CachedUser> users = new ArrayList<>();
        for (JsonNode node : array) {
            String nickname = node.path("nickname").asText("").trim();
            String address = normalizeAddress(node.path("address").asText(""));
            if (nickname.isBlank() || nickname.length() > 40 || nickname.contains("/") || nickname.contains(" ")) {
                continue;
            }
            String image = node.path("profileImageUrl").asText("");
            if (image.isBlank() && node.path("userProfiles").isArray() && !node.path("userProfiles").isEmpty()) {
                JsonNode firstProfile = node.path("userProfiles").get(0);
                image = firstProfile.path("image").path("thumbnail").asText(
                        firstProfile.path("image").path("original").asText(""));
            }
            users.add(new CachedUser(address == null ? "" : address, nickname, image));
            if (users.size() >= cap) break;
        }
        return users;
    }

    private static String normalizeAddress(String address) {
        if (address == null) return null;
        String trimmed = address.trim().toLowerCase(Locale.ROOT);
        return trimmed.matches("0x[0-9a-f]{40}") ? trimmed : null;
    }

    private static String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
