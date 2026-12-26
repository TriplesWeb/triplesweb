package com.example.triplesweb.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.*;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import static org.assertj.core.api.Assertions.*;

class ObjektTransferServiceTest {
    private HttpServer server;
    private ObjektTransferService service;
    private final String address = "0xaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa";
    private final AtomicReference<String> body = new AtomicReference<>("{\"results\":[]}");
    private final AtomicReference<String> query = new AtomicReference<>();
    private final AtomicInteger requests = new AtomicInteger();

    @BeforeEach void setup() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            String response;
            if (exchange.getRequestURI().getPath().contains("by-nickname"))
                response = "{\"address\":\"" + address + "\"}";
            else {
                query.set(exchange.getRequestURI().getRawQuery());
                response = body.get();
            }
            byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes); exchange.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        service = new ObjektTransferService(new ObjektIndexClient(base), org.mockito.Mockito.mock(ArtistSnapshotService.class),
                org.mockito.Mockito.mock(BaseObjektTransfers.class), testUsers(base), true);
    }
    static CosmoUserCacheService testUsers(String url) {
        var ds = new org.springframework.jdbc.datasource.DriverManagerDataSource(
                "jdbc:h2:mem:" + java.util.UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new org.springframework.jdbc.core.JdbcTemplate(ds);
        jdbc.execute("""
                CREATE TABLE cosmo_user_cache (
                    address VARCHAR(42) PRIMARY KEY, nickname VARCHAR(120),
                    profile_image_url VARCHAR(500), updated_at_ms BIGINT
                )
                """);
        var api = new CosmoPublicApi(new com.fasterxml.jackson.databind.ObjectMapper(), url, true, 0);
        return new CosmoUserCacheService(jdbc, api, CosmoUserCacheServiceTest.nicknames(url, false));
    }

    @AfterEach void close() { server.stop(0); }

    private String row(String from) {
        return "{\"transfer\":{\"from\":\"" + from + "\",\"to\":\"" + address
                + "\",\"timestamp\":\"2026-10-25T10:00:00Z\"},\"objekt\":{\"collectionId\":\"Cream02\",\"tokenId\":\"123\"},"
                + "\"nickname\":{\"from\":\"A\",\"to\":\"B\"}}";
    }
    @Test void readsOnePageWithoutLoadingHoldingsAndProjectsPublicFields() {
        body.set("{\"results\":[" + row("0xbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb") + "]}");
        var result = service.account("B", "", "");
        assertThat(requests.get()).isEqualTo(2);
        assertThat(result).containsEntry("status", "available").containsEntry("hasNext", false);
        assertThat(result.toString()).contains("받음", "Cream02").doesNotContain(address, "tokenId");
    }
    @Test void projectsCardPresentationFieldsAndRejectsUnsafeImages() {
        String enriched = row("0xbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb").replace("\"tokenId\":\"123\"",
                "\"tokenId\":\"123\",\"member\":\"SeoYeon\",\"season\":\"Cream02\",\"collectionNo\":\"101A\",\"class\":\"First\",\"serial\":42,\"thumbnailImage\":\"https://images.example/card.jpg\"");
        body.set("{\"results\":[" + enriched + "]}");
        var result = service.account("B", "", "");
        assertThat(result.toString()).contains("SeoYeon", "reportedSerial=42", "https://images.example/card.jpg").doesNotContain("tokenId");
        body.set("{\"results\":[" + enriched.replace("https://images.example/card.jpg", "javascript:alert(1)") + "]}");
        assertThat(service.account("B", "", "").toString()).doesNotContain("javascript:");
    }

    @Test void exposesExactNumberAliasesAndSearchTermsForEachRow() {
        String raw = row("0xbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb");
        body.set("{\"results\":[" + raw.replace("\"tokenId\":\"123\"", "\"member\":\"S1 x S20\"") + ","
                + raw.replace("\"tokenId\":\"123\"", "\"member\":\"S10 x S13\"") + ","
                + raw.replace("\"tokenId\":\"123\"", "\"member\":\"ChaeWon\"") + "]}");

        var result = service.account("B", "", "");
        var rows = (java.util.List<java.util.Map<String, Object>>) result.get("transfers");
        assertThat(rows.get(0)).containsEntry("member", "S1 x S20")
                .containsEntry("memberDisplay", "윤서연 × 박시온")
                .containsEntry("memberNumbers", java.util.List.of("s1", "s01", "s20"));
        assertThat(rows.get(1)).containsEntry("memberNumbers", java.util.List.of("s10", "s13"));
        assertThat(rows.get(2)).containsEntry("memberNumbers", java.util.List.of("s21"));
        assertThat(result.toString()).contains("s01", "seoyeon", "시온", "채원");
    }

    @Test void forwardsCursorWithoutFetchingOtherPages() {
        service.account("B", "2026-10-25T10:00:00Z", "opaque+id");
        assertThat(java.net.URLDecoder.decode(query.get(), StandardCharsets.UTF_8))
                .contains("cursor[timestamp]=2026-10-25T10:00:00Z", "cursor[id]=opaque+id");
        assertThat(requests.get()).isEqualTo(2);
    }
    @Test void rejectsInvalidInputBeforeNetworkRequests() {
        assertThatThrownBy(() -> service.account("B", "bad", "id")).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.account("B", "", "id")).isInstanceOf(IllegalArgumentException.class);
        assertThat(requests.get()).isZero();
    }
    @Test void respectsHiddenResponseWithoutPublishingRows() {
        body.set("{\"hide\":true,\"results\":[" + row(address) + "]}");
        assertThat(service.account("B", "", "")).containsOnly(entry("status", "hidden"));
    }
    @Test void reusesIdentityButChecksCurrentHistoryVisibilityOnEveryPage() {
        assertThat(service.account("lunlun", "", "")).containsEntry("status", "available");
        body.set("{\"hide\":true,\"results\":[]}");
        assertThat(service.account("lunlun", "2026-10-25T10:00:00Z", "next"))
                .containsOnly(entry("status", "hidden"));
        assertThat(requests.get()).isEqualTo(3);
    }

    @Test void rejectsBrokenOrRepeatingCursorInsteadOfLosingHistory() {
        body.set("{\"results\":[],\"nextCursor\":{\"timestamp\":\"2026-10-25T10:00:00Z\",\"id\":\"id\"}}");
        assertThatThrownBy(() -> service.account("B", "", "")).isInstanceOf(IllegalStateException.class);
    }

    @Test void legacyIndexDisabledSkipsObjektTopInBothBaseAndLegacyModes() {
        String baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        var baseTransfers = org.mockito.Mockito.mock(BaseObjektTransfers.class);
        org.mockito.Mockito.when(baseTransfers.account(address, "")).thenReturn(java.util.Map.of("status", "available", "source", "base"));
        var isolated = new ObjektTransferService(new ObjektIndexClient(baseUrl),
                org.mockito.Mockito.mock(ArtistSnapshotService.class), baseTransfers, testUsers(baseUrl), false);

        assertThat(isolated.account("B", "", "", true)).containsEntry("status", "available").containsEntry("source", "base");
        assertThat(isolated.account("B", "", "", false)).containsEntry("status", "unavailable");
        // Only 1 request to cosmo by-nickname (cached on second call), 0 requests to objekt.top
        assertThat(requests.get()).isEqualTo(1);
    }
}
