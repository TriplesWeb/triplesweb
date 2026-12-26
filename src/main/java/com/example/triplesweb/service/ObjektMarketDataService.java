package com.example.triplesweb.service;

import com.example.triplesweb.infra.GzipRestClients;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigInteger;
import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.concurrent.ConcurrentHashMap;

/** Public collection index supplies serial -> token mapping; Base verifies current ownership. */
@Service
public class ObjektMarketDataService {
    @Value("${objekt.mints.chain-enabled:false}")
    private boolean chainMints;
    private final RestClient index;
    private final ObjektIndexClient historyIndex;
    private final CosmoPublicApi cosmo;
    private final ObjektMetadataService metadata;
    private final RestClient rpc;
    private final String contract;
    private final ObjektSerialSupplyService serialSupply;
    private final ObjektLiveSettings live;
    private final boolean legacyIndexEnabled;
    private ObjektTokenHistoryService tokenHistory;
    private volatile Map<String, Long> mintCounts = Map.of();
    private volatile String mintsSignature = "0:0";
    private volatile long mintsRefreshedAt;
    private final ConcurrentHashMap<String, NicknameCache> nicknames = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, ParsedSerial> parsedSerials = new ConcurrentHashMap<>();

    @Autowired
    public ObjektMarketDataService(
            @Value("${objekt.api.base-url:https://objekt.top/api/v1}") String indexUrl,
            CosmoPublicApi cosmo, ObjektMetadataService metadata,
            @Value("${objekt.mints.rpc-url:https://base-rpc.publicnode.com}") String rpcUrl,
            @Value("${objekt.mints.contract:0xfff1b07ea8439d571c35dd36e942c66e3f63f56c}") String contract,
            ObjektIndexClient historyIndex, ObjektSerialSupplyService serialSupply, ObjektLiveSettings live,
            @Value("${objekt.legacy-index.enabled:false}") boolean legacyIndexEnabled) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(3));
        this.index = GzipRestClients.create(indexUrl, Duration.ofSeconds(2), Duration.ofSeconds(5));
        this.cosmo = cosmo;
        this.metadata = metadata;
        this.rpc = RestClient.builder().baseUrl(rpcUrl).requestFactory(factory).build();
        this.contract = contract;
        this.historyIndex = historyIndex;
        this.serialSupply = serialSupply;
        this.live = live;
        this.legacyIndexEnabled = legacyIndexEnabled;
    }

    ObjektMarketDataService(String indexUrl, String cosmoUrl, String rpcUrl, String contract) {
        this(indexUrl, cosmoUrl, rpcUrl, contract, true);
    }

    ObjektMarketDataService(String indexUrl, String cosmoUrl, String rpcUrl, String contract,
            boolean legacyIndexEnabled) {
        this(indexUrl, new CosmoPublicApi(new com.fasterxml.jackson.databind.ObjectMapper(), cosmoUrl, true, 0),
                rpcUrl, contract, new ObjektIndexClient(indexUrl),
                new ObjektSerialSupplyService(indexUrl), null, legacyIndexEnabled);
    }

    ObjektMarketDataService(String indexUrl, CosmoPublicApi cosmo, String rpcUrl, String contract,
                           ObjektIndexClient index, ObjektSerialSupplyService serialSupply,
                           ObjektLiveSettings live, boolean legacyIndexEnabled) {
        this(indexUrl, cosmo, new ObjektMetadataService(cosmo, new com.fasterxml.jackson.databind.ObjectMapper(),
                "", "", contract), rpcUrl, contract, index, serialSupply, live, legacyIndexEnabled);
    }

    @Autowired(required = false)
    void setTokenHistory(ObjektTokenHistoryService tokenHistory) {
        this.tokenHistory = tokenHistory;
    }

    public boolean usesChainMints() {
        return chainMints;
    }

    public String mintsSignature() {
        return mintsSignature;
    }

    public long mintsRefreshedAt() {
        return mintsRefreshedAt;
    }

    // One bulk request, never one request per card or an on-demand whole-chain scan.

    @Scheduled(fixedDelayString = "${objekt.live.tick-ms:15000}", initialDelayString = "${objekt.mints.initial-delay-ms:1000}")
    void refreshMintCountsIfDue() {
        if (live != null && !live.due(mintsRefreshedAt)) return;
        refreshMintCounts();
    }

    public void refreshMintCounts() {
        // 운영 검증 후 삭제 예정: objekt.legacy-index.enabled=false 기본값에서는 레거시 objekt.top 호출을 차단한다.
        if (chainMints || !legacyIndexEnabled) return;
        try {
            installMintCounts(fetchExternalMintCounts());
        } catch (RuntimeException ignored) {
            // Preserve the last complete snapshot; unknown values must not become zero.
        }
    }

    Map<String, Long> fetchExternalMintCounts() {
        // 운영 검증 후 삭제 예정: objekt.legacy-index.enabled=false 기본값에서는 레거시 objekt.top 호출을 차단한다.
        if (!legacyIndexEnabled) {
            return Map.of();
        }
        JsonNode rows = index.get().uri("/collections/rarity").retrieve().body(JsonNode.class);
        if (rows == null || !rows.isArray() || rows.isEmpty()) {
            throw new IllegalStateException("발행량 응답이 비어 있습니다.");
        }
        Map<String, Long> counts = new LinkedHashMap<>();
        for (JsonNode row : rows) {
            String slug = row.path("slug").asText();
            JsonNode count = row.path("count");
            if (slug.isBlank() || !count.isIntegralNumber() || !count.canConvertToLong()
                    || count.asLong() < 0 || counts.putIfAbsent(slug, count.asLong()) != null) {
                throw new IllegalStateException("발행량 응답에 잘못된 컬렉션이 있습니다.");
            }
        }
        return counts;
    }

    void installMintCounts(Map<String, Long> counts) {
        mintCounts = Map.copyOf(counts);
        mintsSignature = signature(counts);
        mintsRefreshedAt = System.currentTimeMillis();
    }

    static String signature(Map<String, Long> counts) {
        int hash = counts.size();
        for (Map.Entry<String, Long> entry : counts.entrySet()) {
            hash = 31 * hash + entry.getKey().hashCode();
            hash = 31 * hash + Long.hashCode(entry.getValue() == null ? 0L : entry.getValue());
        }
        return counts.size() + ":" + Integer.toHexString(hash);
    }

    public List<Map<String, Object>> withMintCounts(List<Map<String, Object>> items) {
        Map<String, Long> snapshot = mintCounts;
        return items.stream().map(item -> applyMint(item, snapshot)).toList();
    }

    /** Mint lookup without copying the full catalog — used by sort comparators. */
    public Long mintCount(String slug) {
        if (slug == null || slug.isBlank()) return null;
        return mintCounts.get(slug);
    }

    public Long mintCount(Map<String, Object> item) {
        if (item == null) return null;
        Long count = mintCount(text(item, "slug"));
        return count != null ? count : mintCount(text(item, "id"));
    }

    private static Map<String, Object> applyMint(Map<String, Object> item, Map<String, Long> snapshot) {
        Map<String, Object> copy = new LinkedHashMap<>(item);
        Long count = lookupMint(item, snapshot);
        if (count != null) {
            copy.put("mintCount", count);
            copy.put("mintCountKnown", true);
        }
        return copy;
    }

    private static Long lookupMint(Map<String, Object> item, Map<String, Long> snapshot) {
        String slug = text(item, "slug");
        if (!slug.isBlank() && snapshot.containsKey(slug)) return snapshot.get(slug);
        String id = text(item, "id");
        if (!id.isBlank() && snapshot.containsKey(id)) return snapshot.get(id);
        return null;
    }

    private static String text(Map<String, Object> item, String key) {
        Object value = item.get(key);
        if (value == null) return "";
        String text = value.toString().trim();
        return "null".equalsIgnoreCase(text) ? "" : text;
    }

    public List<Map<String,Object>> withIssuedSupply(List<Map<String,Object>> items) { return serialSupply.decorate(items); }
    public Map<String,Object> issuedSupply(Map<String,Object> item,int offset,int limit) {
        if (chainMints) {
            Long count = mintCount(item);
            return count == null ? Map.of("status", "unavailable")
                    : Map.of("status", "available", "count", count);
        }
        if (!legacyIndexEnabled) {
            // 운영 검증 후 삭제 예정: 레거시 objekt.top serialSupply.view 호출 격리
            return Map.of("status", "unavailable");
        }
        return serialSupply.view(String.valueOf(item.getOrDefault("slug","")),offset,limit);
    }

    boolean alchemyEnabled() {
        return metadata.alchemyEnabled();
    }

    Map<String, JsonNode> fetchTokenMetadataBatch(List<String> tokens) {
        return metadata.fetchCollectedBatch(tokens);
    }

    Map<String, JsonNode> fetchTokenMetadataBatch(List<String> tokens, Duration budget) {
        return metadata.fetchCollectedBatch(tokens, budget);
    }

    JsonNode cachedTokenMetadata(String token) {
        return metadata.cached(token);
    }

    void discardTokenMetadata(String token) {
        metadata.discard(token);
    }

    JsonNode fetchTokenMetadata(String token) {
        return requireMetadata(this.metadata.fetch(token));
    }

    JsonNode fetchCollectedTokenMetadata(String token) {
        return requireMetadata(this.metadata.fetchCollected(token));
    }

    private static JsonNode requireMetadata(JsonNode metadata) {
        if (metadata == null) throw new IllegalStateException("메타데이터가 없습니다.");
        return metadata;
    }

    public Map<String, Object> owner(Map<String, Object> collection, long serial) {
        if (serial < 1) throw new IllegalArgumentException("시리얼은 1 이상의 정수로 입력해 주세요.");
        String slug = String.valueOf(collection.get("slug"));
        String token;
        JsonNode indexed = null;
        if (tokenHistory != null) {
            var resolved = tokenHistory.resolveSerial(slug, serial);
            if (resolved.isEmpty()) return Map.of("status", "not_found");
            token = Long.toString(resolved.get().tokenId());
        } else if (!legacyIndexEnabled) {
            // 운영 검증 후 삭제 예정: 레거시 objekt.top historyIndex 폴백 격리
            return Map.of("status", "not_found");
        } else {
            indexed = historyIndex.serialHistory(slug, serial);
            if (indexed == null) return Map.of("status", "not_found");
            if (indexed.path("hide").asBoolean()) return Map.of("status", "hidden");
            token = indexed.path("tokenId").asText();
            if (token.isBlank()) return Map.of("status", "not_found");
        }
        if (!token.matches("[0-9]{1,78}")) throw new IllegalStateException("잘못된 토큰 응답입니다.");

        if (indexed != null) {
            // COSMO metadata names now contain token ID, not collection serial. Never infer one from the other.
            JsonNode metadata = fetchTokenMetadata(token);
            Map<String, String> traits = new LinkedHashMap<>();
            for (JsonNode trait : metadata.path("attributes")) {
                traits.put(trait.path("trait_type").asText(), trait.path("value").asText());
            }
            for (var pair : Map.of("Member", "member", "Season", "season", "Collection", "collectionNo").entrySet()) {
                if (!String.valueOf(collection.get(pair.getValue())).equalsIgnoreCase(traits.getOrDefault(pair.getKey(), "")))
                    throw new IllegalStateException("컬렉션과 토큰의 메타데이터가 일치하지 않습니다.");
            }
        }
        String hex = new BigInteger(token).toString(16);
        if (hex.length() > 64) throw new IllegalStateException("잘못된 토큰 번호입니다.");
        JsonNode chain = rpc.post().body(Map.of("jsonrpc", "2.0", "id", 1, "method", "eth_call",
                "params", List.of(Map.of("to", contract, "data", "0x6352211e" + "0".repeat(64 - hex.length()) + hex), "latest")))
                .retrieve().body(JsonNode.class);
        String result = chain == null ? "" : chain.path("result").asText();
        if (chain == null || chain.has("error") || !result.matches("0x0{24}[0-9a-fA-F]{40}"))
            throw new IllegalStateException("Base 소유자 검증에 실패했습니다.");
        String address = "0x" + result.substring(26).toLowerCase(java.util.Locale.ROOT);
        if (address.equals("0x" + "0".repeat(40))) return Map.of("status", "burned");

        List<String> candidates = new ArrayList<>();
        if (indexed != null) {
            for (JsonNode transfer : indexed.path("transfers")) {
                if (address.equalsIgnoreCase(transfer.path("to").asText()) && !transfer.path("nickname").isNull()) {
                    candidates.add(transfer.path("nickname").asText(""));
                }
            }
        }
        String nickname = resolveNickname(address, candidates);
        return Map.of("status", "found", "serial", serial, "tokenId", token, "address", address,
                "nickname", nickname, "verifiedAt", Instant.now().toString(),
                "explorerUrl", "https://basescan.org/token/" + contract + "?a=" + token);
    }

    /** Indexed history is independent of live RPC health and is labelled as historical. */
    public Map<String, Object> transfers(Map<String, Object> collection, long serial, int page) {
        return serialLookup(collection, serial, page);
    }

    /** Latest recipient and history come from the same index snapshot, without depending on RPC health. */
    public Map<String, Object> serialLookup(Map<String, Object> collection, long serial, int page) {
        if (serial < 1 || page < 0) throw new IllegalArgumentException("시리얼과 페이지를 확인해 주세요.");
        String slug = String.valueOf(collection.get("slug"));
        if (tokenHistory != null) {
            long ttlMs = live != null ? live.historyTtlMs()
                    : (ObjektLiveSettings.dropWindow(null) ? 60_000L : 120_000L);
            return tokenHistory.lookupSerialHistory(slug, serial, page, ttlMs);
        }
        if (!legacyIndexEnabled) {
            // 운영 검증 후 삭제 예정: 레거시 objekt.top historyIndex 폴백 격리
            return Map.of("status", "not_found");
        }
        String cacheKey = slug + ":" + serial;
        long now = System.nanoTime();
        parsedSerials.entrySet().removeIf(entry -> now - entry.getValue().expiresAtNanos() >= 0);
        ParsedSerial cached = parsedSerials.get(cacheKey);
        if (cached != null) return pageOf(cached, serial, page);
        JsonNode indexed = historyIndex.serialHistory(slug, serial);
        if (indexed == null) return Map.of("status", "not_found");
        if (indexed.path("hide").asBoolean()) return Map.of("status", "hidden");
        ParsedSerial parsed = parseHistory(indexed);
        if (parsedSerials.size() >= 256) {
            parsedSerials.keySet().stream().findFirst().ifPresent(parsedSerials::remove);
        }
        parsedSerials.put(cacheKey, parsed);
        return pageOf(parsed, serial, page);
    }

    private ParsedSerial parseHistory(JsonNode indexed) {
        JsonNode rows = indexed.path("transfers");
        if (rows.size() > 10000) throw new IllegalStateException("전송 내역이 너무 큽니다.");
        List<Map<String, Object>> history = new ArrayList<>();
        List<JsonNode> ordered = new ArrayList<>();
        for (JsonNode row : rows) {
            String timestamp = row.path("timestamp").asText("");
            try { timestamp = Instant.parse(timestamp).toString(); }
            catch (RuntimeException e) { throw new IllegalStateException("전송 일시를 확인하지 못했습니다."); }
            String nickname = row.path("nickname").asText("");
            if (nickname.length() > 100) throw new IllegalStateException("전송 계정 응답이 올바르지 않습니다.");
            history.add(Map.of("timestamp", timestamp, "nickname", nickname));
            ordered.add(row);
        }
        history.sort(java.util.Comparator.comparing(row -> Instant.parse((String) row.get("timestamp")),
                java.util.Comparator.reverseOrder()));
        ordered.sort(java.util.Comparator.comparing((JsonNode row) -> Instant.parse(row.path("timestamp").asText())).reversed());
        Map<String, Object> latestOwner = new LinkedHashMap<>();
        latestOwner.put("status", "unknown");
        latestOwner.put("basis", "latest_transfer");
        if (!ordered.isEmpty()) {
            JsonNode latest = ordered.get(0);
            String address = latest.path("to").asText("");
            boolean ambiguous = ordered.stream().skip(1).anyMatch(row ->
                    Instant.parse(row.path("timestamp").asText()).equals(Instant.parse(latest.path("timestamp").asText()))
                            && !address.equalsIgnoreCase(row.path("to").asText("")));
            if (!ambiguous && address.matches("0x[0-9a-fA-F]{40}")) {
                boolean burned = address.equalsIgnoreCase("0x" + "0".repeat(40));
                latestOwner.put("status", burned ? "burned" : "indexed");
                latestOwner.put("nickname", latest.path("nickname").asText(""));
                latestOwner.put("timestamp", Instant.parse(latest.path("timestamp").asText()).toString());
                String name = latest.path("nickname").asText("");
                if (!burned && !name.isBlank()) latestOwner.put("profileUrl", "/cosmo/profiles/" + java.net.URLEncoder.encode(name, java.nio.charset.StandardCharsets.UTF_8).replace("+", "%20"));
            }
        }
        long ttlMs = live != null ? live.historyTtlMs()
                : (ObjektLiveSettings.dropWindow(null) ? 60_000L : 120_000L);
        return new ParsedSerial(Map.copyOf(latestOwner), List.copyOf(history),
                System.nanoTime() + Duration.ofMillis(ttlMs).toNanos());
    }

    private static Map<String, Object> pageOf(ParsedSerial parsed, long serial, int page) {
        List<Map<String, Object>> history = parsed.history();
        int pages = Math.max(1, (history.size() + 19) / 20);
        int safePage = Math.min(page, pages - 1), from = safePage * 20;
        return Map.of("status", "available", "serial", serial, "source", "objekt.top",
                "page", safePage, "total", history.size(), "hasNext", safePage + 1 < pages,
                "owner", parsed.owner(), "transfers", List.copyOf(history.subList(from, Math.min(from + 20, history.size()))));
    }

    private String resolveNickname(String address, List<String> candidates) {
        long now = Instant.now().getEpochSecond();
        nicknames.entrySet().removeIf(entry -> entry.getValue().expiresAt <= now);
        NicknameCache cached = nicknames.get(address);
        if (cached != null) return cached.nickname;
        if (tokenHistory != null) {
            try {
                var known = tokenHistory.findCachedNickname(address);
                if (known.isPresent() && (cosmo == null || !cosmo.enabled() || tokenHistory.findFreshNickname(address).isPresent())) {
                    return known.get();
                }
                known.ifPresent(candidates::add);
            } catch (RuntimeException ignored) {
                // DB 오류나 닉네임 조회 실패가 Base에서 확인한 소유자 조회를 실패시키지 않는다.
            }
        } else if (legacyIndexEnabled) {
            // 운영 검증 후 삭제 예정: 레거시 objekt.top 프로필 조회 격리
            try {
                JsonNode profile = index.get().uri("/profiles/{address}", address).retrieve().body(JsonNode.class);
                if (profile != null && address.equalsIgnoreCase(profile.path("address").asText()))
                    candidates.add(0, profile.path("nickname").asText(""));
            } catch (RuntimeException ignored) {
                // A public history candidate may still resolve when the profile service is unavailable.
            }
        }
        for (String candidate : candidates.stream().filter(s -> !s.isBlank()).distinct().limit(3).toList()) {
            try {
                JsonNode account = cosmo.userByNickname(candidate);
                if (account != null && address.equalsIgnoreCase(account.path("address").asText())) {
                    String nickname = account.path("nickname").asText(candidate);
                    nicknames.put(address, new NicknameCache(nickname, now + 300));
                    if (tokenHistory != null) tokenHistory.rememberUser(address, nickname);
                    return nickname;
                }
            } catch (RuntimeException ignored) {
                // A missing/renamed candidate must not hide a verified wallet or become a guessed username.
            }
        }
        return "";
    }

    private record NicknameCache(String nickname, long expiresAt) {}
    private record ParsedSerial(Map<String, Object> owner, List<Map<String, Object>> history, long expiresAtNanos) {}
}

