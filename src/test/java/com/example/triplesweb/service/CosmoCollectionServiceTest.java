package com.example.triplesweb.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;

class CosmoCollectionServiceTest {
    @Test void keepsOnlyTokensStillHeldByTheWallet() {
        String wallet = "0xaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
        String other = "0xbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb";
        var logs = List.of(
                new AbstractTransferLog(10, 1, "0x1", 100, zero(), wallet, null),
                new AbstractTransferLog(11, 1, "0x2", 200, zero(), wallet, null),
                new AbstractTransferLog(12, 1, "0x3", 100, wallet, other, null),
                new AbstractTransferLog(13, 1, "0x4", 100, other, wallet, null)
        );
        assertThat(CosmoCollectionService.currentlyHeld(logs, wallet)).containsExactly(100L, 200L);
    }

    @Test
    @SuppressWarnings("unchecked")
    void usesBaseHoldingsAndUserCacheWithoutCallingObjektTop() throws Exception {
        AtomicInteger indexCalls = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            if (path.contains("by-nickname")) {
                byte[] bytes = "{\"nickname\":\"lunlun\",\"address\":\"0x74696b9117242f587645cdd5bad701a4d340f2cf\"}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, bytes.length);
                exchange.getResponseBody().write(bytes);
            } else {
                indexCalls.incrementAndGet();
                exchange.sendResponseHeaders(500, 0);
            }
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            var userCache = mock(CosmoUserCacheService.class);
            when(userCache.searchPrefixFromCache("lun", 8)).thenReturn(List.of(
                    new CosmoUserCacheService.CachedUser("0x74696b9117242f587645cdd5bad701a4d340f2cf", "lunlun", "")));
            when(userCache.resolveAccount("lunlun")).thenReturn(java.util.Optional.of(
                    new CosmoUserCacheService.CachedUser("0x74696b9117242f587645cdd5bad701a4d340f2cf", "lunlun", "")));
            var baseHoldings = mock(BaseWalletHoldingsService.class);
            when(baseHoldings.enabled()).thenReturn(true);
            when(baseHoldings.loadHoldings("0x74696b9117242f587645cdd5bad701a4d340f2cf")).thenReturn(List.of(Map.ofEntries(
                    Map.entry("collectionId", "Divine02 Kotone 103Z"),
                    Map.entry("cardTitle", "Kotone 103Z"),
                    Map.entry("member", "Kotone"),
                    Map.entry("season", "Divine02"),
                    Map.entry("seasonColor", "#B400FF"),
                    Map.entry("objektClass", "First"),
                    Map.entry("collectionNo", "103Z"),
                    Map.entry("artist", "triples"),
                    Map.entry("slug", "divine02-kotone-103z"),
                    Map.entry("thumbnailImage", "https://example.com/card.webp"),
                    Map.entry("hasImage", true),
                    Map.entry("hasSerial", true),
                    Map.entry("serial", "1"),
                    Map.entry("detailUrl", "/cosmo/objekts/divine02-kotone-103z"),
                    Map.entry("hasDetail", true)
            )));

            var service = new CosmoCollectionService(mock(ArtistSnapshotService.class), userCache, baseHoldings, url);
            try {
                assertThat(service.suggestNicknames("lun", 8)).containsExactly("lunlun");
                await().atMost(Duration.ofSeconds(5)).until(() -> {
                    var res = service.search("lunlun", 0);
                    return Boolean.FALSE.equals(res.get("loading")) && Integer.valueOf(1).equals(res.get("ownedCount"));
                });
                var result = service.search("lunlun", 0);
                assertThat((List<Map<String, Object>>) result.get("cards")).hasSize(1);
                assertThat(indexCalls.get()).isZero();
            } finally {
                service.close();
            }
        } finally {
            server.stop(0);
        }
    }

    private static String zero() {
        return "0x0000000000000000000000000000000000000000";
    }
}
