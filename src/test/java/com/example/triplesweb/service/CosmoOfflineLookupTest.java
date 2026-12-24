package com.example.triplesweb.service;

import com.example.triplesweb.controller.ObjektTransferController;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.*;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class CosmoOfflineLookupTest {
    @Test
    void walletCollectionProfileAndTransferApiWorkWithPublicCosmoDisabled() throws Exception {
        var requests = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            requests.incrementAndGet();
            exchange.sendResponseHeaders(500, -1);
            exchange.close();
        });
        server.start();
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort();
            var cosmo = new CosmoPublicApi(new ObjectMapper(), url, false, 0);
            var jdbc = new JdbcTemplate(new DriverManagerDataSource(
                    "jdbc:h2:mem:offlinecosmo;MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", ""));
            jdbc.execute("""
                    CREATE TABLE cosmo_user_cache (
                        address VARCHAR(42) PRIMARY KEY, nickname VARCHAR(120),
                        profile_image_url VARCHAR(500), updated_at_ms BIGINT
                    )
                    """);
            var users = new CosmoUserCacheService(jdbc, cosmo, CosmoUserCacheServiceTest.nicknames(url, false));
            var holdings = mock(BaseWalletHoldingsService.class);
            var artists = mock(ArtistSnapshotService.class);
            String address = "0x1234" + "0".repeat(32) + "abcd";
            when(holdings.enabled()).thenReturn(true);
            when(holdings.loadHoldings(address)).thenReturn(List.of());
            var collections = new CosmoCollectionService(artists, users, holdings, url);
            try {
                var initial = collections.search(address, 0);
                assertThat(initial).containsEntry("nickname", "0x1234…abcd")
                        .containsEntry("profileUrl", "/cosmo/profiles/" + address);
                await().atMost(Duration.ofSeconds(3)).until(() -> Boolean.FALSE.equals(collections.search(address, 0).get("loading")));
                verify(holdings).loadHoldings(address);
                var catalog = mock(ObjektService.class);
                when(catalog.findCollections("triples")).thenReturn(List.of());
                assertThat(new CosmoProfileService(collections, catalog, artists).profile(address, ""))
                        .containsEntry("nicknameEncoded", address).containsEntry("uniqueCount", 0L);
                assertThatThrownBy(() -> collections.search("new-nickname", 0))
                        .isInstanceOf(CosmoPublicApi.Unavailable.class).hasMessageContaining("지갑 주소로 검색해 주세요");
                assertThatThrownBy(() -> collections.search("0x123", 0)).isInstanceOf(IllegalArgumentException.class);
                assertThat(collections.suggestNicknames("0x1234", 8)).isEmpty();

                users.remember(address, "KnownWallet", "");
                jdbc.update("UPDATE cosmo_user_cache SET updated_at_ms = 0");
                assertThat(users.resolveExactNickname("knownwallet").orElseThrow().address()).isEqualTo(address);
                var base = mock(BaseObjektTransfers.class);
                when(base.enabled()).thenReturn(true);
                when(base.account(address, "")).thenReturn(Map.of("status", "available", "transfers", List.of(), "hasNext", false));
                var transfers = new ObjektTransferService(new ObjektIndexClient(url), artists, base, users, false);
                var mvc = MockMvcBuilders.standaloneSetup(new ObjektTransferController(transfers)).build();
                mvc.perform(get("/api/cosmo/objekts/transfers").param("nickname", address))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.displayName").value("KnownWallet"));
                mvc.perform(get("/api/cosmo/objekts/transfers").param("nickname", "new-nickname").param("chain", "base"))
                        .andExpect(status().isServiceUnavailable())
                        .andExpect(jsonPath("$.message").value("지금은 새 닉네임을 확인할 수 없습니다. 지갑 주소로 검색해 주세요."));
                assertThat(new GravityService(new ObjectMapper()).fetchGravityList("tripleS")).hasSize(132);
                assertThat(requests).hasValue(0);
            } finally {
                collections.close();
            }
        } finally {
            server.stop(0);
        }
    }
}
