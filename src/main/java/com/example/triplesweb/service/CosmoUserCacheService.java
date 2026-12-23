package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.*;

@Service
public class CosmoUserCacheService {

    public record CachedUser(String address, String nickname, String profileImageUrl) {}

    private static final String ZERO_ADDRESS = "0x" + "0".repeat(40);
    private static final int MAX_FALLBACK_LOOKUPS_PER_CALL = 10;
    private static final long FRESH_CACHE_TTL_MS = Duration.ofMinutes(5).toMillis();
    private static final long NEGATIVE_CACHE_TTL_MS = Duration.ofMinutes(5).toMillis();
    private static final int MAX_COOLDOWN_CACHE_SIZE = 2_000;

    private final JdbcTemplate jdbc;
    private final CosmoPublicApi cosmo;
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
            CosmoPublicApi cosmo,
            @Value("${objekt.api.base-url:https://objekt.top/api/v1}") String objektUrl,
            @Value("${objekt.nickname-fallback.enabled:true}") boolean nicknameFallbackEnabled) {
        this.jdbc = jdbc;
        this.cosmo = cosmo;
        this.objekt = buildObjektClient(objektUrl);
        this.nicknameFallbackEnabled = nicknameFallbackEnabled;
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

    static boolean walletQuery(String query) {
        return query != null && query.regionMatches(true, 0, "0x", 0, 2);
    }

    static boolean walletAddress(String query) {
        return query != null && query.matches("(?i)0x[0-9a-f]{40}");
    }

    static boolean validAccountQuery(String query) {
        if (walletQuery(query)) return walletAddress(query);
        return query != null && !query.isBlank() && query.length() <= 40
                && !query.contains("/") && query.chars().noneMatch(Character::isWhitespace);
    }

    Optional<CachedUser> resolveAccount(String query) {
        if (!walletAddress(query)) return resolveExactNickname(query);
        String address = query.toLowerCase(Locale.ROOT);
        return Optional.of(new CachedUser(address, walletDisplayName(address), ""));
    }

    String walletDisplayName(String address) {
        String normalized = address.toLowerCase(Locale.ROOT);
        return findNicknameByAddress(normalized).orElseGet(
                () -> normalized.substring(0, 6) + "…" + normalized.substring(normalized.length() - 4));
    }

    public Optional<CachedUser> resolveExactNickname(String nickname) {
        var cached = jdbc == null ? List.<TimedUser>of() : lookupNickname(nickname);
        TimedUser unique = cached.size() == 1 ? cached.get(0) : null;
        if (unique != null && unique.updatedAt() >= freshSince()) return Optional.of(unique.user());
        JsonNode profile;
        try {
            profile = cosmo.userByNickname(nickname);
        } catch (CosmoPublicApi.Unavailable ex) {
            if (unique != null) return Optional.of(unique.user());
            throw ex;
        }
        if (profile == null) return Optional.empty();
        String address = normalizeAddress(profile.path("address").asText());
        if (address == null) throw new CosmoPublicApi.Unavailable();
        String name = profile.path("nickname").asText(nickname);
        String image = profile.path("profileImageUrl").asText("");
        remember(address, name, image);
        return Optional.of(new CachedUser(address, name, image));
    }

    public Optional<String> findFreshNicknameByAddress(String address) {
        if (jdbc == null) return Optional.empty();
        String found = jdbc.query("""
                SELECT nickname FROM cosmo_user_cache WHERE address = ? AND updated_at_ms >= ?
                """, rs -> rs.next() ? rs.getString(1) : null, normalizeAddress(address), freshSince());
        return Optional.ofNullable(found).filter(name -> !name.isBlank());
    }

    private List<TimedUser> lookupNickname(String nickname) {
        var exact = jdbc.query("""
                SELECT address, nickname, profile_image_url, updated_at_ms FROM cosmo_user_cache
                WHERE nickname = ? ORDER BY updated_at_ms DESC LIMIT 2
                """, (rs, row) -> new TimedUser(
                new CachedUser(rs.getString(1), rs.getString(2), rs.getString(3)), rs.getLong(4)), nickname);
        if (!exact.isEmpty() || !h2Database()) return exact;
        return jdbc.query("""
                SELECT address, nickname, profile_image_url, updated_at_ms FROM cosmo_user_cache
                WHERE LOWER(nickname) = LOWER(?) ORDER BY updated_at_ms DESC LIMIT 2
                """, (rs, row) -> new TimedUser(
                new CachedUser(rs.getString(1), rs.getString(2), rs.getString(3)), rs.getLong(4)), nickname);
    }

    private boolean h2Database() {
        var dataSource = jdbc.getDataSource();
        if (dataSource == null) return false;
        try (var connection = dataSource.getConnection()) {
            return connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("h2");
        } catch (java.sql.SQLException ex) {
            throw new IllegalStateException("DB 종류를 확인하지 못했습니다.", ex);
        }
    }

    private static long freshSince() {
        return System.currentTimeMillis() - Duration.ofHours(24).toMillis();
    }

    private record TimedUser(CachedUser user, long updatedAt) {}

    private static String normalizeAddress(String address) {
        if (address == null) return null;
        String trimmed = address.trim().toLowerCase(Locale.ROOT);
        return trimmed.matches("0x[0-9a-f]{40}") ? trimmed : null;
    }

    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
