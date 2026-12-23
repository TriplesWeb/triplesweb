package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.net.http.HttpRequest;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Component
public class CosmoPublicApi {
    public static class Unavailable extends IllegalStateException {
        public Unavailable() { this("지금 COSMO 정보를 확인할 수 없습니다."); }
        public Unavailable(String message) { super(message); }

        static Unavailable nickname() {
            return new Unavailable("지금은 새 닉네임을 확인할 수 없습니다. 지갑 주소로 검색해 주세요.");
        }
    }

    private final MetadataHttpGate gate;
    private final String baseUrl;
    private final boolean enabled;
    private final Map<String, CompletableFuture<JsonNode>> inFlight = new ConcurrentHashMap<>();
    private final Map<String, JsonNode> metadata = new LinkedHashMap<>(16, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, JsonNode> eldest) {
            return size() > 5000;
        }
    };

    @Autowired
    public CosmoPublicApi(ObjectMapper mapper,
                          @Value("${cosmo.public-api.base-url:https://api.cosmo.fans}") String baseUrl,
                          @Value("${cosmo.public-api.enabled:false}") boolean enabled,
                          @Value("${cosmo.public-api.min-interval-ms:250}") long intervalMs) {
        this(mapper, baseUrl, enabled, intervalMs, Clock.systemUTC());
    }

    CosmoPublicApi(ObjectMapper mapper, String baseUrl, boolean enabled, long intervalMs, Clock clock) {
        this.gate = new MetadataHttpGate("COSMO", mapper, enabled, intervalMs, clock);
        this.baseUrl = baseUrl;
        this.enabled = enabled;
    }

    boolean enabled() {
        return enabled;
    }

    JsonNode cachedTokenMetadata(String id) {
        synchronized (metadata) {
            JsonNode cached = metadata.get(id);
            return cached == null ? null : cached.deepCopy();
        }
    }

    public JsonNode tokenMetadata(String id) {
        if (!enabled) throw new Unavailable();
        JsonNode cached = cachedTokenMetadata(id);
        if (cached != null) return cached;
        var result = new CompletableFuture<JsonNode>();
        var existing = inFlight.putIfAbsent(id, result);
        if (existing != null) {
            JsonNode shared = await(existing);
            return shared == null ? null : shared.deepCopy();
        }
        try {
            JsonNode value = cachedTokenMetadata(id);
            if (value == null) value = get("/bff/v3/objekts/nft-metadata/{id}", id);
            // Incomplete responses can change while a new mint propagates.
            if (value != null && value.path("attributes").isArray() && !value.path("attributes").isEmpty()
                    && !value.path("name").asText().isBlank()) {
                synchronized (metadata) {
                    metadata.put(id, value.deepCopy());
                }
            }
            result.complete(value);
            return value;
        } catch (RuntimeException ex) {
            result.completeExceptionally(ex);
            throw ex;
        } finally {
            inFlight.remove(id, result);
        }
    }

    void discardTokenMetadata(String id) {
        synchronized (metadata) {
            metadata.remove(id);
        }
    }

    public JsonNode userByNickname(String nickname) {
        if (!enabled) {
            throw Unavailable.nickname();
        }
        return get("/bff/v3/users/by-nickname/{nickname}", nickname);
    }

    private JsonNode get(String path, String parameter) {
        URI uri = UriComponentsBuilder.fromUriString(baseUrl).path(path).encode()
                .buildAndExpand(parameter).toUri();
        return gate.execute(HttpRequest.newBuilder(uri).header("User-Agent", "triplesweb/1.0").build());
    }

    private static <T> T await(CompletableFuture<T> future) {
        try {
            return future.get(1500, TimeUnit.MILLISECONDS);
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof RuntimeException failure) throw failure;
            throw new Unavailable();
        } catch (TimeoutException ex) {
            throw new Unavailable();
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new Unavailable();
        }
    }

}
