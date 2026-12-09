package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CosmoUserCacheServiceTest {

    private HttpServer server;
    private JdbcTemplate jdbc;
    private CosmoTokenProvider tokens;
    private CosmoUserCacheService service;
    private final AtomicInteger searchCalls = new AtomicInteger();
    private final AtomicReference<String> lastQuery = new AtomicReference<>();
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private volatile boolean failFirstWith401;

    @BeforeEach
    void setup() throws Exception {
        var ds = new DriverManagerDataSource(
                "jdbc:h2:mem:usercache_" + System.nanoTime() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("""
                CREATE TABLE cosmo_user_cache (
                    address VARCHAR(42) NOT NULL PRIMARY KEY,
                    nickname VARCHAR(120) NOT NULL,
                    profile_image_url VARCHAR(500) NOT NULL DEFAULT '',
                    updated_at_ms BIGINT NOT NULL
                )
                """);

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/bff/v3/users/search", exchange -> {
            int call = searchCalls.incrementAndGet();
            lastQuery.set(exchange.getRequestURI().getQuery());
            lastAuth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            if (failFirstWith401 && call == 1) {
                exchange.sendResponseHeaders(401, 0);
                exchange.close();
                return;
            }
            String body = "{\"results\":[{\"nickname\":\"lunlun\",\"address\":\"0x74696b9117242f587645cdD5bad701A4d340f2Cf\",\"profileImageUrl\":\"https://example.com/p.png\"}]}";
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        tokens = mock(CosmoTokenProvider.class);
        when(tokens.isConfigured()).thenReturn(true);
        when(tokens.accessToken()).thenReturn("token-1");
        when(tokens.afterUnauthorized("token-1")).thenReturn("token-2");
        var mapper = new ObjectMapper();
        when(tokens.decodeResponse(anyString(), eq(false))).thenAnswer(inv -> mapper.readTree(inv.getArgument(0, String.class)));

        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        service = new CosmoUserCacheService(jdbc, tokens, url);
    }

    @AfterEach
    void close() {
        server.stop(0);
    }

    @Test
    void searchesCosmoOfficialWithNicknameParamRetries401AndPersistsCache() {
        failFirstWith401 = true;
        var users = service.searchCosmoOfficial("lun", 8);
        assertThat(users).hasSize(1);
        assertThat(users.get(0).nickname()).isEqualTo("lunlun");
        assertThat(lastQuery.get()).contains("nickname=lun").contains("skip=0").contains("take=8");
        assertThat(lastAuth.get()).isEqualTo("Bearer token-2");
        assertThat(service.findNicknameByAddress("0x74696b9117242f587645CDD5bad701A4d340f2Cf")).contains("lunlun");
    }

    @Test
    void fallsBackToLocalCacheWhenTokensUnconfigured() {
        service.remember("0xaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "hayeonfan", "");
        when(tokens.isConfigured()).thenReturn(false);
        var users = service.searchCosmoOfficial("hay", 8);
        assertThat(users).extracting(CosmoUserCacheService.CachedUser::nickname).containsExactly("hayeonfan");
        assertThat(searchCalls.get()).isZero();
    }

    @Test
    void escapesLikeWildcardsAndBangInCachePrefixSearch() {
        service.remember("0x1111111111111111111111111111111111111111", "a%b_c!d", "");
        service.remember("0x2222222222222222222222222222222222222222", "axbyczd", "");
        service.remember("0x3333333333333333333333333333333333333333", "a%b!c", "");

        var exact = service.searchPrefixFromCache("a%b_c!d", 8);
        assertThat(exact).extracting(CosmoUserCacheService.CachedUser::nickname).containsExactly("a%b_c!d");

        var percent = service.searchPrefixFromCache("a%b", 8);
        assertThat(percent).extracting(CosmoUserCacheService.CachedUser::nickname)
                .containsExactlyInAnyOrder("a%b_c!d", "a%b!c");
    }
}
