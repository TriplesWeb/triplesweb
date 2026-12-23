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
    private CosmoPublicApi api;
    private CosmoUserCacheService service;
    private String baseUrl;
    private final AtomicInteger profileCalls = new AtomicInteger();
    private final AtomicReference<Integer> profileStatus = new AtomicReference<>(200);
    private final AtomicReference<String> profileBody = new AtomicReference<>("");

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

        api = mock(CosmoPublicApi.class);
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        service = new CosmoUserCacheService(jdbc, api, baseUrl, false);
    }

    @AfterEach
    void close() {
        server.stop(0);
    }

    @Test
    void exactLookupUsesUniqueFreshCacheAndVerifiesStaleAndAmbiguousEntries() throws Exception {
        String address = "0x" + "a".repeat(40);
        String other = "0x" + "b".repeat(40);
        service.remember(address, "Known", "");
        assertThat(service.resolveExactNickname("kNoWn").orElseThrow().address()).isEqualTo(address);
        verifyNoInteractions(api);
        jdbc.update("UPDATE cosmo_user_cache SET updated_at_ms = 0");
        var profile = new ObjectMapper().readTree("""
                {"nickname":"Known","address":"%s"}
                """.formatted(address));
        when(api.userByNickname("known")).thenReturn(profile);
        assertThat(service.resolveExactNickname("known").orElseThrow().address()).isEqualTo(address);
        assertThat(service.findFreshNicknameByAddress(address)).contains("Known");
        verify(api).userByNickname("known");

        service.remember(other, "KNOWN", "");
        assertThat(service.resolveExactNickname("known").orElseThrow().address()).isEqualTo(address);
        verify(api, times(2)).userByNickname("known");

        when(api.userByNickname("known")).thenThrow(new CosmoPublicApi.Unavailable());
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> service.resolveExactNickname("known"))
                .isInstanceOf(CosmoPublicApi.Unavailable.class);
        jdbc.update("DELETE FROM cosmo_user_cache WHERE address = ?", other);
        jdbc.update("UPDATE cosmo_user_cache SET updated_at_ms = 0");
        assertThat(service.resolveExactNickname("known").orElseThrow().address()).isEqualTo(address);

        doReturn(null).when(api).userByNickname("known");
        assertThat(service.resolveExactNickname("known")).isEmpty();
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
        var fallbackService = new CosmoUserCacheService(jdbc, api, baseUrl, true);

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
        var fallbackService = new CosmoUserCacheService(jdbc, api, baseUrl, true);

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
