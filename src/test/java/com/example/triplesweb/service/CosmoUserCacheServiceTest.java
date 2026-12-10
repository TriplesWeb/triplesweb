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
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CosmoUserCacheServiceTest {

    private HttpServer server;
    private JdbcTemplate jdbc;
    private CosmoTokenProvider tokens;
    private CosmoUserCacheService service;
    private String baseUrl;
    private final AtomicInteger searchCalls = new AtomicInteger();
    private final AtomicInteger profileCalls = new AtomicInteger();
    private final AtomicReference<String> lastQuery = new AtomicReference<>();
    private final AtomicReference<String> lastAuth = new AtomicReference<>();
    private final AtomicReference<Integer> profileStatus = new AtomicReference<>(200);
    private final AtomicReference<String> profileBody = new AtomicReference<>("");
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
        server.createContext("/profiles/", exchange -> {
            profileCalls.incrementAndGet();
            int status = profileStatus.get();
            byte[] bytes = profileBody.get().getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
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

        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        service = new CosmoUserCacheService(jdbc, tokens, baseUrl);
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

    @Test
    void findsNicknamesByAddressesInBatchIgnoringInvalidAndMissingEntries() {
        service.remember("0xaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "UserA", "");
        service.remember("0xbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "UserB", "");

        var resolved = service.findNicknamesByAddresses(List.of(
                "0xAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
                "0xbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",
                "0xcccccccccccccccccccccccccccccccccccccccc",
                "not-an-address"));
        assertThat(resolved).containsExactlyInAnyOrderEntriesOf(java.util.Map.of(
                "0xaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", "UserA",
                "0xbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "UserB"));
        assertThat(service.findNicknamesByAddresses(List.of())).isEmpty();
    }

    @Test
    void prioritizesObjektApiOverwritesExistingDbCacheAndSkipsWithinFreshCooldown() {
        String addr = "0x74696b9117242f587645cdd5bad701a4d340f2cf";
        service.remember(addr, "OldNick", "");
        profileStatus.set(200);
        profileBody.set("{\"address\":\"0x74696b9117242f587645cdD5bad701A4d340f2Cf\",\"nickname\":\"lunlun\"}");
        var fallbackService = new CosmoUserCacheService(jdbc, tokens, baseUrl, baseUrl, true);

        var first = fallbackService.resolveNicknamesByAddresses(List.of(addr));
        assertThat(first).containsExactlyInAnyOrderEntriesOf(java.util.Map.of(addr, "lunlun"));
        assertThat(profileCalls.get()).isEqualTo(1);
        assertThat(fallbackService.findNicknameByAddress(addr)).contains("lunlun");

        var second = fallbackService.resolveNicknamesByAddresses(List.of(addr));
        assertThat(second).containsExactlyInAnyOrderEntriesOf(java.util.Map.of(addr, "lunlun"));
        assertThat(profileCalls.get()).isEqualTo(1);
    }

    @Test
    void fallsBackToDbCacheOn502AndCachesFailuresInShortNegativeCache() {
        String addrWithDb = "0x3333333333333333333333333333333333333333";
        String addrNoDb = "0x5555555555555555555555555555555555555555";
        service.remember(addrWithDb, "CachedNick", "");
        var fallbackService = new CosmoUserCacheService(jdbc, tokens, baseUrl, baseUrl, true);

        profileStatus.set(502);
        profileBody.set("{\"error\":\"bad gateway\"}");
        assertThat(fallbackService.resolveNicknameByAddress(addrWithDb)).contains("CachedNick");
        assertThat(profileCalls.get()).isEqualTo(1);
        assertThat(fallbackService.resolveNicknameByAddress(addrWithDb)).contains("CachedNick");
        assertThat(profileCalls.get()).isEqualTo(1);

        profileStatus.set(404);
        profileBody.set("{\"error\":\"not found\"}");
        assertThat(fallbackService.resolveNicknameByAddress(addrNoDb)).isEmpty();
        assertThat(profileCalls.get()).isEqualTo(2);
        assertThat(fallbackService.resolveNicknameByAddress(addrNoDb)).isEmpty();
        assertThat(profileCalls.get()).isEqualTo(2);
    }
}
