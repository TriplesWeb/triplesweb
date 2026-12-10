package com.example.triplesweb.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.util.*;

/**
 * Resolves {@code (collectionSlug, serial) <-> tokenId} using local DB observations
 * ({@code objekt_observed_token} + {@code objekt_mint_event}) and {@link ObjektSerialEstimator}.
 */
@Service
public class ObjektSerialResolver {

    public record ResolvedToken(long tokenId, int serial, boolean estimated) {}

    private static final long CACHE_TTL_NANOS = Duration.ofSeconds(30).toNanos();
    private static final int MAX_CACHED_COLLECTIONS = 200;
    private static final int BATCH_SIZE = 500;

    private final JdbcTemplate jdbc;
    private final Map<String, CachedCollection> cache = Collections.synchronizedMap(
            new LinkedHashMap<>(16, 0.75f, true) {
                @Override
                protected boolean removeEldestEntry(Map.Entry<String, CachedCollection> eldest) {
                    return size() > MAX_CACHED_COLLECTIONS;
                }
            });

    private record CachedCollection(Map<Long, ObjektSerialEstimator.SerialEstimate> byToken, long expiresAtNanos) {}

    public ObjektSerialResolver(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<ResolvedToken> findBySlugAndSerial(String slug, int serial) {
        if (slug == null || slug.isBlank() || serial < 1) {
            return Optional.empty();
        }
        Map<Long, ObjektSerialEstimator.SerialEstimate> estimates = estimatesForSlug(slug.trim());
        ResolvedToken fallback = null;
        for (Map.Entry<Long, ObjektSerialEstimator.SerialEstimate> entry : estimates.entrySet()) {
            ObjektSerialEstimator.SerialEstimate est = entry.getValue();
            if (est.serial() != serial) continue;
            if (!est.estimated()) {
                return Optional.of(new ResolvedToken(entry.getKey(), serial, false));
            }
            if (fallback == null) {
                fallback = new ResolvedToken(entry.getKey(), serial, true);
            }
        }
        return Optional.ofNullable(fallback);
    }

    public Map<Long, Integer> resolveSerialsForTokens(Map<Long, String> tokenIdToSlug) {
        if (tokenIdToSlug == null || tokenIdToSlug.isEmpty()) {
            return Map.of();
        }
        Map<Long, Integer> resolved = new LinkedHashMap<>();
        List<Long> allIds = new ArrayList<>(tokenIdToSlug.keySet());
        for (int i = 0; i < allIds.size(); i += BATCH_SIZE) {
            List<Long> batch = allIds.subList(i, Math.min(allIds.size(), i + BATCH_SIZE));
            String placeholders = String.join(",", Collections.nCopies(batch.size(), "?"));
            Object[] params = batch.stream().map(String::valueOf).toArray();
            jdbc.query("""
                    SELECT token_id, confirmed_serial, reported_serial
                    FROM objekt_observed_token
                    WHERE token_id IN (%s)
                    """.formatted(placeholders), rs -> {
                Long tokenId = parseTokenId(rs.getString("token_id"));
                if (tokenId == null) return;
                Integer confirmed = rs.getObject("confirmed_serial", Integer.class);
                Integer reported = rs.getObject("reported_serial", Integer.class);
                int serial = confirmed != null && confirmed > 0 ? confirmed
                        : (reported != null && reported > 0 ? reported : 0);
                if (serial > 0) {
                    resolved.put(tokenId, serial);
                }
            }, params);
        }

        Set<String> slugsNeedingEstimate = new LinkedHashSet<>();
        for (Map.Entry<Long, String> entry : tokenIdToSlug.entrySet()) {
            if (!resolved.containsKey(entry.getKey()) && entry.getValue() != null && !entry.getValue().isBlank()) {
                slugsNeedingEstimate.add(entry.getValue().trim());
            }
        }

        for (String slug : slugsNeedingEstimate) {
            Map<Long, ObjektSerialEstimator.SerialEstimate> estimates = estimatesForSlug(slug);
            for (Map.Entry<Long, String> entry : tokenIdToSlug.entrySet()) {
                if (resolved.containsKey(entry.getKey())) continue;
                if (!slug.equals(entry.getValue() == null ? "" : entry.getValue().trim())) continue;
                ObjektSerialEstimator.SerialEstimate est = estimates.get(entry.getKey());
                if (est != null && est.serial() > 0) {
                    resolved.put(entry.getKey(), est.serial());
                }
            }
        }
        return resolved;
    }

    Map<Long, ObjektSerialEstimator.SerialEstimate> estimatesForSlug(String slug) {
        long now = System.nanoTime();
        CachedCollection cached = cache.get(slug);
        if (cached != null && now - cached.expiresAtNanos() < 0) {
            return cached.byToken();
        }

        Map<Long, ObjektSerialEstimator.TokenEntry> merged = new LinkedHashMap<>();
        jdbc.query("""
                SELECT token_id, reported_serial, confirmed_serial
                FROM objekt_observed_token
                WHERE collection_slug = ?
                """, rs -> {
            Long tokenId = parseTokenId(rs.getString("token_id"));
            if (tokenId == null) return;
            Integer reported = rs.getObject("reported_serial", Integer.class);
            Integer confirmed = rs.getObject("confirmed_serial", Integer.class);
            merged.put(tokenId, new ObjektSerialEstimator.TokenEntry(tokenId, reported, confirmed));
        }, slug);

        jdbc.query("""
                SELECT m.token_id, t.reported_serial, t.confirmed_serial
                FROM objekt_mint_event m
                LEFT JOIN objekt_observed_token t ON t.token_id = m.token_id
                WHERE m.slug = ? AND m.event_kind = 'mint'
                """, rs -> {
            Long tokenId = parseTokenId(rs.getString("token_id"));
            if (tokenId == null) return;
            Integer reported = rs.getObject("reported_serial", Integer.class);
            Integer confirmed = rs.getObject("confirmed_serial", Integer.class);
            merged.putIfAbsent(tokenId, new ObjektSerialEstimator.TokenEntry(tokenId, reported, confirmed));
        }, slug);

        if (merged.isEmpty()) {
            return Map.of();
        }

        String onOffline = jdbc.query("""
                SELECT on_offline FROM objekt_catalog WHERE slug = ? LIMIT 1
                """, rs -> rs.next() ? rs.getString("on_offline") : "", slug);

        ObjektSerialEstimator.CollectionKind kind = ObjektSerialEstimator.collectionKind(slug, onOffline);
        Map<Long, ObjektSerialEstimator.SerialEstimate> computed =
                ObjektSerialEstimator.estimateCollectionSerials(kind, new ArrayList<>(merged.values()));
        cache.put(slug, new CachedCollection(Collections.unmodifiableMap(computed), now + CACHE_TTL_NANOS));
        return computed;
    }

    public void evict(String slug) {
        if (slug != null) {
            cache.remove(slug.trim());
        }
    }

    private static Long parseTokenId(String raw) {
        if (raw == null || !raw.matches("[0-9]{1,18}")) return null;
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException ex) {
            return null;
        }
    }
}
