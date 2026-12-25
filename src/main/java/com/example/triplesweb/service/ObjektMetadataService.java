package com.example.triplesweb.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.http.HttpRequest;
import java.time.Clock;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.LongSupplier;

@Service
public class ObjektMetadataService {
    private static final Logger log = LoggerFactory.getLogger(ObjektMetadataService.class);
    static final Duration BACKGROUND_WAIT = Duration.ofSeconds(10);
    static final Duration SCREEN_SINGLE_WAIT = Duration.ofSeconds(3);
    static final Duration SCREEN_BATCH_WAIT = Duration.ofSeconds(5);

    private final CosmoPublicApi cosmo;
    private final ObjectMapper mapper;
    private final MetadataHttpGate gate;
    private final String key;
    private final String baseUrl;
    private final String contract;
    private final ReentrantLock loadLock = new ReentrantLock(true);
    private final Map<String, JsonNode> cache = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, JsonNode> eldest) {
            return size() > 5000;
        }
    };

    @Autowired
    public ObjektMetadataService(CosmoPublicApi cosmo, ObjectMapper mapper,
            @Value("${objekt.metadata.alchemy-api-key:}") String key,
            @Value("${objekt.metadata.alchemy-base-url:https://base-mainnet.g.alchemy.com/nft/v3}") String baseUrl,
            @Value("${objekt.mints.contract:0xfff1b07ea8439d571c35dd36e942c66e3f63f56c}") String contract) {
        this(cosmo, mapper, key, baseUrl, contract, 250);
    }

    ObjektMetadataService(CosmoPublicApi cosmo, ObjectMapper mapper, String key,
                          String baseUrl, String contract, long intervalMs) {
        this(cosmo, mapper, key, baseUrl, contract, intervalMs, System::nanoTime);
    }

    ObjektMetadataService(CosmoPublicApi cosmo, ObjectMapper mapper, String key,
                          String baseUrl, String contract, long intervalMs, LongSupplier batchNanoTime) {
        this.cosmo = cosmo;
        this.mapper = mapper;
        this.key = key.strip();
        this.baseUrl = baseUrl;
        this.contract = contract;
        this.gate = new MetadataHttpGate("Alchemy", mapper, alchemyEnabled(), intervalMs, Clock.systemUTC(),
                true, batchNanoTime);
    }

    @PostConstruct
    void announceSource() {
        if (!alchemyEnabled()) {
            if (cosmo.enabled()) {
                log.info("Alchemy key is unset. Using the COSMO public API for Objekt metadata.");
            } else {
                log.warn("ALCHEMY_API_KEY가 없어 새 오브젝트 종류를 확인할 수 없습니다");
            }
        }
    }

    boolean alchemyEnabled() {
        return !key.isEmpty();
    }

    JsonNode cached(String id) {
        if (!alchemyEnabled()) return cosmo.cachedTokenMetadata(id);
        synchronized (cache) {
            JsonNode value = cache.get(id);
            return value == null ? null : value.deepCopy();
        }
    }

    void discard(String id) {
        if (!alchemyEnabled()) {
            cosmo.discardTokenMetadata(id);
            return;
        }
        synchronized (cache) {
            cache.remove(id);
        }
    }

    JsonNode fetch(String id) {
        return fetch(id, SCREEN_SINGLE_WAIT);
    }

    JsonNode fetchCollected(String id) {
        return fetch(id, BACKGROUND_WAIT);
    }

    private JsonNode fetch(String id, Duration timeout) {
        if (!alchemyEnabled()) return cosmo.tokenMetadata(id);
        JsonNode found = cached(id);
        if (found != null) return found;
        long deadline = MetadataHttpGate.deadline(timeout);
        acquireLoadLock(deadline, false);
        try {
            found = cached(id);
            return found == null ? fetchSingle(id, timeout, deadline, false) : found;
        } finally {
            loadLock.unlock();
        }
    }

    private JsonNode fetchSingle(String id, Duration timeout, long deadline, boolean shortenedBudget) {
        URI uri = UriComponentsBuilder.fromUriString(baseUrl).path("/getNFTMetadata")
                .queryParam("contractAddress", contract).queryParam("tokenId", id)
                .queryParam("refreshCache", false).build().encode().toUri();
        JsonNode result = gate.execute(request(uri).GET().build(), timeout, deadline, shortenedBudget);
        return remember(id, result);
    }

    Map<String, JsonNode> fetchBatch(List<String> ids) {
        return fetchBatch(ids, SCREEN_BATCH_WAIT, SCREEN_BATCH_WAIT);
    }

    Map<String, JsonNode> fetchCollectedBatch(List<String> ids) {
        return fetchBatch(ids, BACKGROUND_WAIT, BACKGROUND_WAIT);
    }

    Map<String, JsonNode> fetchCollectedBatch(List<String> ids, Duration budget) {
        Duration wait = budget.compareTo(BACKGROUND_WAIT) < 0 ? budget : BACKGROUND_WAIT;
        return fetchBatch(ids, BACKGROUND_WAIT, wait);
    }

    Map<String, JsonNode> fetchBatch(List<String> ids, Duration timeout, Duration wait) {
        if (!alchemyEnabled() || ids.size() > 100) throw new IllegalArgumentException("Invalid Alchemy batch");
        boolean shortened = wait.compareTo(timeout) < 0;
        long deadline = MetadataHttpGate.deadline(wait);
        for (;;) {
            long delay;
            acquireLoadLock(deadline, shortened);
            try {
                Map<String, JsonNode> result = new LinkedHashMap<>();
                List<String> missing = ids.stream().distinct().filter(id -> {
                    JsonNode value = cached(id);
                    if (value == null) return true;
                    result.put(id, value);
                    return false;
                }).toList();
                if (missing.size() <= 5) {
                    for (String id : missing) result.put(id, fetchSingle(id, timeout, deadline, shortened));
                    return result;
                }
                delay = gate.batchDelayNanos();
                if (delay == 0) return loadBatch(missing, result, timeout, deadline, shortened);
                if (deadline - System.nanoTime() - delay < MetadataHttpGate.minSendNanos(timeout)) {
                    throw shortened ? new MetadataHttpGate.BudgetExceeded() : new CosmoPublicApi.Unavailable();
                }
            } finally {
                loadLock.unlock();
            }
            // Release the load lock while pacing so a screen lookup can run, and re-acquire with tryLock(deadline).
            try {
                TimeUnit.NANOSECONDS.sleep(delay);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new CosmoPublicApi.Unavailable();
            }
        }
    }

    private void acquireLoadLock(long deadline, boolean shortened) {
        try {
            long wait = deadline - System.nanoTime();
            if (wait <= 0 || !loadLock.tryLock(wait, TimeUnit.NANOSECONDS)) {
                throw shortened ? new MetadataHttpGate.BudgetExceeded() : new CosmoPublicApi.Unavailable();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new CosmoPublicApi.Unavailable();
        }
    }

    private Map<String, JsonNode> loadBatch(List<String> missing, Map<String, JsonNode> result,
                                           Duration timeout, long deadline, boolean shortenedBudget) {
        var tokens = missing.stream().map(id -> Map.of("contractAddress", contract, "tokenId", id)).toList();
        String body;
        try {
            body = mapper.writeValueAsString(Map.of("tokens", tokens, "refreshCache", false));
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Alchemy NFT 요청을 만들 수 없습니다.");
        }
        URI uri = UriComponentsBuilder.fromUriString(baseUrl).path("/getNFTMetadataBatch").build().toUri();
        JsonNode response = gate.executeBatch(request(uri).header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body)).build(), timeout, deadline, shortenedBudget);
        if (response == null) return result;
        Set<String> requested = Set.copyOf(missing);
        for (JsonNode nft : response.path("nfts")) {
            String id = nft.path("tokenId").asText();
            if (requested.contains(id)) result.put(id, remember(id, nft));
        }
        return result;
    }

    private HttpRequest.Builder request(URI uri) {
        try {
            return HttpRequest.newBuilder(uri).header("Authorization", "Bearer " + key)
                    .header("User-Agent", "triplesweb/1.0");
        } catch (IllegalArgumentException ex) {
            throw new CosmoPublicApi.Unavailable();
        }
    }

    private JsonNode remember(String id, JsonNode nft) {
        if (nft == null) return null;
        JsonNode raw = nft.path("raw");
        if (raw.hasNonNull("error")) return null;
        JsonNode value = raw.path("metadata");
        if (!value.path("attributes").isArray() || value.path("attributes").isEmpty()) return null;
        synchronized (cache) {
            cache.put(id, value.deepCopy());
        }
        return value;
    }
}
