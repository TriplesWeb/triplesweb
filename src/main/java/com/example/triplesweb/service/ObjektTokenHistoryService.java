package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.math.BigInteger;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Resolves serial -> tokenId and token transfer history from local DB
 * ({@code objekt_observed_token}, {@code objekt_observed_transfer}, {@code base_objekt_transfer})
 * plus optional Base RPC gap fill, completely independent of {@code objekt.top}.
 */
@Service
public class ObjektTokenHistoryService {

    public record TransferEntry(String txHash, String toAddress, Instant timestamp, long orderKey, String nickname) {}

    private static final String TRANSFER_TOPIC = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";
    private static final String ZERO_ADDRESS = "0x" + "0".repeat(40);
    private static final long MAX_LOG_BLOCK_RANGE = 50_000L;
    private static final long GAP_CACHE_TTL_NANOS = Duration.ofMinutes(5).toNanos();
    private static final int MAX_GAP_CACHE = 256;

    private final JdbcTemplate jdbc;
    private final ObjektSerialResolver serialResolver;
    private final CosmoUserCacheService userCache;
    private final RestClient rpc;
    private final String contract;
    private final long baseCutoverBlock;
    private final long baseTransferStartBlock;
    private final ConcurrentHashMap<Long, CachedGapLogs> gapCache = new ConcurrentHashMap<>();

    private record CachedGapLogs(List<AbstractTransferLog> logs, long expiresAtNanos) {}

    @Autowired
    public ObjektTokenHistoryService(
            JdbcTemplate jdbc,
            ObjektSerialResolver serialResolver,
            CosmoUserCacheService userCache,
            @Value("${objekt.collection.base-rpc-url:https://base-rpc.publicnode.com}") String rpcUrl,
            @Value("${objekt.collection.base-contract:0xfff1b07ea8439d571c35dd36e942c66e3f63f56c}") String contract,
            @Value("${objekt.collection.base-gap-from-block:67121578}") long baseCutoverBlock,
            @Value("${objekt.transfers.base-start-block:67677476}") long baseTransferStartBlock) {
        this.jdbc = jdbc;
        this.serialResolver = serialResolver;
        this.userCache = userCache;
        this.contract = contract == null ? "" : contract.trim().toLowerCase(Locale.ROOT);
        this.baseCutoverBlock = Math.max(0L, baseCutoverBlock);
        this.baseTransferStartBlock = Math.max(0L, baseTransferStartBlock);
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        this.rpc = RestClient.builder().baseUrl(rpcUrl).requestFactory(factory).build();
    }

    public Optional<ObjektSerialResolver.ResolvedToken> resolveSerial(String slug, long serial) {
        if (serial < 1 || serial > Integer.MAX_VALUE) {
            return Optional.empty();
        }
        return serialResolver.findBySlugAndSerial(slug, (int) serial);
    }

    public Optional<String> findCachedNickname(String address) {
        return userCache.findNicknameByAddress(address);
    }

    public void rememberUser(String address, String nickname) {
        userCache.remember(address, nickname, "");
    }

    public Map<String, Object> lookupSerialHistory(String slug, long serial, int page, long ttlMs) {
        Optional<ObjektSerialResolver.ResolvedToken> resolved = resolveSerial(slug, serial);
        if (resolved.isEmpty()) {
            return Map.of("status", "not_found");
        }
        ObjektSerialResolver.ResolvedToken token = resolved.get();
        List<TransferEntry> entries = loadTransfers(token.tokenId());
        List<Map<String, Object>> history = new ArrayList<>(entries.size());
        for (TransferEntry entry : entries) {
            history.add(Map.of(
                    "timestamp", entry.timestamp().toString(),
                    "nickname", entry.nickname()));
        }

        Map<String, Object> latestOwner = new LinkedHashMap<>();
        latestOwner.put("status", "unknown");
        latestOwner.put("basis", "latest_transfer");
        if (!entries.isEmpty()) {
            TransferEntry latest = entries.get(0);
            String address = latest.toAddress();
            boolean burned = ZERO_ADDRESS.equalsIgnoreCase(address);
            latestOwner.put("status", burned ? "burned" : "indexed");
            latestOwner.put("nickname", latest.nickname());
            latestOwner.put("timestamp", latest.timestamp().toString());
            if (!burned && !latest.nickname().isBlank()) {
                latestOwner.put("profileUrl", "/cosmo/profiles/"
                        + URLEncoder.encode(latest.nickname(), StandardCharsets.UTF_8).replace("+", "%20"));
            }
        }

        int pages = Math.max(1, (history.size() + 19) / 20);
        int safePage = Math.min(page, pages - 1);
        int from = safePage * 20;
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("status", "available");
        response.put("serial", serial);
        response.put("serialEstimated", token.estimated());
        response.put("source", "base");
        response.put("page", safePage);
        response.put("total", history.size());
        response.put("hasNext", safePage + 1 < pages);
        response.put("owner", Map.copyOf(latestOwner));
        response.put("transfers", List.copyOf(history.subList(from, Math.min(from + 20, history.size()))));
        return Collections.unmodifiableMap(response);
    }

    List<TransferEntry> loadTransfers(long tokenId) {
        Map<String, TransferEntry> byTx = new LinkedHashMap<>();
        String tokenStr = Long.toString(tokenId);

        jdbc.query("""
                SELECT tx_hash, to_address, transferred_at_ms
                FROM objekt_observed_transfer
                WHERE token_id = ?
                ORDER BY transferred_at_ms DESC
                """, rs -> {
            String tx = safeTx(rs.getString("tx_hash"));
            String to = safeAddress(rs.getString("to_address"));
            long ms = rs.getLong("transferred_at_ms");
            Instant ts = Instant.ofEpochMilli(ms);
            String nickname = to.isBlank() ? "" : userCache.findNicknameByAddress(to).orElse("");
            byTx.putIfAbsent(dedupKey(tx, ms, to), new TransferEntry(tx, to, ts, ms, nickname));
        }, tokenStr);

        jdbc.query("""
                SELECT block_number, log_index, tx_hash, to_address, block_timestamp
                FROM base_objekt_transfer
                WHERE token_id = ?
                ORDER BY block_number DESC, log_index DESC
                """, rs -> {
            String tx = safeTx(rs.getString("tx_hash"));
            String to = safeAddress(rs.getString("to_address"));
            long sec = rs.getLong("block_timestamp");
            long block = rs.getLong("block_number");
            int logIdx = rs.getInt("log_index");
            Instant ts = Instant.ofEpochSecond(sec);
            String nickname = to.isBlank() ? "" : userCache.findNicknameByAddress(to).orElse("");
            byTx.put(dedupKey(tx, sec * 1000L, to),
                    new TransferEntry(tx, to, ts, sec * 1000L + (block % 1000L) + logIdx, nickname));
        }, tokenId);

        if (baseTransferStartBlock > baseCutoverBlock && byTx.isEmpty()) {
            for (AbstractTransferLog log : fetchGapLogsSafely(tokenId)) {
                String tx = safeTx(log.txHash());
                String to = safeAddress(log.toAddress());
                long sec = log.blockTimestamp() != null ? log.blockTimestamp() : 0L;
                if (sec <= 0) continue;
                Instant ts = Instant.ofEpochSecond(sec);
                String nickname = to.isBlank() ? "" : userCache.findNicknameByAddress(to).orElse("");
                byTx.putIfAbsent(dedupKey(tx, sec * 1000L, to),
                        new TransferEntry(tx, to, ts, sec * 1000L + log.logIndex(), nickname));
            }
        }

        List<TransferEntry> sorted = new ArrayList<>(byTx.values());
        sorted.sort(Comparator.comparing(TransferEntry::timestamp).reversed()
                .thenComparing(Comparator.comparingLong(TransferEntry::orderKey).reversed()));
        return sorted;
    }

    private List<AbstractTransferLog> fetchGapLogsSafely(long tokenId) {
        if (contract.isBlank()) return List.of();
        long now = System.nanoTime();
        gapCache.entrySet().removeIf(e -> now - e.getValue().expiresAtNanos() >= 0);
        CachedGapLogs cached = gapCache.get(tokenId);
        if (cached != null) return cached.logs();
        try {
            String hexId = BigInteger.valueOf(tokenId).toString(16);
            if (hexId.length() > 64) return List.of();
            String paddedToken = "0x" + "0".repeat(64 - hexId.length()) + hexId;
            long gapEnd = baseTransferStartBlock - 1;
            List<AbstractTransferLog> found = new ArrayList<>();
            for (long start = baseCutoverBlock; start <= gapEnd; start += MAX_LOG_BLOCK_RANGE) {
                long end = Math.min(gapEnd, start + MAX_LOG_BLOCK_RANGE - 1);
                Map<String, Object> filter = Map.of(
                        "address", contract,
                        "topics", Arrays.asList(TRANSFER_TOPIC, null, null, paddedToken),
                        "fromBlock", "0x" + Long.toHexString(start),
                        "toBlock", "0x" + Long.toHexString(end));
                JsonNode response = rpc.post().body(Map.of("jsonrpc", "2.0", "id", 1, "method", "eth_getLogs", "params", List.of(filter)))
                        .retrieve().body(JsonNode.class);
                if (response != null && response.hasNonNull("result")) {
                    found.addAll(AbstractTransferLog.parse(response.get("result")));
                }
            }
            if (gapCache.size() >= MAX_GAP_CACHE) {
                gapCache.keySet().stream().findFirst().ifPresent(gapCache::remove);
            }
            gapCache.put(tokenId, new CachedGapLogs(List.copyOf(found), now + GAP_CACHE_TTL_NANOS));
            return found;
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private static String dedupKey(String txHash, long ms, String to) {
        return !txHash.isBlank() ? txHash : (ms + ":" + to);
    }

    private static String safeTx(String tx) {
        return tx == null ? "" : tx.trim().toLowerCase(Locale.ROOT);
    }

    private static String safeAddress(String address) {
        if (address == null) return "";
        String lower = address.trim().toLowerCase(Locale.ROOT);
        return lower.matches("0x[0-9a-f]{40}") ? lower : "";
    }
}
