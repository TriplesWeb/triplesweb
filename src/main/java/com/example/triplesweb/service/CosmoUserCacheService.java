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

    private static final String ZERO_ADDRESS = "0x" + "0".repeat(40);
    private static final int MAX_FALLBACK_LOOKUPS_PER_CALL = 10;
    private static final long FRESH_CACHE_TTL_MS = Duration.ofMinutes(5).toMillis();
    private static final long NEGATIVE_CACHE_TTL_MS = Duration.ofMinutes(5).toMillis();
    private static final int MAX_COOLDOWN_CACHE_SIZE = 2_000;

    private final JdbcTemplate jdbc;
    private final CosmoTokenProvider tokens;
    private final RestClient cosmo;
    private final RestClient objekt;
    private final boolean nicknameFallbackEnabled;
    private final Map<String, Long> freshCache = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
                    return size() > MAX_COOLDOWN_CACHE_SIZE;
                }
            });
    private final Map<String, Long> negativeCache = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
                    return size() > MAX_COOLDOWN_CACHE_SIZE;
                }
            });

    @Autowired
    public CosmoUserCacheService(
            JdbcTemplate jdbc,
            CosmoTokenProvider tokens,
            @Value("${gravity.cosmo-api-base-url:https://api.cosmo.fans}") String cosmoUrl,
            @Value("${objekt.api.base-url:https://objekt.top/api/v1}") String objektUrl,
            @Value("${objekt.nickname-fallback.enabled:true}") boolean nicknameFallbackEnabled) {
        this.jdbc = jdbc;
        this.tokens = tokens;
        var cosmoFactory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        cosmoFactory.setReadTimeout(Duration.ofSeconds(3));
        this.cosmo = RestClient.builder().baseUrl(cosmoUrl).requestFactory(cosmoFactory).build();
        this.objekt = buildObjektClient(objektUrl);
        this.nicknameFallbackEnabled = nicknameFallbackEnabled;
    }

    CosmoUserCacheService(JdbcTemplate jdbc, CosmoTokenProvider tokens, String cosmoUrl) {
        this(jdbc, tokens, cosmoUrl, "", false);
    }

    CosmoUserCacheService(JdbcTemplate jdbc, CosmoTokenProvider tokens, RestClient cosmo) {
        this.jdbc = jdbc;
        this.tokens = tokens;
        this.cosmo = cosmo;
        this.objekt = null;
        this.nicknameFallbackEnabled = false;
    }

    private static RestClient buildObjektClient(String objektUrl) {
        if (objektUrl == null || objektUrl.isBlank()) {
            return null;
        }
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(2));
        return RestClient.builder().baseUrl(objektUrl).requestFactory(factory).build();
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

    public Map<String, String> findNicknamesByAddresses(Collection<String> addresses) {
        if (jdbc == null || addresses == null || addresses.isEmpty()) return Map.of();
        List<String> normalized = addresses.stream()
                .map(CosmoUserCacheService::normalizeAddress)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (normalized.isEmpty()) return Map.of();
        String placeholders = String.join(",", Collections.nCopies(normalized.size(), "?"));
        Map<String, String> found = new LinkedHashMap<>();
        jdbc.query("SELECT address, nickname FROM cosmo_user_cache WHERE address IN (" + placeholders + ")",
                rs -> {
                    String addr = normalizeAddress(rs.getString("address"));
                    String nickname = rs.getString("nickname");
                    if (addr != null && nickname != null && !nickname.isBlank()) {
                        found.put(addr, nickname);
                    }
                }, normalized.toArray());
        return Collections.unmodifiableMap(found);
    }

    public Optional<String> resolveNicknameByAddress(String address) {
        String addr = normalizeAddress(address);
        if (addr == null) return Optional.empty();
        String resolved = resolveNicknamesByAddresses(List.of(addr)).get(addr);
        return resolved == null || resolved.isBlank() ? Optional.empty() : Optional.of(resolved);
    }

    public Map<String, String> resolveNicknamesByAddresses(Collection<String> addresses) {
        if (addresses == null || addresses.isEmpty()) return Map.of();
        List<String> normalized = addresses.stream()
                .map(CosmoUserCacheService::normalizeAddress)
                .filter(Objects::nonNull)
                .distinct()
                .toList();
        if (normalized.isEmpty()) return Map.of();

        Map<String, String> result = new LinkedHashMap<>(findNicknamesByAddresses(normalized));
        if (!nicknameFallbackEnabled || objekt == null) {
            return Collections.unmodifiableMap(result);
        }

        long now = System.currentTimeMillis();
        int attempted = 0;
        for (String addr : normalized) {
            if (attempted >= MAX_FALLBACK_LOOKUPS_PER_CALL) break;
            if (ZERO_ADDRESS.equals(addr)) continue;
            if (isCooldownActive(freshCache, addr, now) || isCooldownActive(negativeCache, addr, now)) continue;
            attempted++;
            Optional<String> fetched = fetchObjektProfileNickname(addr);
            if (fetched.isPresent()) {
                String nickname = fetched.get();
                remember(addr, nickname, "");
                freshCache.put(addr, now + FRESH_CACHE_TTL_MS);
                result.put(addr, nickname);
            } else {
                negativeCache.put(addr, now + NEGATIVE_CACHE_TTL_MS);
            }
        }
        return Collections.unmodifiableMap(result);
    }

    private Optional<String> fetchObjektProfileNickname(String addr) {
        try {
            JsonNode profile = objekt.get()
                    .uri("/profiles/{address}", addr)
                    .header("User-Agent", "triplesweb/1.0")
                    .retrieve()
                    .body(JsonNode.class);
            if (profile == null) return Optional.empty();
            String respAddr = normalizeAddress(profile.path("address").asText(""));
            String nickname = profile.path("nickname").asText("").trim();
            if (!addr.equals(respAddr) || nickname.isBlank() || nickname.length() > 120) {
                return Optional.empty();
            }
            return Optional.of(nickname);
        } catch (RuntimeException ignored) {
            return Optional.empty();
        }
    }

    private static boolean isCooldownActive(Map<String, Long> cache, String addr, long now) {
        Long expiresAt = cache.get(addr);
        if (expiresAt == null) return false;
        if (expiresAt > now) return true;
        cache.remove(addr, expiresAt);
        return false;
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
                WHERE LOWER(nickname) LIKE ? ESCAPE '!'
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
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
