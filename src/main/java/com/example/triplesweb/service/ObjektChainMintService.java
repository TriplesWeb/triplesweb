package com.example.triplesweb.service;

import com.example.triplesweb.dto.ObjektCatalogDto;
import com.example.triplesweb.entity.ObjektCatalog;
import com.example.triplesweb.infra.GzipRestClients;
import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.jdbc.CannotGetJdbcConnectionException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.sql.SQLException;
import java.sql.SQLNonTransientConnectionException;
import java.sql.SQLTransientConnectionException;
import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/** Indexes issuance and retirement events without storing transfers between collectors. */
@Service
@ConditionalOnProperty(name = "objekt.mints.chain-enabled", havingValue = "true")
public class ObjektChainMintService {
    private static final Logger log = LoggerFactory.getLogger(ObjektChainMintService.class);
    private static final String ABSTRACT_CHAIN_ID = "2741";
    private static final String NULL = "0x" + "0".repeat(40);
    private static final String TRANSFER = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";

    private static final Batch EMPTY_BATCH = new Batch(List.of(), List.of(), List.of());
    private static final int PREVIEW_METADATA_LIMIT = 8;
    private static final int PREVIEW_CACHE_LIMIT = 2_000;
    private static final int LEGACY_CACHE_LIMIT = 10_000;
    private static final int PENDING_BATCH_LIMIT = 10;
    private static final long PENDING_TIME_LIMIT_MS = Duration.ofSeconds(20).toMillis();
    private static final long PENDING_STALL_WARN_INTERVAL_MS = Duration.ofHours(1).toMillis();
    private static final String OWNER_OF_SELECTOR = "0x6352211e";
    private static final String ERC721_NONEXISTENT_TOKEN_ERROR = "0x7e273289";

    private final JdbcTemplate jdbc;
    private final NamedParameterJdbcTemplate namedJdbc;
    private final TransactionTemplate transactions;
    private final ObjektService catalog;
    private final ObjektMarketDataService market;
    private final RestClient rpc;
    private final RestClient legacyRpc;
    private final String contract;
    private final String spin;
    private final String chainId;
    private final String legacyContract;
    private final long legacyMaxTokenId;
    private final long startBlock;
    private final int confirmations;
    private final int blockBatch;
    private final int previewMaxBlocks;
    private final int maxBatchesPerTick;
    private final boolean auditEnabled;
    private Boolean h2Database;

    private final Map<AbstractTransferLog, TokenMetadata> previewMetadata = new LinkedHashMap<>();
    private final Map<AbstractTransferLog, Long> metadataRetryAt = new LinkedHashMap<>();
    private final Map<Long, Boolean> legacyExistedOnAbstract = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Long, Boolean> eldest) {
            return size() > LEGACY_CACHE_LIMIT;
        }
    };
    private Batch pending = EMPTY_BATCH;
    private long nextConfirmedBlock = -1;
    private Map<String, Long> confirmedCounts = Map.of();
    private Map<String, Long> displayedCounts = Map.of();
    private boolean loaded;
    private boolean chainVerified;
    private long failedStart = -1;
    private long failedEnd = -1;
    private long consecutiveFailures;
    private Clock clock = Clock.systemUTC();
    private long lastPendingStallWarnMs = Long.MIN_VALUE;

    @Autowired
    public ObjektChainMintService(JdbcTemplate jdbc, TransactionTemplate transactions, ObjektService catalog,
                                  ObjektMarketDataService market,
                                  @Value("${objekt.mints.rpc-url:https://base-rpc.publicnode.com}") String rpcUrl,
                                  @Value("${objekt.mints.chain-id:8453}") String chainId,
                                  @Value("${objekt.mints.contract:0xfff1b07ea8439d571c35dd36e942c66e3f63f56c}") String contract,
                                  @Value("${objekt.mints.spin-address:0xd3d5f29881ad87bb10c1100e2c709c9596de345f}") String spin,
                                  @Value("${objekt.mints.confirmations:150}") int confirmations,
                                  @Value("${objekt.mints.block-batch:500}") int blockBatch,
                                  @Value("${objekt.mints.start-block:67366200}") long startBlock,
                                  @Value("${objekt.mints.legacy-max-token-id:31619887}") long legacyMaxTokenId,
                                  @Value("${objekt.mints.legacy-rpc-url:https://api.mainnet.abs.xyz}") String legacyRpcUrl,
                                  @Value("${objekt.mints.legacy-contract:0x99Bb83AE9bb0C0A6be865CaCF67760947f91Cb70}") String legacyContract,
                                  @Value("${objekt.mints.preview-max-blocks:250}") int previewMaxBlocks,
                                  @Value("${objekt.mints.max-batches-per-tick:5}") int maxBatchesPerTick,
                                  @Value("${objekt.mints.audit-enabled:false}") boolean auditEnabled) {
        this.jdbc = jdbc;
        this.namedJdbc = new NamedParameterJdbcTemplate(jdbc);
        this.transactions = transactions;
        this.catalog = catalog;
        this.market = market;
        this.rpc = GzipRestClients.create(rpcUrl, Duration.ofSeconds(3), Duration.ofSeconds(10));
        this.legacyRpc = legacyRpcUrl == null || legacyRpcUrl.isBlank()
                ? null
                : GzipRestClients.create(legacyRpcUrl, Duration.ofSeconds(3), Duration.ofSeconds(10));
        this.chainId = chainId;
        this.contract = contract.toLowerCase(Locale.ROOT);
        this.spin = spin.toLowerCase(Locale.ROOT);
        this.legacyContract = legacyContract == null ? "" : legacyContract.toLowerCase(Locale.ROOT);
        this.legacyMaxTokenId = Math.max(0L, legacyMaxTokenId);
        this.startBlock = Math.max(0L, startBlock);
        this.confirmations = Math.max(1, confirmations);
        this.blockBatch = Math.max(1, blockBatch);
        this.previewMaxBlocks = Math.max(1, previewMaxBlocks);
        this.maxBatchesPerTick = Math.max(1, maxBatchesPerTick);
        this.auditEnabled = auditEnabled;
    }

    ObjektChainMintService(JdbcTemplate jdbc, TransactionTemplate transactions, ObjektService catalog,
                           ObjektMarketDataService market, String rpcUrl, String chainId, String contract,
                           String spin, int confirmations, int blockBatch) {
        this(jdbc, transactions, catalog, market, rpcUrl, chainId, contract, spin, confirmations, blockBatch,
                0L, 0L, "", "", 250, 5, true);
    }

    @Scheduled(fixedDelayString = "${objekt.mints.chain-poll-ms:5000}", initialDelay = 1000,
            scheduler = "objektMintScheduler")
    void collect() {
        long head;
        try {
            if (!chainVerified) {
                if (!chainId.equals(Long.toString(quantity(call("eth_chainId", List.of()))))) {
                    throw new IllegalStateException("RPC 체인이 설정과 일치하지 않습니다.");
                }
                chainVerified = true;
            }
            long next = cursor(false);
            if (next < 0) {
                if (shouldCutoverDirectly()) {
                    seedCutoverCursor();
                } else {
                    initialize();
                }
                reloadView(cursor(false));
                return;
            }
            if (!loaded || next != nextConfirmedBlock) reloadView(next);
            head = quantity(call("eth_blockNumber", List.of()));
        } catch (RuntimeException error) {
            log.warn("오브젝트 민팅 수집 재시도: {}", error.getMessage());
            return;
        }

        collectConfirmed(head - confirmations);
        boolean allowPreviewMetadata = processPending();
        try {
            collectPreview(head, allowPreviewMetadata);
        } catch (RuntimeException error) {
            log.warn("오브젝트 최근 민팅 조회 재시도: {}", error.getMessage());
        }
    }

    private void collectConfirmed(long confirmed) {
        for (int batchIndex = 0; batchIndex < maxBatchesPerTick; batchIndex++) {
            long next = nextConfirmedBlock;
            if (next > confirmed) return;
            long end = Math.min(next + blockBatch - 1, confirmed);
            Batch batch;
            Commit result;
            try {
                batch = prepare(readEvents(next, end, false), false, false);
                result = transactions.execute(status -> store(next, end, batch));
            } catch (RuntimeException error) {
                warnConfirmedFailure(next, end, error);
                return;
            }
            consecutiveFailures = 0;
            try {
                applyConfirmed(end, batch, result);
            } catch (RuntimeException error) {
                log.warn("오브젝트 확정 민팅 조회 캐시 갱신 실패: {}", error.getMessage());
                return;
            }
        }
    }

    private void warnConfirmedFailure(long start, long end, RuntimeException error) {
        if (start != failedStart || end != failedEnd) consecutiveFailures = 0;
        failedStart = start;
        failedEnd = end;
        consecutiveFailures++;
        Throwable root = error;
        SQLException sqlError = null;
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            root = cause;
            if (cause instanceof SQLException sql) sqlError = sql;
        }
        String reason = root.toString();
        log.warn("오브젝트 민팅 수집 재시도 (블록 {}~{}, 연속 실패 {}회, SQL 오류 코드 {}): {}",
                start, end, consecutiveFailures, sqlError == null ? "-" : sqlError.getErrorCode(), reason);
    }

    private void applyConfirmed(long end, Batch batch, Commit result) {
        if (result == null) {
            loaded = false;
            return;
        }

        loaded = false;
        updateConfirmedCursor(end + 1);
        if (result.newMints()) {
            confirmedCounts = loadConfirmedCounts();
            Set<String> confirmedTokens = new HashSet<>();
            for (Event event : batch.events()) {
                if ("mint".equals(event.kind())) confirmedTokens.add(event.token());
            }
            pending = new Batch(pending.events().stream()
                    .filter(event -> !confirmedTokens.contains(event.token())).toList(), pending.collections(), List.of());
        }
        publishCounts();
        if (result.reloadCatalog()) catalog.reloadStoredCatalog();
        publishPendingCollections();
        loaded = true;
    }

    private void collectPreview(long head, boolean allowMetadata) {
        // Bound the live scan even if the persistent cursor is catching up after downtime.
        long scanWindow = Math.min(previewMaxBlocks, Math.max(blockBatch, confirmations));
        long start = Math.max(nextConfirmedBlock, head - scanWindow + 1);
        try {
            if (start > head) {
                pending = EMPTY_BATCH;
            } else {
                String tipHash = blockHash(head);
                var logs = readEvents(start, head, true);
                Batch preview = prepare(logs, true, allowMetadata);
                if (!tipHash.equals(blockHash(head))) {
                    throw new IllegalStateException("최근 블록이 조회 중 교체되었습니다.");
                }
                pending = preview;
            }
            publishCounts();
            publishPendingCollections();
        } finally {
            long keepFrom = Math.min(start, head) - confirmations;
            previewMetadata.keySet().removeIf(event -> event.blockNumber() < keepFrom);
            metadataRetryAt.keySet().removeIf(event -> event.blockNumber() < keepFrom);
        }
    }

    @Scheduled(cron = "${objekt.mints.audit-cron:0 40 4 * * *}", zone = "Asia/Seoul",
            scheduler = "objektMintScheduler")
    void audit() {
        if (!auditEnabled || !loaded) return;
        try {
            List<ObjektCatalog> externalCatalog = catalog.fetchExternalCatalogForAudit();
            catalog.enrichMissingBackImagesFromCatalog(externalCatalog);
            Map<String, Long> external = market.fetchExternalMintCounts();
            Set<String> ambiguousSlugs = ambiguousExternalSlugs(externalCatalog);
            int missing = 0;
            int different = 0;
            List<String> examples = new ArrayList<>();
            for (ObjektCatalog row : externalCatalog) {
                Map<String, Object> existing = findStoredCollection(row.getCollectionId());
                boolean missingCollection = existing == null;
                Long local = missingCollection ? null : confirmedCounts.get(storedSlug(existing));
                Long observed = ambiguousSlugs.contains(row.getSlug()) ? null : external.get(row.getSlug());
                if (missingCollection) missing++;
                if (observed != null && !observed.equals(local)) different++;
                if (examples.size() < 10 && (missingCollection || observed != null && !observed.equals(local))) {
                    examples.add(row.getCollectionId() + " (집계 " + local + ", 외부 공급량 " + observed + ")");
                }
            }
            log.info("오브젝트 일일 대조: 카탈로그 누락 {}, 수량 차이 {}, 공급량 slug 모호 {}, 예시 {}, 모호 slug 예시 {}",
                    missing, different, ambiguousSlugs.size(), examples, ambiguousSlugs.stream().limit(10).toList());
        } catch (RuntimeException error) {
            log.warn("오브젝트 일일 대조 실패: {}", error.getMessage());
        }
    }

    private boolean shouldCutoverDirectly() {
        Boolean hasTotals = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM objekt_mint_total)", Boolean.class);
        if (!Boolean.TRUE.equals(hasTotals)) return false;
        if (startBlock > 0) return true;
        Boolean hasOtherCursor = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM objekt_mint_cursor WHERE chain_id <> ? OR contract <> ?)",
                Boolean.class, chainId, contract);
        return Boolean.TRUE.equals(hasOtherCursor);
    }

    private void seedCutoverCursor() {
        long initialNextBlock = startBlock > 0
                ? startBlock
                : quantity(call("eth_blockNumber", List.of())) + 1;
        transactions.executeWithoutResult(status -> jdbc.update("""
                INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES (?, ?, ?)
                ON DUPLICATE KEY UPDATE next_block = next_block
                """, chainId, contract, initialNextBlock));
        log.info("오브젝트 체인 전환 커서 시드 완료: chainId={}, contract={}, nextBlock={}",
                chainId, contract, initialNextBlock);
    }

    private void initialize() {
        List<ObjektCatalog> externalCatalog = catalog.fetchExternalCatalog();
        Map<String, Long> externalCounts = market.fetchExternalMintCounts();
        Set<String> ambiguousSlugs = ambiguousExternalSlugs(externalCatalog);
        if (!ambiguousSlugs.isEmpty()) {
            log.warn("오브젝트 초기 기준 수량에서 모호한 외부 slug {}개 제외: {}",
                    ambiguousSlugs.size(), ambiguousSlugs.stream().limit(10).toList());
        }
        long cutoverBlock = quantity(call("eth_blockNumber", List.of()));
        int seeded = transactions.execute(status -> {
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES (?, ?, ?)",
                    chainId, contract, cutoverBlock + 1);
            Map<String, String> localSlugs = new HashMap<>();
            Set<String> occupiedSlugs = new HashSet<>();
            jdbc.query("SELECT collection_id, slug FROM objekt_catalog ORDER BY id", row -> {
                String slug = row.getString("slug");
                if (slug == null || slug.isBlank()) return;
                localSlugs.putIfAbsent(ObjektService.collectionNameKey(row.getString("collection_id")), slug);
                occupiedSlugs.add(slug.stripTrailing().toLowerCase(Locale.ROOT));
            });
            Map<String, Long> counts = new LinkedHashMap<>();
            for (ObjektCatalog row : externalCatalog) {
                String sourceSlug = row.getSlug();
                if (sourceSlug == null || sourceSlug.isBlank()) continue;
                String name = row.getCollectionId();
                String localSlug = localSlugs.computeIfAbsent(ObjektService.collectionNameKey(name), key -> {
                    String slug = sourceSlug;
                    if (!occupiedSlugs.add(slug.stripTrailing().toLowerCase(Locale.ROOT))) {
                        slug = disambiguatedSlug(name);
                        if (!occupiedSlugs.add(slug)) {
                            throw new IllegalStateException("초기 카탈로그 slug 충돌: " + slug);
                        }
                    }
                    return storeCollection(row, slug);
                });
                Long count = ambiguousSlugs.contains(sourceSlug) ? null : externalCounts.get(sourceSlug);
                if (count != null) counts.putIfAbsent(localSlug, count);
            }
            if (counts.isEmpty()) {
                throw new IllegalStateException("시작 시점에 가져온 tripleS 기준 수량이 비어 있습니다.");
            }
            jdbc.batchUpdate("""
                    INSERT INTO objekt_mint_total (slug, baseline_count) VALUES (?, ?)
                    ON DUPLICATE KEY UPDATE baseline_count = baseline_count
                    """, counts.entrySet(), 250, (statement, row) -> {
                        statement.setString(1, row.getKey());
                        statement.setLong(2, row.getValue());
                    });
            return counts.size();
        });
        log.info("오브젝트 기준 수량 저장 완료: {}개 컬렉션, 체인 수집 시작 블록 {}", seeded, cutoverBlock + 1);
    }

    private static Set<String> ambiguousExternalSlugs(List<ObjektCatalog> externalCatalog) {
        Map<String, String> namesBySlug = new HashMap<>();
        Set<String> ambiguous = new LinkedHashSet<>();
        for (ObjektCatalog row : externalCatalog) {
            String slug = row.getSlug();
            if (slug == null || slug.isBlank()) continue;
            String name = ObjektService.collectionNameKey(row.getCollectionId());
            String first = namesBySlug.putIfAbsent(slug, name);
            if (first != null && !first.equals(name)) ambiguous.add(slug);
        }
        return ambiguous;
    }

    private List<AbstractTransferLog> readEvents(long start, long end, boolean mintOnly) {
        Map<String, AbstractTransferLog> logs = new LinkedHashMap<>();
        for (AbstractTransferLog event : queryLogs(start, end, List.of(TRANSFER, topic(NULL)))) {
            logs.put(event.blockNumber() + ":" + event.logIndex(), event);
        }
        if (mintOnly) {
            if (logs.values().stream().anyMatch(row -> !row.blockHash().matches("0x[0-9a-f]{64}"))) {
                throw new IllegalStateException("최근 민팅 이벤트의 블록 해시를 읽지 못했습니다.");
            }
            return List.copyOf(logs.values());
        }
        List<Object> recipients = new ArrayList<>();
        recipients.add(TRANSFER);
        recipients.add(null);
        recipients.add(List.of(topic(NULL), topic(spin)));
        for (AbstractTransferLog event : queryLogs(start, end, recipients)) {
            logs.put(event.blockNumber() + ":" + event.logIndex(), event);
        }
        return List.copyOf(logs.values());
    }

    private Batch prepare(List<AbstractTransferLog> logs, boolean preview, boolean allowMetadata) {
        List<Event> events = new ArrayList<>();
        Map<String, ObjektCatalog> newCollections = new LinkedHashMap<>();
        Set<String> candidateSlugs = new HashSet<>();
        Map<String, CollectionRef> tokenCollections = new HashMap<>();
        Set<TokenEvent> seen = new HashSet<>();
        List<String> tokens = logs.stream()
                .map(row -> Long.toUnsignedString(row.tokenId())).distinct().toList();
        for (int offset = 0; offset < tokens.size(); offset += 250) {
            namedJdbc.query("""
                    SELECT token_id, event_kind, slug FROM objekt_mint_event
                    WHERE chain_id = :chain AND contract = :contract AND token_id IN (:tokens)
                    """, Map.of("chain", chainId, "contract", contract,
                    "tokens", tokens.subList(offset, Math.min(offset + 250, tokens.size()))), row -> {
                String token = row.getString("token_id");
                tokenCollections.put(token, new CollectionRef(row.getString("slug"), null));
                seen.add(new TokenEvent(token, row.getString("event_kind")));
            });
        }
        List<AbstractTransferLog> ordered = logs.stream()
                .sorted(Comparator.comparingLong(AbstractTransferLog::blockNumber)
                        .thenComparingInt(AbstractTransferLog::logIndex)).toList();
        List<AbstractTransferLog> eligibleLogs = new ArrayList<>(ordered.size());
        for (AbstractTransferLog row : ordered) {
            String kind = eventKind(row.fromAddress(), row.toAddress(), spin);
            if (kind == null || (preview && !"mint".equals(kind))) {
                throw new IllegalStateException("RPC가 필터 범위 밖의 이벤트를 반환했습니다.");
            }
            String token = Long.toUnsignedString(row.tokenId());
            if ("mint".equals(kind) && !seen.contains(new TokenEvent(token, kind))
                    && isLegacyMigration(row.tokenId(), token)) {
                continue;
            }
            eligibleLogs.add(row);
        }
        if (allowMetadata) prefetchPreviewMetadata(eligibleLogs, seen);
        List<AbstractTransferLog> deferred = new ArrayList<>();
        Map<Long, Instant> blockDates = new HashMap<>();
        for (AbstractTransferLog row : eligibleLogs) {
            String token = Long.toUnsignedString(row.tokenId());
            String kind = eventKind(row.fromAddress(), row.toAddress(), spin);
            if (!seen.add(new TokenEvent(token, kind))) continue;
            CollectionRef ref = tokenCollections.get(token);
            if (!"mint".equals(kind)) {
                if (ref == null) ref = findStoredTokenCollection(token);
                if (ref == null) continue;
            } else if (ref == null) {
                TokenMetadata metadata = previewMetadata.get(row);
                if (!preview && metadata == null) {
                    JsonNode cached = market.cachedTokenMetadata(token);
                    if (cached != null) {
                        try {
                            metadata = parseMetadata(cached);
                        } catch (IllegalArgumentException | IllegalStateException invalid) {
                            market.discardTokenMetadata(token);
                        }
                    }
                }
                if (metadata == null) {
                    if (!preview) deferred.add(row);
                    continue;
                }
                if (!canCountMint(metadata, row, token)) continue;
                ref = resolveCollection(metadata, row, newCollections, candidateSlugs, blockDates);
            }
            if (!ref.slug().isEmpty()) events.add(new Event(row, token, kind, ref));
        }
        return new Batch(events, List.copyOf(newCollections.values()), deferred);
    }

    private boolean isLegacyRange(long tokenId) {
        return legacyMaxTokenId > 0 && Long.compareUnsigned(tokenId, legacyMaxTokenId) <= 0;
    }

    private boolean isLegacyMigration(long tokenId, String token) {
        if (!isLegacyRange(tokenId)) return false;
        synchronized (legacyExistedOnAbstract) {
            Boolean cached = legacyExistedOnAbstract.get(tokenId);
            if (cached != null) return cached;
        }
        Boolean inLegacyDb = legacyContract.isBlank()
                ? jdbc.queryForObject("""
                        SELECT EXISTS (
                            SELECT 1 FROM objekt_mint_event
                            WHERE chain_id = ? AND token_id = ? AND event_kind = 'mint'
                        )
                        """, Boolean.class, ABSTRACT_CHAIN_ID, token)
                : jdbc.queryForObject("""
                        SELECT EXISTS (
                            SELECT 1 FROM objekt_mint_event
                            WHERE chain_id = ? AND contract = ? AND token_id = ? AND event_kind = 'mint'
                        )
                        """, Boolean.class, ABSTRACT_CHAIN_ID, legacyContract, token);
        if (Boolean.TRUE.equals(inLegacyDb)) {
            cacheLegacyExistence(tokenId, true);
            return true;
        }
        boolean existedOnAbstract = queryAbstractOwnerExists(token);
        cacheLegacyExistence(tokenId, existedOnAbstract);
        return existedOnAbstract;
    }

    private void cacheLegacyExistence(long tokenId, boolean existed) {
        synchronized (legacyExistedOnAbstract) {
            legacyExistedOnAbstract.put(tokenId, existed);
        }
    }

    private boolean queryAbstractOwnerExists(String token) {
        if (legacyRpc == null || legacyContract.isBlank()) {
            throw new IllegalStateException("레거시 Abstract RPC 설정이 비어 있어 토큰 " + token + "을 검증할 수 없습니다.");
        }
        String hexToken = new BigInteger(token).toString(16);
        if (hexToken.length() > 64) throw new IllegalStateException("잘못된 토큰 번호입니다: " + token);
        String callData = OWNER_OF_SELECTOR + "0".repeat(64 - hexToken.length()) + hexToken;
        JsonNode response = legacyRpc.post()
                .body(Map.of("jsonrpc", "2.0", "id", 1, "method", "eth_call",
                        "params", List.of(Map.of("to", legacyContract, "data", callData), "latest")))
                .retrieve().body(JsonNode.class);
        if (response == null) {
            throw new IllegalStateException("Abstract ownerOf 응답이 비어 있습니다: " + token);
        }
        if (response.has("error")) {
            String errorData = response.path("error").path("data").asText("");
            if (errorData.toLowerCase(Locale.ROOT).startsWith(ERC721_NONEXISTENT_TOKEN_ERROR)) {
                return false;
            }
            throw new IllegalStateException("Abstract ownerOf 조회 오류(" + token + "): " + response.path("error"));
        }
        String result = response.path("result").asText("");
        if (!result.matches("0x0{24}[0-9a-fA-F]{40}")) {
            throw new IllegalStateException("Abstract ownerOf 반환값이 올바르지 않습니다(" + token + "): " + result);
        }
        return !result.equalsIgnoreCase("0x" + "0".repeat(64));
    }

    private static boolean isOfflineAClass(TokenMetadata metadata, String token) {
        if (metadata.collectionId().isEmpty()) return true;
        String collectionNo = metadata.traits().getOrDefault("Collection", "").strip();
        if (!collectionNo.endsWith("A")) {
            log.warn("Abstract 미존재 레거시 범위 토큰 {}의 컬렉션({})이 A 클래스가 아니므로 집계에서 제외합니다.",
                    token, collectionNo);
            return false;
        }
        return true;
    }

    private CollectionRef resolveCollection(TokenMetadata metadata, AbstractTransferLog row,
                                            Map<String, ObjektCatalog> newCollections, Set<String> candidateSlugs,
                                            Map<Long, Instant> blockDates) {
        String name = metadata.collectionId();
        if (name.isEmpty()) return new CollectionRef("", null);
        Map<String, Object> existing = findStoredCollection(name);
        if (existing != null) {
            return new CollectionRef(storedSlug(existing), null);
        }
        ObjektCatalog candidate = newCollections.computeIfAbsent(ObjektService.collectionNameKey(name), key -> {
            Instant date = row.blockTimestamp() == null
                    ? blockDates.computeIfAbsent(row.blockNumber(), this::blockDate)
                    : Instant.ofEpochSecond(row.blockTimestamp());
            String slug = collectionSlug(name);
            Map<String, Object> occupying = catalog.findByKey(slug);
            if ((occupying != null && occupying.get("collectionId") instanceof String otherName
                    && !key.equals(ObjektService.collectionNameKey(otherName))) || candidateSlugs.contains(slug)) {
                slug = disambiguatedSlug(name);
            }
            if (!candidateSlugs.add(slug)) {
                throw new IllegalStateException("묶음 내 컬렉션 slug 충돌: " + slug);
            }
            return collection(metadata.data(), metadata.traits(), name, slug, date);
        });
        return new CollectionRef(candidate.getSlug(), candidate.getCollectionId());
    }

    private Map<String, Object> findStoredCollection(String name) {
        Map<String, Object> existing = catalog.findStoredByCollectionName(name);
        return existing == null || existing.isEmpty() ? null : existing;
    }

    private CollectionRef findStoredTokenCollection(String token) {
        String legacyContractFilter = legacyContract.isBlank() ? "" : " AND contract = :legacyContract";
        List<String> slugs = namedJdbc.queryForList("""
                SELECT slug FROM objekt_mint_event
                WHERE chain_id = :chain AND contract = :contract AND token_id = :token AND event_kind = 'mint'
                UNION
                SELECT slug FROM objekt_mint_event
                WHERE chain_id = :legacyChain AND token_id = :token AND event_kind = 'mint'
                """ + legacyContractFilter + " LIMIT 2", Map.of("chain", chainId, "contract", contract,
                "token", token, "legacyChain", ABSTRACT_CHAIN_ID, "legacyContract", legacyContract), String.class);
        if (slugs.size() == 1) return new CollectionRef(slugs.get(0), null);
        if (slugs.size() > 1) return null;
        String observed = jdbc.query("""
                SELECT collection_slug FROM objekt_observed_token
                WHERE token_id = ? AND LOWER(artist) = 'triples'
                """, rs -> rs.next() ? rs.getString(1) : null, token);
        return observed == null || observed.isBlank() ? null : new CollectionRef(observed, null);
    }

    private boolean processPending() {
        boolean catalogChanged = false;
        boolean countsChanged = false;
        try {
            boolean alchemy = market.alchemyEnabled();
            int batchSize = alchemy ? 100 : 20;
            int batchLimit = alchemy ? PENDING_BATCH_LIMIT : 1;
            long startedAt = clock.millis();
            for (int i = 0; i < batchLimit && clock.millis() - startedAt < PENDING_TIME_LIMIT_MS; i++) {
                // Keep the same due cutoff so a deferred token cannot reappear during this tick.
                List<PendingMint> due = findDueMints(startedAt, batchSize);
                boolean batchSucceeded = true;
                long remainingMs = PENDING_TIME_LIMIT_MS - (clock.millis() - startedAt);
                if (due.isEmpty() || (alchemy && remainingMs <= 0)) break;
                Map<String, JsonNode> batch = alchemy
                        ? market.fetchTokenMetadataBatch(due.stream().map(PendingMint::token).toList(),
                                Duration.ofMillis(remainingMs)) : null;
                for (PendingMint mint : due) {
                    if (alchemy && clock.millis() - startedAt >= PENDING_TIME_LIMIT_MS) return true;
                    try {
                        Commit applied = processMint(mint, batch, startedAt);
                        if (applied != null) {
                            catalogChanged |= applied.reloadCatalog();
                            countsChanged |= applied.newMints();
                        }
                    } catch (CosmoPublicApi.Unavailable unavailable) {
                        throw unavailable;
                    } catch (RuntimeException ex) {
                        if (databaseUnavailable(ex)) throw ex;
                        backoff(mint, startedAt);
                        batchSucceeded = false;
                        log.warn("오브젝트 대기열 토큰 {} 처리 실패: {}", mint.token(), ex.getMessage());
                    }
                }
                if (due.size() < batchSize || !batchSucceeded) break;
            }
        } catch (MetadataHttpGate.BudgetExceeded budgetExceeded) {
            return true;
        } catch (CosmoPublicApi.Unavailable unavailable) {
            warnPendingUnavailable();
            return false;
        } catch (RuntimeException ex) {
            if (databaseUnavailable(ex)) log.warn("오브젝트 대기열 DB 연결 실패: {}", ex.getMessage());
            else log.warn("오브젝트 대기열 처리 실패: {}", ex.getMessage());
        } finally {
            if (catalogChanged || countsChanged) {
                try {
                    applyPending(catalogChanged, countsChanged);
                } catch (RuntimeException error) {
                    loaded = false;
                    log.warn("오브젝트 대기열 반영 후 조회 갱신 실패: {}", error.getMessage());
                }
            }
        }
        return true;
    }

    private List<PendingMint> findDueMints(long dueBefore, int batchSize) {
        return jdbc.query("""
                SELECT * FROM objekt_mint_pending
                WHERE chain_id = ? AND contract = ? AND next_attempt_ms <= ?
                ORDER BY block_number, log_index LIMIT ?
                """, (rs, index) -> new PendingMint(rs.getString("token_id"),
                new AbstractTransferLog(rs.getLong("block_number"), rs.getInt("log_index"),
                        rs.getString("tx_hash"), Long.parseUnsignedLong(rs.getString("token_id")),
                        NULL, "", rs.getObject("block_timestamp", Long.class)), rs.getInt("attempts")),
                chainId, contract, dueBefore, batchSize);
    }

    private void warnPendingUnavailable() {
        long now = clock.millis();
        if (lastPendingStallWarnMs != Long.MIN_VALUE
                && now - lastPendingStallWarnMs < PENDING_STALL_WARN_INTERVAL_MS) {
            return;
        }
        lastPendingStallWarnMs = now;
        try {
            Long pendingCount = jdbc.queryForObject(
                    "SELECT COUNT(*) FROM objekt_mint_pending WHERE chain_id = ? AND contract = ?",
                    Long.class, chainId, contract);
            log.warn("오브젝트 대기열 처리가 메타데이터 조회 실패로 지연 중입니다 (대기 {}건)",
                    pendingCount == null ? 0L : pendingCount);
        } catch (RuntimeException ex) {
            log.warn("오브젝트 대기열 처리가 메타데이터 조회 실패로 지연 중입니다 (대기 건수 조회 실패: {})",
                    ex.getMessage());
        }
    }

    private Commit processMint(PendingMint mint, Map<String, JsonNode> fetched, long dueBefore) {
        TokenMetadata metadata;
        try {
            metadata = parseMetadata(fetched == null ? market.fetchCollectedTokenMetadata(mint.token()) : fetched.get(mint.token()));
        } catch (CosmoPublicApi.Unavailable unavailable) {
            throw unavailable;
        } catch (IllegalArgumentException | IllegalStateException invalid) {
            market.discardTokenMetadata(mint.token());
            backoff(mint, dueBefore);
            return null;
        }
        Map<String, ObjektCatalog> collections = new LinkedHashMap<>();
        List<Event> events = new ArrayList<>();
        if (!metadata.collectionId().isEmpty() && canCountMint(metadata, mint.log(), mint.token())) {
            CollectionRef ref = resolveCollection(metadata, mint.log(), collections, new HashSet<>(), new HashMap<>());
            events.add(new Event(mint.log(), mint.token(), "mint", ref));
        }
        Batch batch = new Batch(events, List.copyOf(collections.values()), List.of());
        return transactions.execute(status -> {
            cursor(true);
            int removed = jdbc.update("""
                    DELETE FROM objekt_mint_pending WHERE chain_id = ? AND contract = ? AND token_id = ?
                    """, chainId, contract, mint.token());
            if (removed == 0) return null;
            // storeEvents resolves candidate names and slug collisions against the locked DB rows.
            boolean alreadyStored = Boolean.TRUE.equals(jdbc.queryForObject("""
                    SELECT EXISTS (SELECT 1 FROM objekt_mint_event WHERE chain_id = ? AND contract = ?
                    AND token_id = ? AND event_kind = 'mint')
                    """, Boolean.class, chainId, contract, mint.token()));
            return alreadyStored ? null : storeEvents(batch);
        });
    }

    private void backoff(PendingMint mint, long dueBefore) {
        long delay = Math.min(86_400_000L, 20_000L << Math.min(13, mint.attempts()));
        jdbc.update("""
                UPDATE objekt_mint_pending SET attempts = attempts + 1, next_attempt_ms = ?
                WHERE chain_id = ? AND contract = ? AND token_id = ? AND attempts = ?
                """, Math.max(dueBefore, clock.millis()) + delay, chainId, contract, mint.token(), mint.attempts());
    }

    private void applyPending(boolean catalogChanged, boolean countsChanged) {
        if (countsChanged) confirmedCounts = loadConfirmedCounts();
        publishCounts();
        if (catalogChanged) catalog.reloadStoredCatalog();
        publishPendingCollections();
        loaded = true;
    }

    private static boolean databaseUnavailable(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            if (cause instanceof CannotGetJdbcConnectionException
                    || cause instanceof DataAccessResourceFailureException
                    || cause instanceof SQLTransientConnectionException
                    || cause instanceof SQLNonTransientConnectionException) {
                return true;
            }
            if (cause instanceof SQLException sql && sql.getSQLState() != null && sql.getSQLState().startsWith("08")) {
                return true;
            }
        }
        return false;
    }

    private boolean canCountMint(TokenMetadata metadata, AbstractTransferLog row, String token) {
        return !isLegacyRange(row.tokenId()) || isOfflineAClass(metadata, token);
    }

    private void prefetchPreviewMetadata(List<AbstractTransferLog> logs, Set<TokenEvent> seen) {
        long now = System.currentTimeMillis();
        List<AbstractTransferLog> selected = logs.stream().filter(row -> {
            String token = Long.toUnsignedString(row.tokenId());
            return !seen.contains(new TokenEvent(token, "mint")) && !previewMetadata.containsKey(row)
                    && metadataRetryAt.getOrDefault(row, 0L) <= now;
        }).limit(market.alchemyEnabled() ? 32 : PREVIEW_METADATA_LIMIT).toList();
        Map<String, JsonNode> batch = null;
        if (market.alchemyEnabled() && selected.size() > 5) {
            try {
                batch = market.fetchTokenMetadataBatch(selected.stream()
                        .map(row -> Long.toUnsignedString(row.tokenId())).toList());
            } catch (CosmoPublicApi.Unavailable unavailable) {
                return;
            }
        }
        for (AbstractTransferLog row : selected) {
            String token = Long.toUnsignedString(row.tokenId());
            try {
                JsonNode value = batch == null ? market.fetchCollectedTokenMetadata(token) : batch.get(token);
                putPreviewEntry(previewMetadata, row, parseMetadata(value));
                metadataRetryAt.remove(row);
            } catch (CosmoPublicApi.Unavailable unavailable) {
                break;
            } catch (IllegalArgumentException | IllegalStateException invalid) {
                market.discardTokenMetadata(token);
                putPreviewEntry(metadataRetryAt, row, System.currentTimeMillis() + 20_000);
            }
        }
    }

    private static <T> void putPreviewEntry(Map<AbstractTransferLog, T> cache, AbstractTransferLog row, T value) {
        cache.put(row, value);
        if (cache.size() > PREVIEW_CACHE_LIMIT) cache.remove(cache.keySet().iterator().next());
    }

    private TokenMetadata parseMetadata(JsonNode metadata) {
        if (metadata == null) throw new IllegalArgumentException("메타데이터가 없습니다.");
        Map<String, String> traits = new HashMap<>();
        for (JsonNode attribute : metadata.path("attributes")) {
            traits.put(attribute.path("trait_type").asText(), attribute.path("value").asText());
        }
        if (!"triples".equalsIgnoreCase(requiredTrait(traits, "Artist"))) {
            return new TokenMetadata(metadata, traits, "");
        }
        if ("Unit".equalsIgnoreCase(traits.get("Class"))) {
            for (JsonNode attribute : metadata.path("attributes")) {
                String value = attribute.path("value").asText();
                if (value.toLowerCase(Locale.ROOT).contains(" x ")) traits.put("Member", value);
            }
        }
        String name = ObjektService.normalizeCollectionName(metadata.path("name").asText())
                .replaceFirst(" #\\d+$", "");
        if (name.isBlank()) throw new IllegalStateException("오브젝트 컬렉션 이름이 없습니다.");
        if (findStoredCollection(name) == null) {
            collectionSlug(name);
            for (String trait : List.of("Season", "Collection", "Member", "Class")) requiredTrait(traits, trait);
        }
        return new TokenMetadata(metadata, traits, name);
    }

    static String eventKind(String from, String to, String spin) {
        if (NULL.equals(from)) return "mint";
        if (NULL.equals(to)) return "burn";
        if (spin.equals(to)) return "spin";
        return null;
    }

    private static String requiredTrait(Map<String, String> traits, String key) {
        String value = traits.getOrDefault(key, "").strip();
        if (value.isEmpty()) throw new IllegalStateException("COSMO 메타데이터에 " + key + " 항목이 없습니다.");
        return value;
    }

    private static String collectionSlug(String name) {
        String slug = Normalizer.normalize(name.toLowerCase(Locale.ROOT), Normalizer.Form.NFD)
                .replaceAll("[\\u0300-\\u036f]", "").replaceAll("[^\\w\\s-]", "").replaceAll("\\s+", "-");
        if (!slug.matches("[a-z0-9_][a-z0-9_-]{0,199}")) {
            throw new IllegalStateException("컬렉션 slug가 올바르지 않습니다.");
        }
        return slug;
    }

    private static String disambiguatedSlug(String name) {
        String base = collectionSlug(name);
        String suffix = UUID.nameUUIDFromBytes(ObjektService.collectionNameKey(name).getBytes(StandardCharsets.UTF_8))
                .toString().replace("-", "");
        // Chain-created rows also use the slug as their external ID (VARCHAR(80)).
        return base.substring(0, Math.min(base.length(), 79 - suffix.length())) + "-" + suffix;
    }

    private static ObjektCatalog collection(JsonNode metadata, Map<String, String> traits, String name, String slug,
                                            Instant date) {
        String number = requiredTrait(traits, "Collection");
        String image = metadata.path("image").asText();
        return new ObjektCatalogDto(slug, date.toString(), slug, name, requiredTrait(traits, "Season"),
                requiredTrait(traits, "Member"), "triples", number, requiredTrait(traits, "Class"),
                image.replaceFirst("/(4x|original)/", "/thumbnail/"), image, "",
                metadata.path("background_color").asText(), "", number.contains("Z") ? "online" : "offline",
                "", "", "", "", "").toEntity();
    }

    private long cursor(boolean lock) {
        Long nextBlock = jdbc.query("SELECT next_block FROM objekt_mint_cursor WHERE chain_id = ? AND contract = ?"
                        + (lock ? " FOR UPDATE" : ""),
                rows -> rows.next() ? rows.getLong(1) : null, chainId, contract);
        return nextBlock == null ? -1L : nextBlock;
    }

    private Commit store(long expected, long end, Batch batch) {
        if (cursor(true) != expected) return null;
        jdbc.batchUpdate("""
                INSERT IGNORE INTO objekt_mint_pending
                    (chain_id, contract, token_id, block_number, log_index, tx_hash, block_timestamp)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, batch.deferred(), 250, (statement, row) -> {
            statement.setString(1, chainId);
            statement.setString(2, contract);
            statement.setString(3, Long.toUnsignedString(row.tokenId()));
            statement.setLong(4, row.blockNumber());
            statement.setInt(5, row.logIndex());
            statement.setString(6, row.txHash());
            statement.setObject(7, row.blockTimestamp(), java.sql.Types.BIGINT);
        });
        Commit result = storeEvents(batch);
        jdbc.update("UPDATE objekt_mint_cursor SET next_block = ? WHERE chain_id = ? AND contract = ?",
                end + 1, chainId, contract);
        return result;
    }

    private Commit storeEvents(Batch batch) {
        Map<String, String> storedSlugs = new HashMap<>();
        for (ObjektCatalog collection : batch.collections()) {
            storedSlugs.put(collection.getCollectionId(), storeCollection(collection));
        }
        Map<String, Long> increments = new LinkedHashMap<>();
        jdbc.batchUpdate("""
                INSERT INTO objekt_mint_event
                    (chain_id, contract, token_id, event_kind, slug, block_number, log_index, tx_hash)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, batch.events(), 250, (statement, event) -> {
            statement.setString(1, chainId);
            statement.setString(2, contract);
            statement.setString(3, event.token());
            statement.setString(4, event.kind());
            statement.setString(5, event.storedSlug(storedSlugs));
            statement.setLong(6, event.log().blockNumber());
            statement.setInt(7, event.log().logIndex());
            statement.setString(8, event.log().txHash());
        });
        for (Event event : batch.events()) {
            if ("mint".equals(event.kind())) increments.merge(event.storedSlug(storedSlugs), 1L, Long::sum);
        }
        jdbc.batchUpdate("""
                INSERT INTO objekt_mint_total (slug, baseline_count, new_mints) VALUES (?, 0, ?)
                ON DUPLICATE KEY UPDATE new_mints = new_mints + VALUES(new_mints)
                """, increments.entrySet(), 250, (statement, row) -> {
            statement.setString(1, row.getKey());
            statement.setLong(2, row.getValue());
        });
        return new Commit(!storedSlugs.isEmpty(), !increments.isEmpty());
    }

    private String storeCollection(ObjektCatalog row) {
        String name = row.getCollectionId();
        StoredCollection existing = findCatalogForUpdate(name);
        if (existing != null) return validateStoredCollection(name, existing);
        String slug = row.getSlug();
        if (slugOccupied(slug, name)) {
            slug = disambiguatedSlug(name);
            if (slugOccupied(slug, name)) throw new IllegalStateException("저장된 컬렉션과 slug 충돌: " + slug);
        }
        return storeCollection(row, slug);
    }

    private String storeCollection(ObjektCatalog row, String slug) {
        String name = row.getCollectionId();
        boolean slugChanged = !slug.equals(row.getSlug());
        String externalId = Objects.equals(row.getExternalId(), row.getSlug()) ? slug : row.getExternalId();
        String searchText = slugChanged ? row.getSearchText() + " " + slug : row.getSearchText();
        // The unique index decides whether the name is already present under the database collation.
        jdbc.update("""
                INSERT INTO objekt_catalog
                    (external_id, created_at, slug, collection_id, season, member, artist, collection_no,
                     objekt_class, thumbnail_image, front_image, back_image, background_color, text_color,
                     on_offline, has_audio, original_front_image, original_back_image, front_media, band_image_url,
                     search_text, season_key, class_key, number_value)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON DUPLICATE KEY UPDATE id = id
                """, externalId, row.getCreatedAt(), slug, name, row.getSeason(),
                row.getMember(), row.getArtist(), row.getCollectionNo(), row.getObjektClass(), row.getThumbnailImage(),
                row.getFrontImage(), row.getBackImage(), row.getBackgroundColor(), row.getTextColor(), row.getOnOffline(),
                row.getHasAudio(), row.getOriginalFrontImage(), row.getOriginalBackImage(), row.getFrontMedia(),
                row.getBandImageUrl(), searchText, row.getSeasonKey(), row.getClassKey(), row.getNumberValue());
        StoredCollection stored = findCatalogForUpdate(name);
        if (stored == null) throw new IllegalStateException("저장한 컬렉션을 다시 읽지 못했습니다: " + name);
        return validateStoredCollection(name, stored);
    }

    private StoredCollection findCatalogForUpdate(String name) {
        StoredCollection exact = jdbc.query("""
                SELECT collection_id, slug FROM objekt_catalog WHERE collection_id = ? FOR UPDATE
                """, rs -> rs.next() ? new StoredCollection(rs.getString(1), rs.getString(2)) : null, name);
        if (exact != null || !h2Database()) return exact;
        return jdbc.query("""
                SELECT collection_id, slug FROM objekt_catalog WHERE LOWER(collection_id) = LOWER(?) FOR UPDATE
                """, rs -> rs.next() ? new StoredCollection(rs.getString(1), rs.getString(2)) : null, name);
    }

    private boolean h2Database() {
        if (h2Database != null) return h2Database;
        var dataSource = jdbc.getDataSource();
        if (dataSource == null) {
            h2Database = false;
            return false;
        }
        try (var connection = dataSource.getConnection()) {
            h2Database = connection.getMetaData().getDatabaseProductName().toLowerCase(Locale.ROOT).contains("h2");
        } catch (SQLException ex) {
            throw new IllegalStateException("DB 종류를 확인하지 못했습니다.", ex);
        }
        return h2Database;
    }

    private static String validateStoredCollection(String name, StoredCollection stored) {
        if (!ObjektService.collectionNameKey(name).equals(ObjektService.collectionNameKey(stored.name()))) {
            throw new IllegalStateException("DB 컬렉션 이름 불일치: 요청 '" + name + "', 저장 '" + stored.name() + "'");
        }
        requireStoredSlug(stored.slug());
        return stored.slug();
    }

    private boolean slugOccupied(String slug, String name) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM objekt_catalog WHERE slug = ? AND collection_id <> ?)
                """, Boolean.class, slug, name));
    }

    private static void requireStoredSlug(String slug) {
        if (slug == null || slug.isBlank()) throw new IllegalStateException("저장된 컬렉션에 slug가 없습니다.");
    }

    private static String storedSlug(Map<String, Object> collection) {
        String slug = (String) collection.get("slug");
        requireStoredSlug(slug);
        return slug;
    }

    private Map<String, Long> loadConfirmedCounts() {
        return jdbc.query("SELECT slug, baseline_count + new_mints FROM objekt_mint_total ORDER BY slug",
                rows -> {
                    Map<String, Long> result = new TreeMap<>();
                    while (rows.next()) result.put(rows.getString(1), rows.getLong(2));
                    return result;
                });
    }

    private void publishCounts() {
        Map<String, Long> counts = new TreeMap<>(confirmedCounts);
        for (Event event : pending.events()) {
            if (event.log().blockNumber() >= nextConfirmedBlock) counts.merge(event.slug(), 1L, Long::sum);
        }
        if (counts.equals(displayedCounts)) return;
        market.installMintCounts(counts);
        displayedCounts = counts;
    }

    private void publishPendingCollections() {
        Set<String> pendingSlugs = new HashSet<>();
        for (Event event : pending.events()) {
            if (event.log().blockNumber() >= nextConfirmedBlock) pendingSlugs.add(event.slug());
        }
        catalog.publishPendingCollections(pending.collections().stream()
                .filter(row -> pendingSlugs.contains(row.getSlug())).toList());
    }

    private void reloadView(long next) {
        updateConfirmedCursor(next);
        confirmedCounts = loadConfirmedCounts();
        publishCounts();
        catalog.reloadStoredCatalog();
        publishPendingCollections();
        loaded = true;
    }

    private void updateConfirmedCursor(long next) {
        nextConfirmedBlock = next;
    }

    private List<AbstractTransferLog> queryLogs(long start, long end, List<?> topics) {
        JsonNode response = call("eth_getLogs",
                List.of(Map.of("address", contract, "topics", topics, "fromBlock", hex(start), "toBlock", hex(end))));
        List<AbstractTransferLog> parsed = AbstractTransferLog.parse(response);
        if (!response.isArray() || response.size() != parsed.size()) {
            throw new IllegalStateException("RPC 이벤트 목록을 완전히 읽지 못했습니다.");
        }
        for (AbstractTransferLog row : parsed) {
            if (row.blockNumber() < start || row.blockNumber() > end || row.logIndex() < 0
                    || !row.txHash().matches("0x[0-9a-f]{64}")) {
                throw new IllegalStateException("RPC 이벤트 값이 올바르지 않습니다.");
            }
        }
        return parsed;
    }

    private String blockHash(long block) {
        String hash = call("eth_getBlockByNumber", List.of(hex(block), false)).path("hash").asText();
        if (!hash.matches("0x[0-9a-fA-F]{64}")) throw new IllegalStateException("RPC 블록 해시를 읽지 못했습니다.");
        return hash;
    }

    private Instant blockDate(long block) {
        return Instant.ofEpochSecond(quantity(call("eth_getBlockByNumber", List.of(hex(block), false)).path("timestamp")));
    }

    private JsonNode call(String method, List<?> parameters) {
        JsonNode response = rpc.post().body(Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", parameters))
                .retrieve().body(JsonNode.class);
        if (response == null || response.has("error") || !response.hasNonNull("result")) {
            throw new IllegalStateException(method + " 응답을 읽지 못했습니다.");
        }
        return response.get("result");
    }

    private static long quantity(JsonNode value) {
        String hex = value.asText();
        if (!hex.matches("0x[0-9a-fA-F]+")) throw new IllegalStateException("RPC 블록 번호를 읽지 못했습니다.");
        return Long.parseLong(hex.substring(2), 16);
    }

    private static String topic(String address) {
        if (!address.matches("0x[0-9a-f]{40}")) throw new IllegalStateException("체인 주소 설정이 올바르지 않습니다.");
        return "0x" + "0".repeat(24) + address.substring(2);
    }

    private static String hex(long value) {
        return "0x" + Long.toHexString(value);
    }

    private record TokenMetadata(JsonNode data, Map<String, String> traits, String collectionId) {}
    private record StoredCollection(String name, String slug) {}
    private record CollectionRef(String slug, String candidateId) {}
    private record Event(AbstractTransferLog log, String token, String kind, CollectionRef collection) {
        String slug() {
            return collection.slug();
        }

        String storedSlug(Map<String, String> storedSlugs) {
            return collection.candidateId() == null ? slug() : storedSlugs.get(collection.candidateId());
        }
    }
    private record TokenEvent(String token, String kind) {}
    private record Batch(List<Event> events, List<ObjektCatalog> collections, List<AbstractTransferLog> deferred) {}
    private record PendingMint(String token, AbstractTransferLog log, int attempts) {}
    private record Commit(boolean reloadCatalog, boolean newMints) {}
}
