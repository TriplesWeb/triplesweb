package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;

@Service
public class CosmoUserCacheService {

    public record CachedUser(String address, String nickname, String profileImageUrl) {}

    private static final String ZERO_ADDRESS = "0x" + "0".repeat(40);
    private static final int MAX_PROFILE_LOOKUPS_PER_CALL = 10;
    private static final Duration PROFILE_LOOKUP_BUDGET = Duration.ofSeconds(5);
    private static final long FRESH_MS = Duration.ofHours(24).toMillis();
    private static final long UNNAMED_ADDRESS_MS = Duration.ofHours(1).toMillis();
    private static final long FAILED_ADDRESS_MS = Duration.ofMinutes(1).toMillis();
    private static final long MISSING_NICKNAME_MS = Duration.ofMinutes(5).toMillis();
    private static final int MAX_COOLDOWN_ENTRIES = 2_000;

    private final JdbcTemplate jdbc;
    private final CosmoPublicApi cosmo;
    private final ObjektNicknameClient objekt;
    private final Map<String, Long> skippedAddresses = cooldowns();
    private final Map<String, Long> missingNicknames = cooldowns();
    private volatile Boolean h2;

    public CosmoUserCacheService(JdbcTemplate jdbc, CosmoPublicApi cosmo, ObjektNicknameClient objekt) {
        this.jdbc = jdbc;
        this.cosmo = cosmo;
        this.objekt = objekt;
    }

    private static Map<String, Long> cooldowns() {
        return Collections.synchronizedMap(new LinkedHashMap<>(16, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, Long> eldest) {
                return size() > MAX_COOLDOWN_ENTRIES;
            }
        });
    }

    public void remember(String address, String nickname, String profileImageUrl) {
        if (jdbc == null) return;
        String addr = normalizeAddress(address);
        String name = nickname == null ? "" : nickname.trim();
        if (addr == null || !storableNickname(name)) return;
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
        skippedAddresses.remove(addr);
        missingNicknames.remove(name.toLowerCase(Locale.ROOT));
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
        Map<String, String> found = new LinkedHashMap<>();
        storedUsers(normalizedAddresses(addresses)).forEach((addr, user) -> found.put(addr, user.user().nickname()));
        return Collections.unmodifiableMap(found);
    }

    private Map<String, TimedUser> storedUsers(List<String> addresses) {
        if (jdbc == null || addresses.isEmpty()) return Map.of();
        String placeholders = String.join(",", Collections.nCopies(addresses.size(), "?"));
        Map<String, TimedUser> found = new LinkedHashMap<>();
        for (TimedUser row : jdbc.query("SELECT address, nickname, profile_image_url, updated_at_ms"
                + " FROM cosmo_user_cache WHERE address IN (" + placeholders + ")",
                CosmoUserCacheService::timedUser, addresses.toArray())) {
            String addr = normalizeAddress(row.user().address());
            String nickname = row.user().nickname();
            if (addr != null && nickname != null && !nickname.isBlank()) found.put(addr, row);
        }
        return found;
    }

    private static List<String> normalizedAddresses(Collection<String> addresses) {
        if (addresses == null) return List.of();
        return addresses.stream().map(CosmoUserCacheService::normalizeAddress)
                .filter(Objects::nonNull).distinct().toList();
    }

    public Optional<String> resolveNicknameByAddress(String address) {
        String addr = normalizeAddress(address);
        if (addr == null) return Optional.empty();
        String resolved = resolveNicknamesByAddresses(List.of(addr)).get(addr);
        return resolved == null || resolved.isBlank() ? Optional.empty() : Optional.of(resolved);
    }

    /** 저장된 이름이 24시간을 넘겼거나 없는 주소만 다시 확인하고, 확인하지 못하면 저장된 이름을 쓴다. */
    public Map<String, String> resolveNicknamesByAddresses(Collection<String> addresses) {
        List<String> normalized = normalizedAddresses(addresses);
        Map<String, TimedUser> stored = storedUsers(normalized);
        Map<String, String> result = new LinkedHashMap<>();
        stored.forEach((addr, user) -> result.put(addr, user.user().nickname()));
        if (!objekt.enabled()) return Collections.unmodifiableMap(result);

        long now = System.currentTimeMillis();
        long deadline = MetadataHttpGate.deadline(PROFILE_LOOKUP_BUDGET);
        int attempted = 0;
        for (String addr : normalized) {
            if (attempted >= MAX_PROFILE_LOOKUPS_PER_CALL) break;
            if (ZERO_ADDRESS.equals(addr) || fresh(stored.get(addr)) || isCooldownActive(skippedAddresses, addr, now)) {
                continue;
            }
            if (objekt.paused() || !ObjektNicknameClient.hasProfileBudget(deadline)) break;
            attempted++;
            try {
                Optional<String> nickname = objekt.findByAddress(addr, deadline);
                if (nickname.isPresent()) {
                    remember(addr, nickname.get(), "");
                    result.put(addr, nickname.get());
                } else {
                    skippedAddresses.put(addr, now + UNNAMED_ADDRESS_MS);
                }
            } catch (CosmoPublicApi.Unavailable ex) {
                // 응답이 막힌 동안 화면이 주소 수만큼 기다리지 않게 하고, 이 주소가 다음 조회까지 막지 않게 한다.
                if (!objekt.paused() && ObjektNicknameClient.hasProfileBudget(deadline)) {
                    skippedAddresses.put(addr, now + FAILED_ADDRESS_MS);
                }
                break;
            }
        }
        return Collections.unmodifiableMap(result);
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
        List<TimedUser> stored = jdbc == null ? List.of() : lookupNickname(nickname);
        List<TimedUser> fresh = stored.stream().filter(CosmoUserCacheService::fresh).toList();
        List<TimedUser> exactFresh = fresh.stream().filter(row -> nickname.equals(row.user().nickname())).toList();
        if (exactFresh.size() == 1) return Optional.of(exactFresh.get(0).user());
        if (fresh.size() == 1 && stored.stream().allMatch(row -> row.user().nickname().equals(fresh.get(0).user().nickname()))) {
            return Optional.of(fresh.get(0).user());
        }
        String key = nickname.toLowerCase(Locale.ROOT);
        long now = System.currentTimeMillis();
        if (isCooldownActive(missingNicknames, key, now)) return Optional.empty();
        Optional<CachedUser> found;
        try {
            found = objekt.enabled() ? findInObjekt(nickname, stored) : findInCosmo(nickname);
        } catch (CosmoPublicApi.Unavailable ex) {
            if (stored.size() == 1) return Optional.of(stored.get(0).user());
            throw CosmoPublicApi.Unavailable.nickname();
        }
        found.ifPresentOrElse(user -> remember(user.address(), user.nickname(), user.profileImageUrl()),
                () -> missingNicknames.put(key, now + MISSING_NICKNAME_MS));
        return found;
    }

    private Optional<CachedUser> findInObjekt(String nickname, List<TimedUser> stored) {
        return objekt.findByNickname(nickname).map(account -> new CachedUser(account.address(), account.nickname(),
                stored.stream().map(TimedUser::user).filter(user -> account.address().equals(user.address()))
                        .map(CachedUser::profileImageUrl).findFirst().orElse("")));
    }

    private Optional<CachedUser> findInCosmo(String nickname) {
        JsonNode profile = cosmo.userByNickname(nickname);
        if (profile == null) return Optional.empty();
        String address = normalizeAddress(profile.path("address").asText());
        if (address == null) throw new CosmoPublicApi.Unavailable();
        return Optional.of(new CachedUser(address, profile.path("nickname").asText(nickname),
                profile.path("profileImageUrl").asText("")));
    }

    public Optional<String> findFreshNicknameByAddress(String address) {
        String addr = normalizeAddress(address);
        if (addr == null) return Optional.empty();
        return Optional.ofNullable(storedUsers(List.of(addr)).get(addr))
                .filter(CosmoUserCacheService::fresh).map(user -> user.user().nickname());
    }

    private List<TimedUser> lookupNickname(String nickname) {
        String sql = h2Database()
                ? """
                SELECT address, nickname, profile_image_url, updated_at_ms FROM cosmo_user_cache
                WHERE LOWER(nickname) = LOWER(?) ORDER BY updated_at_ms DESC LIMIT 20
                """
                : """
                SELECT address, nickname, profile_image_url, updated_at_ms FROM cosmo_user_cache
                WHERE nickname = ? ORDER BY updated_at_ms DESC LIMIT 20
                """;
        // MariaDB 정렬 규칙은 é와 e처럼 다른 글자도 같게 볼 수 있다.
        return jdbc.query(sql, CosmoUserCacheService::timedUser, nickname).stream()
                .filter(row -> nickname.equalsIgnoreCase(row.user().nickname())).toList();
    }

    private boolean h2Database() {
        Boolean cached = h2;
        if (cached != null) return cached;
        var dataSource = jdbc.getDataSource();
        if (dataSource == null) return false;
        try (var connection = dataSource.getConnection()) {
            boolean result = connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("h2");
            h2 = result;
            return result;
        } catch (java.sql.SQLException ex) {
            throw new IllegalStateException("DB 종류를 확인하지 못했습니다.", ex);
        }
    }

    private static boolean fresh(TimedUser user) {
        return user != null && user.updatedAt() >= System.currentTimeMillis() - FRESH_MS;
    }

    private record TimedUser(CachedUser user, long updatedAt) {}

    private static TimedUser timedUser(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new TimedUser(new CachedUser(rs.getString("address"), rs.getString("nickname"),
                rs.getString("profile_image_url")), rs.getLong("updated_at_ms"));
    }

    static boolean storableNickname(String nickname) {
        return !nickname.isBlank() && nickname.length() <= 120;
    }

    static String normalizeAddress(String address) {
        if (address == null) return null;
        String trimmed = address.trim().toLowerCase(Locale.ROOT);
        return trimmed.matches("0x[0-9a-f]{40}") ? trimmed : null;
    }

    private static String escapeLike(String value) {
        return value.replace("!", "!!").replace("%", "!%").replace("_", "!_");
    }
}
