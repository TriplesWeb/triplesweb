package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(OutputCaptureExtension.class)
class ObjektMetadataServiceTest {
    @Test
    void batchesByTokenIdKeepsOriginalImageAndNeverFallsBackWithConfiguredKey(CapturedOutput output) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var mapper = new ObjectMapper();
        String key = "test-only-key";
        String contract = "0x" + "a".repeat(40);
        var calls = new AtomicInteger();
        var auth = new AtomicReference<String>();
        var request = new AtomicReference<String>();
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            var uri = exchange.getRequestURI();
            request.set(uri.toString());
            byte[] body;
            int status = 200;
            if (uri.getPath().endsWith("/getNFTMetadataBatch")) {
                var input = mapper.readTree(exchange.getRequestBody());
                if (input.path("tokens").size() != 6 || input.path("refreshCache").asBoolean(true)) {
                    exchange.sendResponseHeaders(400, -1);
                    exchange.close();
                    return;
                }
                var nfts = mapper.createArrayNode();
                for (int id = 6; id >= 1; id--) {
                    var nft = nfts.addObject().put("tokenId", Integer.toString(id));
                    if (id == 4) nft.set("raw", mapper.valueToTree(Map.of("error", "Not indexed")));
                    else nft.set("raw", mapper.valueToTree(Map.of("metadata", card(id))));
                    nft.set("image", mapper.valueToTree(Map.of("cachedUrl", "https://cache.example/card")));
                }
                body = mapper.writeValueAsBytes(Map.of("nfts", nfts));
            } else if (uri.getQuery().contains("tokenId=7")) {
                body = mapper.writeValueAsBytes(Map.of("raw", Map.of("metadata", card(7))));
            } else {
                status = 403;
                body = key.getBytes(StandardCharsets.UTF_8);
            }
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            var cosmo = mock(CosmoPublicApi.class);
            var service = new ObjektMetadataService(cosmo, mapper, key,
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/nft/v3", contract, 0);
            var results = service.fetchBatch(List.of("1", "2", "3", "4", "5", "6"));
            assertThat(results.get("1").path("name").asText()).isEqualTo("Card 1");
            assertThat(results.get("6").path("image").asText()).isEqualTo("https://origin.example/card-6");
            assertThat(results.get("4")).isNull();
            assertThat(service.fetch("2").path("name").asText()).isEqualTo("Card 2");
            assertThat(calls).hasValue(1);
            assertThat(service.fetch("7").path("name").asText()).isEqualTo("Card 7");
            assertThat(request.get()).contains("contractAddress=" + contract, "tokenId=7", "refreshCache=false")
                    .doesNotContain(key);
            assertThat(auth.get()).isEqualTo("Bearer " + key);
            assertThatThrownBy(() -> service.fetch("8")).isInstanceOf(CosmoPublicApi.Unavailable.class)
                    .hasMessageNotContaining(key);
            assertThatThrownBy(() -> service.fetch("9")).isInstanceOf(CosmoPublicApi.Unavailable.class)
                    .hasMessageNotContaining(key);
            assertThat(calls).hasValue(3);
            assertThat(output.getAll()).doesNotContain(key);
            verifyNoInteractions(cosmo);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void backgroundWaitAllowsSlowResponsesThatScreenTimeoutWouldDrop() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var mapper = new ObjectMapper();
        server.createContext("/", exchange -> {
            try {
                Thread.sleep(4000);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            byte[] body = mapper.writeValueAsBytes(Map.of("raw", Map.of("metadata", card(1))));
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            var service = new ObjektMetadataService(mock(CosmoPublicApi.class), mapper, "test-only-key",
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/nft/v3", "0x" + "a".repeat(40), 0);
            assertThatThrownBy(() -> service.fetch("1")).isInstanceOf(CosmoPublicApi.Unavailable.class);
            service.discard("1");
            assertThat(service.fetchCollected("1").path("name").asText()).isEqualTo("Card 1");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void screenWaitBehindBackgroundDoesNotTripTheCircuit() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var mapper = new ObjectMapper();
        var started = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var calls = new AtomicInteger();
        server.createContext("/", exchange -> {
            int current = calls.incrementAndGet();
            if (current == 1) {
                started.countDown();
                try {
                    release.await(30, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
            byte[] body = mapper.writeValueAsBytes(Map.of("raw", Map.of("metadata", card(current == 1 ? 1 : 2))));
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        var executor = java.util.concurrent.Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.start();
        try {
            var service = new ObjektMetadataService(mock(CosmoPublicApi.class), mapper, "test-only-key",
                    "http://127.0.0.1:" + server.getAddress().getPort() + "/nft/v3", "0x" + "a".repeat(40), 0);
            var background = CompletableFuture.supplyAsync(() -> service.fetchCollected("1"));
            assertThat(started.await(2, TimeUnit.SECONDS)).isTrue();
            assertThat(background.isDone()).isFalse();
            var screens = java.util.stream.IntStream.range(0, 5)
                    .mapToObj(i -> CompletableFuture.runAsync(() -> service.fetch("2")))
                    .toList();
            for (var screen : screens) {
                assertThatThrownBy(() -> screen.get(5, TimeUnit.SECONDS))
                        .hasCauseInstanceOf(CosmoPublicApi.Unavailable.class);
            }
            release.countDown();
            assertThat(background.get(5, TimeUnit.SECONDS).path("name").asText()).isEqualTo("Card 1");
            assertThat(service.fetch("2").path("name").asText()).isEqualTo("Card 2");
        } finally {
            release.countDown();
            server.stop(0);
            executor.shutdownNow();
        }
    }

    private static Map<String, Object> card(int id) {
        return Map.of("name", "Card " + id, "image", "https://origin.example/card-" + id,
                "attributes", List.of(Map.of("trait_type", "Artist", "value", "tripleS")));
    }
}
