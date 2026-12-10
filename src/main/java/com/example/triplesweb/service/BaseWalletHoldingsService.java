package com.example.triplesweb.service;

import com.example.triplesweb.util.ObjektSeasonCodes;
import com.example.triplesweb.util.ObjektSeasonColors;
import com.fasterxml.jackson.databind.JsonNode;
import jakarta.annotation.PreDestroy;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.*;
import java.util.concurrent.*;

/**
 * Reconstructs a wallet's current Base Objekt holdings without {@code objekt.top}:
 * 1) One-time parallel RPC scan of the immutable cutover window ({@code snapshotFromBlock..snapshotThroughBlock}),
 *    persisted in {@code base_wallet_snapshot} / {@code base_wallet_snapshot_token}.
 * 2) Incremental delta from {@code base_objekt_transfer} ({@code block_number > snapshotThroughBlock}).
 * 3) Optional tail RPC catch-up beyond {@code base_objekt_transfer_cursor}.
 */
@Service
public class BaseWalletHoldingsService {

    private static final String TRANSFER_TOPIC = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";
    private static final String BASE_CHAIN_ID = "8453";
    private static final String ABSTRACT_CHAIN_ID = "2741";
    private static final String ABSTRACT_CONTRACT = "0x99bb83ae9bb0c0a6be865cacf67760947f91cb70";
    private static final long MAX_LOG_BLOCK_RANGE = 50_000L;
    private static final int BATCH_SIZE = 500;
    private static final int RPC_ATTEMPTS = 3;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final ObjektSerialResolver serialResolver;
    private final RestClient rpc;
    private final RestClient cosmo;
    private final boolean enabled;
    private final String contract;
    private final long snapshotFromBlock;
    private final long snapshotThroughBlock;
    private final long tailMaxBlocks;
    private final ExecutorService rpcPool = Executors.newFixedThreadPool(6, r -> {
        Thread t = new Thread(r, "base-wallet-rpc");
        t.setDaemon(true);
        return t;
    });
    private final Object[] walletLocks = java.util.stream.IntStream.range(0, 64)
            .mapToObj(i -> new Object()).toArray();

    private record HeldToken(long tokenId, long blockNumber, int logIndex, long receivedAtMs) {}

    private record ObservedMeta(String slug, String collectionId, String artist, int serial) {}

    private record CatalogMeta(String slug, String collectionId, String member, String season,
                               String objektClass, String collectionNo, String artist, String image) {}

    @Autowired
    public BaseWalletHoldingsService(
            JdbcTemplate jdbc,
            TransactionTemplate transactions,
            ObjektSerialResolver serialResolver,
            @Value("${objekt.collection.base-enabled:true}") boolean enabled,
            @Value("${objekt.collection.base-rpc-url:https://base-rpc.publicnode.com}") String rpcUrl,
            @Value("${objekt.collection.base-contract:0xfff1b07ea8439d571c35dd36e942c66e3f63f56c}") String contract,
            @Value("${objekt.collection.base-snapshot-from-block:67100000}") long snapshotFromBlock,
            @Value("${objekt.collection.base-snapshot-through-block:67677475}") long snapshotThroughBlock,
            @Value("${objekt.collection.base-tail-max-blocks:100000}") long tailMaxBlocks,
            @Value("${gravity.cosmo-api-base-url:https://api.cosmo.fans}") String cosmoUrl) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.serialResolver = serialResolver;
        this.enabled = enabled;
        this.contract = contract == null ? "" : contract.trim().toLowerCase(Locale.ROOT);
        this.snapshotFromBlock = Math.max(0L, snapshotFromBlock);
        this.snapshotThroughBlock = Math.max(this.snapshotFromBlock, snapshotThroughBlock);
        this.tailMaxBlocks = Math.max(0L, tailMaxBlocks);
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(8));
        this.rpc = RestClient.builder().baseUrl(rpcUrl).requestFactory(factory).build();
        this.cosmo = RestClient.builder().baseUrl(cosmoUrl).requestFactory(factory).build();
    }

    public boolean enabled() {
        return enabled;
    }

    public List<Map<String, Object>> loadHoldings(String rawAddress) {
        if (rawAddress == null || !rawAddress.matches("0x[0-9a-fA-F]{40}")) {
            throw new IllegalArgumentException("잘못된 지갑 주소입니다.");
        }
        String address = rawAddress.toLowerCase(Locale.ROOT);
        Map<Long, HeldToken> held = loadOrBuildSnapshot(address);
        Long capturedNextBlock = readTransferCursor();
        applyDbDelta(address, held, capturedNextBlock);
        applyTailRpcDelta(address, held, capturedNextBlock);
        if (held.isEmpty()) {
            return List.of();
        }
        List<HeldToken> ordered = new ArrayList<>(held.values());
        ordered.sort((a, b) -> {
            int blockCmp = Long.compare(b.blockNumber(), a.blockNumber());
            return blockCmp != 0 ? blockCmp : Integer.compare(b.logIndex(), a.logIndex());
        });
        return enrichCards(ordered);
    }

    private Map<Long, HeldToken> loadOrBuildSnapshot(String address) {
        Object lock = walletLocks[Math.floorMod(address.hashCode(), walletLocks.length)];
        synchronized (lock) {
            boolean exists = !jdbc.queryForList("""
                    SELECT 1 FROM base_wallet_snapshot
                    WHERE address = ? AND from_block = ? AND through_block = ?
                    LIMIT 1
                    """, Integer.class, address, snapshotFromBlock, snapshotThroughBlock).isEmpty();
            if (!exists) {
                Map<Long, HeldToken> scanned = scanWindow(address, snapshotFromBlock, snapshotThroughBlock);
                saveSnapshot(address, scanned);
                return scanned;
            }
        }
        Map<Long, HeldToken> loaded = new LinkedHashMap<>();
        jdbc.query("""
                SELECT token_id, block_number, log_index, received_at_ms
                FROM base_wallet_snapshot_token
                WHERE address = ?
                """, rs -> {
            long tokenId = rs.getLong("token_id");
            loaded.put(tokenId, new HeldToken(
                    tokenId,
                    rs.getLong("block_number"),
                    rs.getInt("log_index"),
                    rs.getLong("received_at_ms")));
        }, address);
        return loaded;
    }

    private void saveSnapshot(String address, Map<Long, HeldToken> scanned) {
        long now = System.currentTimeMillis();
        transactions.executeWithoutResult(status -> {
            jdbc.update("DELETE FROM base_wallet_snapshot_token WHERE address = ?", address);
            if (!scanned.isEmpty()) {
                List<HeldToken> rows = new ArrayList<>(scanned.values());
                jdbc.batchUpdate("""
                        INSERT INTO base_wallet_snapshot_token
                            (address, token_id, block_number, log_index, received_at_ms)
                        VALUES (?, ?, ?, ?, ?)
                        """, rows, BATCH_SIZE, (ps, row) -> {
                    ps.setString(1, address);
                    ps.setLong(2, row.tokenId());
                    ps.setLong(3, row.blockNumber());
                    ps.setInt(4, row.logIndex());
                    ps.setLong(5, row.receivedAtMs());
                });
            }
            jdbc.update("""
                    INSERT INTO base_wallet_snapshot (address, from_block, through_block, synced_at_ms)
                    VALUES (?, ?, ?, ?)
                    ON DUPLICATE KEY UPDATE
                        from_block = VALUES(from_block),
                        through_block = VALUES(through_block),
                        synced_at_ms = VALUES(synced_at_ms)
                    """, address, snapshotFromBlock, snapshotThroughBlock, now);
        });
    }

    private Map<Long, HeldToken> scanWindow(String address, long fromBlock, long throughBlock) {
        List<AbstractTransferLog> logs = fetchWalletLogsParallel(address, fromBlock, throughBlock);
        Map<Long, HeldToken> held = new LinkedHashMap<>();
        applyLogs(address, logs, held);
        return held;
    }

    private Long readTransferCursor() {
        try {
            return jdbc.query("""
                    SELECT next_block FROM base_objekt_transfer_cursor WHERE id = 1
                    """, rs -> rs.next() ? rs.getLong("next_block") : null);
        } catch (RuntimeException ignored) {
            return null;
        }
    }

    private void applyDbDelta(String address, Map<Long, HeldToken> held, Long capturedNextBlock) {
        if (capturedNextBlock != null && capturedNextBlock <= snapshotThroughBlock) {
            return;
        }
        List<AbstractTransferLog> delta;
        if (capturedNextBlock != null) {
            delta = jdbc.query("""
                    SELECT block_number, log_index, tx_hash, token_id, from_address, to_address, block_timestamp
                    FROM base_objekt_transfer
                    WHERE block_number > ? AND block_number < ? AND (from_address = ? OR to_address = ?)
                    ORDER BY block_number ASC, log_index ASC
                    """, (rs, rowNum) -> new AbstractTransferLog(
                    rs.getLong("block_number"),
                    rs.getInt("log_index"),
                    rs.getString("tx_hash"),
                    rs.getLong("token_id"),
                    rs.getString("from_address").toLowerCase(Locale.ROOT),
                    rs.getString("to_address").toLowerCase(Locale.ROOT),
                    rs.getLong("block_timestamp")), snapshotThroughBlock, capturedNextBlock, address, address);
        } else {
            delta = jdbc.query("""
                    SELECT block_number, log_index, tx_hash, token_id, from_address, to_address, block_timestamp
                    FROM base_objekt_transfer
                    WHERE block_number > ? AND (from_address = ? OR to_address = ?)
                    ORDER BY block_number ASC, log_index ASC
                    """, (rs, rowNum) -> new AbstractTransferLog(
                    rs.getLong("block_number"),
                    rs.getInt("log_index"),
                    rs.getString("tx_hash"),
                    rs.getLong("token_id"),
                    rs.getString("from_address").toLowerCase(Locale.ROOT),
                    rs.getString("to_address").toLowerCase(Locale.ROOT),
                    rs.getLong("block_timestamp")), snapshotThroughBlock, address, address);
        }
        applyLogs(address, delta, held);
    }

    private void applyTailRpcDelta(String address, Map<Long, HeldToken> held, Long capturedNextBlock) {
        if (tailMaxBlocks <= 0) return;
        try {
            long start = capturedNextBlock != null && capturedNextBlock > snapshotThroughBlock
                    ? capturedNextBlock
                    : snapshotThroughBlock + 1;
            long head = hexQuantity(rpcCall("eth_blockNumber", List.of()));
            if (head < start || (head - start) > tailMaxBlocks) return;
            List<AbstractTransferLog> tail = fetchWalletLogsParallel(address, start, head);
            applyLogs(address, tail, held);
        } catch (RuntimeException ignored) {
            // Keep DB-backed holdings available even if live tail RPC is temporarily unavailable.
        }
    }

    private static void applyLogs(String address, List<AbstractTransferLog> logs, Map<Long, HeldToken> held) {
        for (AbstractTransferLog log : logs) {
            boolean toSelf = address.equalsIgnoreCase(log.toAddress());
            boolean fromSelf = address.equalsIgnoreCase(log.fromAddress());
            if (toSelf) {
                long tsMs = log.blockTimestamp() != null ? log.blockTimestamp() * 1000L : 0L;
                held.put(log.tokenId(), new HeldToken(log.tokenId(), log.blockNumber(), log.logIndex(), tsMs));
            } else if (fromSelf) {
                held.remove(log.tokenId());
            }
        }
    }

    private List<AbstractTransferLog> fetchWalletLogsParallel(String address, long fromBlock, long toBlock) {
        if (toBlock < fromBlock) return List.of();
        String paddedAddress = "0x000000000000000000000000" + address.substring(2);
        List<long[]> chunks = new ArrayList<>();
        for (long start = fromBlock; start <= toBlock; start += MAX_LOG_BLOCK_RANGE) {
            long end = Math.min(toBlock, start + MAX_LOG_BLOCK_RANGE - 1);
            chunks.add(new long[] {start, end});
        }
        List<CompletableFuture<List<AbstractTransferLog>>> futures = chunks.stream()
                .map(chunk -> CompletableFuture.supplyAsync(() -> {
                    List<AbstractTransferLog> combined = new ArrayList<>();
                    combined.addAll(fetchLogsWithRetry(Arrays.asList(TRANSFER_TOPIC, null, paddedAddress), chunk[0], chunk[1]));
                    combined.addAll(fetchLogsWithRetry(Arrays.asList(TRANSFER_TOPIC, paddedAddress), chunk[0], chunk[1]));
                    return combined;
                }, rpcPool))
                .toList();

        List<AbstractTransferLog> all = new ArrayList<>();
        for (CompletableFuture<List<AbstractTransferLog>> future : futures) {
            all.addAll(future.join());
        }
        all.sort((a, b) -> {
            int blockCmp = Long.compare(a.blockNumber(), b.blockNumber());
            return blockCmp != 0 ? blockCmp : Integer.compare(a.logIndex(), b.logIndex());
        });
        return all;
    }

    private List<AbstractTransferLog> fetchLogsWithRetry(List<?> topics, long fromBlock, long toBlock) {
        RuntimeException lastError = null;
        for (int attempt = 0; attempt < RPC_ATTEMPTS; attempt++) {
            try {
                Map<String, Object> filter = new LinkedHashMap<>();
                filter.put("address", contract);
                filter.put("topics", topics);
                filter.put("fromBlock", hex(fromBlock));
                filter.put("toBlock", hex(toBlock));
                JsonNode logs = rpcCall("eth_getLogs", List.of(filter));
                return AbstractTransferLog.parse(logs);
            } catch (RuntimeException ex) {
                lastError = ex;
            }
        }
        throw lastError == null ? new IllegalStateException("Base RPC 로그 조회 실패") : lastError;
    }

    private List<Map<String, Object>> enrichCards(List<HeldToken> ordered) {
        Map<Long, ObservedMeta> observed = new LinkedHashMap<>();
        List<Long> allIds = ordered.stream().map(HeldToken::tokenId).toList();
        for (int i = 0; i < allIds.size(); i += BATCH_SIZE) {
            List<Long> batch = allIds.subList(i, Math.min(allIds.size(), i + BATCH_SIZE));
            String placeholders = String.join(",", Collections.nCopies(batch.size(), "?"));
            Object[] params = batch.stream().map(String::valueOf).toArray();
            jdbc.query("""
                    SELECT token_id, collection_slug, collection_id, artist, confirmed_serial, reported_serial
                    FROM objekt_observed_token
                    WHERE token_id IN (%s)
                    """.formatted(placeholders), rs -> {
                long tokenId = Long.parseLong(rs.getString("token_id"));
                Integer confirmed = rs.getObject("confirmed_serial", Integer.class);
                Integer reported = rs.getObject("reported_serial", Integer.class);
                int serial = confirmed != null && confirmed > 0 ? confirmed
                        : (reported != null && reported > 0 ? reported : 0);
                observed.put(tokenId, new ObservedMeta(
                        safeText(rs.getString("collection_slug")),
                        safeText(rs.getString("collection_id")),
                        safeText(rs.getString("artist")),
                        serial));
            }, params);
        }

        List<Long> missingSlugIds = allIds.stream()
                .filter(id -> !observed.containsKey(id) || observed.get(id).slug().isBlank())
                .toList();
        if (!missingSlugIds.isEmpty()) {
            loadMintSlugs(missingSlugIds, BASE_CHAIN_ID, contract, observed);
            List<Long> stillMissing = missingSlugIds.stream()
                    .filter(id -> !observed.containsKey(id) || observed.get(id).slug().isBlank())
                    .toList();
            if (!stillMissing.isEmpty()) {
                loadMintSlugs(stillMissing, ABSTRACT_CHAIN_ID, ABSTRACT_CONTRACT, observed);
            }
        }

        Set<String> slugs = new LinkedHashSet<>();
        for (ObservedMeta meta : observed.values()) {
            if (!meta.slug().isBlank()) slugs.add(meta.slug());
        }
        Map<String, CatalogMeta> catalogBySlug = loadCatalogBySlug(slugs);

        List<Long> unmappedIds = allIds.stream()
                .filter(id -> {
                    ObservedMeta meta = observed.get(id);
                    return meta == null || (meta.slug().isBlank() && meta.collectionId().isBlank());
                })
                .toList();
        Map<Long, CatalogMeta> fallbackByToken = unmappedIds.isEmpty() ? Map.of() : fetchNftMetadataFallback(unmappedIds);

        Map<Long, String> needSerialTokens = new LinkedHashMap<>();
        for (HeldToken token : ordered) {
            ObservedMeta meta = observed.get(token.tokenId());
            int serial = meta == null ? 0 : meta.serial();
            if (serial <= 0 && meta != null && !meta.slug().isBlank()) {
                needSerialTokens.put(token.tokenId(), meta.slug());
            }
        }
        Map<Long, Integer> estimatedSerials = needSerialTokens.isEmpty()
                ? Map.of()
                : serialResolver.resolveSerialsForTokens(needSerialTokens);

        List<Map<String, Object>> cards = new ArrayList<>(ordered.size());
        for (HeldToken token : ordered) {
            ObservedMeta obs = observed.get(token.tokenId());
            String slug = obs == null ? "" : obs.slug();
            CatalogMeta cat = slug.isBlank() ? fallbackByToken.get(token.tokenId()) : catalogBySlug.get(slug);
            String artist = cat != null && !cat.artist().isBlank() ? cat.artist()
                    : (obs == null ? "" : obs.artist());
            if (!"triples".equalsIgnoreCase(artist)) {
                continue;
            }
            String collectionId = cat != null && !cat.collectionId().isBlank() ? cat.collectionId()
                    : (obs != null && !obs.collectionId().isBlank() ? obs.collectionId() : "오브젝트");
            String season = cat == null ? "" : cat.season();
            String member = cat == null ? "" : cat.member();
            String objektClass = cat == null ? "" : cat.objektClass();
            String collectionNo = cat != null && !cat.collectionNo().isBlank()
                    ? cat.collectionNo()
                    : collectionNoFallback(collectionId);
            String image = cat == null ? "" : GravityService.safeImage(cat.image());
            int serial = obs != null && obs.serial() > 0
                    ? obs.serial()
                    : estimatedSerials.getOrDefault(token.tokenId(), 0);

            Map<String, Object> card = new LinkedHashMap<>();
            card.put("collectionId", collectionId);
            card.put("cardTitle", ObjektSeasonCodes.cardTitle(collectionId, season));
            card.put("member", member);
            card.put("season", season);
            card.put("seasonColor", ObjektSeasonColors.colorFor(season));
            card.put("objektClass", objektClass);
            card.put("collectionNo", collectionNo);
            card.put("receivedIndex", cards.size());
            card.put("artist", artist);
            card.put("slug", slug);
            card.put("thumbnailImage", image);
            card.put("hasImage", !image.isBlank());
            card.put("hasSerial", serial > 0);
            card.put("serial", serial > 0 ? Integer.toString(serial) : "");
            card.put("detailUrl", slug.isBlank() ? ""
                    : "/cosmo/objekts/" + URLEncoder.encode(slug, StandardCharsets.UTF_8).replace("+", "%20"));
            card.put("hasDetail", !slug.isBlank());
            cards.add(Map.copyOf(card));
        }
        return cards;
    }

    private void loadMintSlugs(List<Long> tokenIds, String chainId, String mintContract,
                               Map<Long, ObservedMeta> observed) {
        if (tokenIds.isEmpty() || mintContract == null || mintContract.isBlank()) return;
        for (int i = 0; i < tokenIds.size(); i += BATCH_SIZE) {
            List<Long> batch = tokenIds.subList(i, Math.min(tokenIds.size(), i + BATCH_SIZE));
            String placeholders = String.join(",", Collections.nCopies(batch.size(), "?"));
            Object[] params = new Object[batch.size() + 2];
            params[0] = chainId;
            params[1] = mintContract;
            for (int j = 0; j < batch.size(); j++) {
                params[j + 2] = String.valueOf(batch.get(j));
            }
            jdbc.query("""
                    SELECT token_id, slug
                    FROM objekt_mint_event
                    WHERE chain_id = ? AND contract = ? AND token_id IN (%s) AND event_kind = 'mint'
                    """.formatted(placeholders), rs -> {
                long tokenId = Long.parseLong(rs.getString("token_id"));
                String slug = safeText(rs.getString("slug"));
                if (!slug.isBlank()) {
                    ObservedMeta prev = observed.get(tokenId);
                    String artist = prev != null && !prev.artist().isBlank() ? prev.artist() : "tripleS";
                    observed.put(tokenId, new ObservedMeta(
                            slug,
                            prev == null ? "" : prev.collectionId(),
                            artist,
                            prev == null ? 0 : prev.serial()));
                }
            }, params);
        }
    }

    private Map<String, CatalogMeta> loadCatalogBySlug(Set<String> slugs) {
        if (slugs.isEmpty()) return Map.of();
        Map<String, CatalogMeta> map = new LinkedHashMap<>();
        List<String> list = new ArrayList<>(slugs);
        for (int i = 0; i < list.size(); i += BATCH_SIZE) {
            List<String> batch = list.subList(i, Math.min(list.size(), i + BATCH_SIZE));
            String placeholders = String.join(",", Collections.nCopies(batch.size(), "?"));
            jdbc.query("""
                    SELECT slug, collection_id, member, season, objekt_class, collection_no,
                           artist, front_image, thumbnail_image
                    FROM objekt_catalog
                    WHERE slug IN (%s)
                    """.formatted(placeholders), rs -> {
                String slug = safeText(rs.getString("slug"));
                String image = safeText(rs.getString("front_image"));
                if (image.isBlank()) image = safeText(rs.getString("thumbnail_image"));
                String artist = safeText(rs.getString("artist"));
                if (artist.isBlank()) {
                    artist = "tripleS";
                }
                map.putIfAbsent(slug, new CatalogMeta(
                        slug,
                        safeText(rs.getString("collection_id")),
                        safeText(rs.getString("member")),
                        safeText(rs.getString("season")),
                        safeText(rs.getString("objekt_class")),
                        safeText(rs.getString("collection_no")),
                        artist,
                        image));
            }, batch.toArray());
        }
        return map;
    }

    private Map<Long, CatalogMeta> fetchNftMetadataFallback(List<Long> tokenIds) {
        List<CompletableFuture<Map.Entry<Long, CatalogMeta>>> futures = tokenIds.stream()
                .limit(40)
                .map(id -> CompletableFuture.supplyAsync(() -> {
                    try {
                        JsonNode meta = cosmo.get().uri("/bff/v3/objekts/nft-metadata/{id}", id)
                                .retrieve().body(JsonNode.class);
                        if (meta == null) return null;
                        Map<String, String> traits = new LinkedHashMap<>();
                        for (JsonNode attr : meta.path("attributes")) {
                            traits.put(attr.path("trait_type").asText(), attr.path("value").asText());
                        }
                        String name = meta.path("name").asText("").replaceFirst("\\s*#\\d+\\s*$", "").trim();
                        return Map.entry(id, new CatalogMeta(
                                "",
                                name,
                                traits.getOrDefault("Member", ""),
                                traits.getOrDefault("Season", ""),
                                traits.getOrDefault("Class", ""),
                                traits.getOrDefault("Collection", ""),
                                traits.getOrDefault("Artist", ""),
                                meta.path("image").asText("")));
                    } catch (RuntimeException ignored) {
                        return null;
                    }
                }, rpcPool))
                .toList();
        Map<Long, CatalogMeta> result = new LinkedHashMap<>();
        for (CompletableFuture<Map.Entry<Long, CatalogMeta>> future : futures) {
            Map.Entry<Long, CatalogMeta> entry = future.join();
            if (entry != null) result.put(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private JsonNode rpcCall(String method, List<?> params) {
        JsonNode response = rpc.post().body(Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", params))
                .retrieve().body(JsonNode.class);
        if (response == null || response.has("error") || !response.hasNonNull("result")) {
            throw new IllegalStateException("Base RPC 응답 오류");
        }
        return response.get("result");
    }

    private static long hexQuantity(JsonNode node) {
        String value = node.asText("");
        if (!value.matches("0x[0-9a-fA-F]+")) throw new IllegalStateException("Base RPC 숫자 오류");
        return Long.parseLong(value.substring(2), 16);
    }

    private static String hex(long value) {
        return "0x" + Long.toHexString(value);
    }

    private static String safeText(String value) {
        return value == null ? "" : value.trim();
    }

    private static String collectionNoFallback(String collectionId) {
        String[] parts = collectionId.trim().split("\\s+");
        if (parts.length == 0) return "";
        String last = parts[parts.length - 1];
        return last.chars().anyMatch(Character::isDigit) ? last : "";
    }

    @PreDestroy
    void close() {
        rpcPool.shutdownNow();
    }
}
