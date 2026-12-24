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
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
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
    private final List<String> searches = new CopyOnWriteArrayList<>();
    private volatile int searchStatus = 200;
    private volatile String searchBody = "{\"hasNext\":false,\"results\":[]}";
    private volatile long delayMs;

    static ObjektNicknameClient nicknames(String url, boolean enabled) {
        return new ObjektNicknameClient(new ObjectMapper(), url, enabled, 0);
    }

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
        server.setExecutor(java.util.concurrent.Executors.newCachedThreadPool(task -> {
            var thread = new Thread(task);
            thread.setDaemon(true);
            return thread;
        }));
        server.createContext("/", exchange -> {
            boolean search = exchange.getRequestURI().getPath().equals("/users/search");
            if (search) searches.add(exchange.getRequestURI().getRawQuery());
            else profileCalls.incrementAndGet();
            int status = search ? searchStatus : profileStatus.get();
            byte[] bytes = (search ? searchBody : profileBody.get()).getBytes(StandardCharsets.UTF_8);
            try { Thread.sleep(delayMs); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();

        api = mock(CosmoPublicApi.class);
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort();
        service = new CosmoUserCacheService(jdbc, api, nicknames(baseUrl, false));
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

        service.remember(address, "Known", "");
        service.remember(other, "KNOWN", "");
        assertThat(service.resolveExactNickname("known").orElseThrow().address()).isEqualTo(address);
        verify(api, times(2)).userByNickname("known");

        when(api.userByNickname("known")).thenThrow(new CosmoPublicApi.Unavailable());
        assertThatThrownBy(() -> service.resolveExactNickname("known"))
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
    void refreshesStaleNameOnceAndTrustsStoredNameForADay() {
        String addr = "0x74696b9117242f587645cdd5bad701a4d340f2cf";
        service.remember(addr, "OldNick", "");
        assertThat(withObjektTop().resolveNicknameByAddress(addr)).contains("OldNick");
        assertThat(profileCalls).hasValue(0);
        expire();
        profileStatus.set(200);
        profileBody.set("{\"address\":\"0x74696b9117242f587645cdD5bad701A4d340f2Cf\",\"nickname\":\"lunlun\"}");
        var fallbackService = withObjektTop();

        var first = fallbackService.resolveNicknamesByAddresses(List.of(addr));
        assertThat(first).containsExactlyInAnyOrderEntriesOf(java.util.Map.of(addr, "lunlun"));
        assertThat(profileCalls.get()).isEqualTo(1);
        assertThat(fallbackService.findNicknameByAddress(addr)).contains("lunlun");

        var second = withObjektTop().resolveNicknamesByAddresses(List.of(addr));
        assertThat(second).containsExactlyInAnyOrderEntriesOf(java.util.Map.of(addr, "lunlun"));
        assertThat(profileCalls.get()).isEqualTo(1);
    }

    @Test
    void keepsStoredNameOn502AndDoesNotRepeatFailedOrUnnamedAddresses() {
        String addrWithDb = "0x3333333333333333333333333333333333333333";
        String addrNoDb = "0x5555555555555555555555555555555555555555";
        service.remember(addrWithDb, "CachedNick", "");
        expire();
        var fallbackService = withObjektTop();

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

    @Test
    void storesOnlyTheExactNicknameAndReusesItForADay() {
        searchBody = results(true, user("FakeFanTwo", 'c'), user("fakefan", 'b'), user("FakeFan", 'a'));
        assertThat(withObjektTop().resolveExactNickname("FakeFan"))
                .contains(new CosmoUserCacheService.CachedUser(address('a'), "FakeFan", ""));
        assertThat(jdbc.queryForList("SELECT address FROM cosmo_user_cache", String.class)).containsExactly(address('a'));

        assertThat(withObjektTop().resolveExactNickname("fakefan").orElseThrow().address()).isEqualTo(address('a'));
        assertThat(searches).hasSize(1);

        expire();
        jdbc.update("UPDATE cosmo_user_cache SET profile_image_url = 'https://example.com/a.webp'");
        assertThat(withObjektTop().resolveExactNickname("FakeFan").orElseThrow().profileImageUrl())
                .isEqualTo("https://example.com/a.webp");
        assertThat(searches).hasSize(2);
        verifyNoInteractions(api);
    }

    @Test
    void acceptsOneCaseInsensitiveMatchButNeverGuesses() {
        searchBody = results(true, user("FAKEfan", 'a'), user("FakeFan2", 'b'));
        assertThat(withObjektTop().resolveExactNickname("fakefan").orElseThrow().nickname()).isEqualTo("FAKEfan");
        jdbc.update("DELETE FROM cosmo_user_cache");

        for (String unsure : List.of(
                results(false, user("FAKEfan", 'a'), user("FakeFan", 'b')),
                results(false, "{\"nickname\":\"fakefan\",\"address\":\"0x12\"}"),
                results(true, user("fakefan2", 'b')),
                "{\"message\":\"changed\"}", "not json")) {
            searchBody = unsure;
            assertThatThrownBy(() -> withObjektTop().resolveExactNickname("fakefan")).as(unsure)
                    .isInstanceOf(CosmoPublicApi.Unavailable.class).hasMessageContaining("지갑 주소로 검색해 주세요");
        }
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM cosmo_user_cache", Integer.class)).isZero();
        verifyNoInteractions(api);
    }

    @Test
    void missingNicknameIsNotAskedAgainAndSpecialCharactersArriveIntact() {
        searchBody = results(false, user("fakefan2", 'b'));
        var users = withObjektTop();
        assertThat(users.resolveExactNickname("fakefan")).isEmpty();
        assertThat(users.resolveExactNickname("FakeFan")).isEmpty();
        assertThat(searches).hasSize(1);

        users.resolveExactNickname("한글&a=b+c#d%e?");
        assertThat(java.net.URLDecoder.decode(searches.get(1), StandardCharsets.UTF_8)).isEqualTo("query=한글&a=b+c#d%e?");
        assertThat(searches.get(1)).doesNotContain("&", "+", "#");
        assertThat(users.resolveExactNickname("fake\u0000fan")).isEmpty();
        assertThat(searches).hasSize(2);
    }

    @Test
    void blockedSearchUsesTheOnlyStoredAccountAndStopsAsking() {
        service.remember(address('a'), "FakeFan", "");
        expire();
        for (int status : new int[]{403, 429, 451}) {
            searches.clear();
            searchStatus = status;
            var users = withObjektTop();
            assertThat(users.resolveExactNickname("fakefan").orElseThrow().address()).isEqualTo(address('a'));
            assertThatThrownBy(() -> users.resolveExactNickname("unknownfan"))
                    .isInstanceOf(CosmoPublicApi.Unavailable.class).hasMessageContaining("지갑 주소로 검색해 주세요");
            assertThat(searches).as("HTTP " + status).hasSize(1);
        }
        searches.clear();
        searchStatus = 503;
        var users = withObjektTop();
        for (int i = 0; i < 7; i++) {
            assertThat(users.resolveExactNickname("fakefan").orElseThrow().address()).isEqualTo(address('a'));
        }
        assertThat(searches).hasSize(5);
        verifyNoInteractions(api);
    }

    @Test
    void usesTheRecentlyConfirmedHolderWhenANicknameMoved() {
        service.remember(address('a'), "FakeFan", "");
        expire();
        service.remember(address('b'), "FakeFan", "");
        assertThat(withObjektTop().resolveExactNickname("fakefan").orElseThrow().address()).isEqualTo(address('b'));
        assertThat(searches).isEmpty();
    }

    @Test
    void addressLookupStopsAtTheFirstFailureAndContinuesPastItNextTime() {
        profileStatus.set(503);
        var users = withObjektTop();
        var addresses = List.of(address('a'), address('b'), address('c'));
        assertThat(users.resolveNicknamesByAddresses(addresses)).isEmpty();
        assertThat(profileCalls).hasValue(1);

        profileStatus.set(200);
        profileBody.set(user("SecondFan", 'b'));
        assertThat(users.resolveNicknamesByAddresses(addresses)).containsOnly(java.util.Map.entry(address('b'), "SecondFan"));
        assertThat(profileCalls).hasValue(3);
    }

    @Test
    void slowProfileDoesNotHoldTheScreen() {
        delayMs = 3_000;
        long started = System.nanoTime();
        assertThat(withObjektTop().resolveNicknamesByAddresses(List.of(address('a'), address('b'), address('c')))).isEmpty();
        assertThat(java.time.Duration.ofNanos(System.nanoTime() - started)).isLessThan(java.time.Duration.ofMillis(2_900));
        assertThat(profileCalls).hasValue(1);
    }

    @Test
    void unnamedProfileIsRememberedAndDisabledLookupSendsNothing() {
        profileBody.set("{\"address\":\"" + address('a') + "\",\"nickname\":null}");
        var users = withObjektTop();
        assertThat(users.resolveNicknameByAddress(address('a'))).isEmpty();
        assertThat(users.resolveNicknameByAddress(address('a'))).isEmpty();
        assertThat(profileCalls).hasValue(1);

        service.resolveNicknameByAddress(address('b'));
        service.resolveExactNickname("fakefan");
        withObjektTop().searchPrefixFromCache("fake", 8);
        assertThat(profileCalls).hasValue(1);
        assertThat(searches).isEmpty();
    }

    @Test
    void badSearchQueriesDoNotPauseObjektTopForOtherLookups() {
        var users = withObjektTop();
        for (int i = 0; i < 6; i++) {
            searchStatus = i % 2 == 0 ? 400 : 422;
            String bad = "bad?" + i;
            assertThatThrownBy(() -> users.resolveExactNickname(bad))
                    .isInstanceOf(CosmoPublicApi.Unavailable.class).hasMessageContaining("지갑 주소로 검색해 주세요");
        }
        assertThat(searches).hasSize(6);

        searchStatus = 200;
        searchBody = results(false, user("ValidFan", 'a'));
        assertThat(users.resolveExactNickname("ValidFan").orElseThrow().address()).isEqualTo(address('a'));
        assertThat(searches).hasSize(7);

        profileStatus.set(200);
        profileBody.set(user("ProfileFan", 'b'));
        assertThat(users.resolveNicknameByAddress(address('b'))).contains("ProfileFan");
        assertThat(profileCalls).hasValue(1);
    }

    @Test
    void caseVariantAccountsInCacheNeverConnectToWrongHolder() {
        service.remember(address('b'), "fakefan", "");
        expire();
        service.remember(address('a'), "FakeFan", "");

        var users = withObjektTop();
        searchBody = results(false, user("FakeFan", 'a'), user("fakefan", 'b'));
        assertThatThrownBy(() -> users.resolveExactNickname("FAKEFAN"))
                .isInstanceOf(CosmoPublicApi.Unavailable.class).hasMessageContaining("지갑 주소로 검색해 주세요");
        assertThat(searches).hasSize(1);

        assertThat(users.resolveExactNickname("fakefan").orElseThrow().address()).isEqualTo(address('b'));
        assertThat(searches).hasSize(2);

        assertThat(users.resolveExactNickname("FakeFan").orElseThrow().address()).isEqualTo(address('a'));
        assertThat(users.resolveExactNickname("fakefan").orElseThrow().address()).isEqualTo(address('b'));
        assertThat(searches).hasSize(2);

        assertThatThrownBy(() -> users.resolveExactNickname("FAKEFAN"))
                .isInstanceOf(CosmoPublicApi.Unavailable.class).hasMessageContaining("지갑 주소로 검색해 주세요");
        assertThat(searches).hasSize(3);
    }

    @Test
    void mariadbCollationAccentCollisionIsFilteredOut() throws Exception {
        var fakeJdbc = mock(JdbcTemplate.class);
        when(fakeJdbc.getDataSource()).thenReturn(null);
        when(fakeJdbc.query(anyString(), any(org.springframework.jdbc.core.RowMapper.class), eq("e")))
                .thenAnswer(invocation -> {
                    @SuppressWarnings("unchecked")
                    var mapper = (org.springframework.jdbc.core.RowMapper<Object>) invocation.getArgument(1);
                    var rs = mock(java.sql.ResultSet.class);
                    when(rs.getString("address")).thenReturn(address('e'));
                    when(rs.getString("nickname")).thenReturn("é");
                    when(rs.getString("profile_image_url")).thenReturn("");
                    when(rs.getLong("updated_at_ms")).thenReturn(System.currentTimeMillis());
                    return List.of(mapper.mapRow(rs, 0));
                });
        searchBody = results(false, user("é", 'e'));
        var users = new CosmoUserCacheService(fakeJdbc, api, nicknames(baseUrl, true));
        assertThat(users.resolveExactNickname("e")).isEmpty();
        assertThat(searches).hasSize(1);
    }

    @Test
    void pausedGateReturnsImmediatelyWithoutMarkingAddressAsFailed() {
        searchStatus = 429;
        var clock = new java.util.concurrent.atomic.AtomicReference<>(java.time.Instant.parse("2026-12-24T00:00:00Z"));
        var mutableClock = new java.time.Clock() {
            @Override public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
            @Override public java.time.Clock withZone(java.time.ZoneId zone) { return this; }
            @Override public java.time.Instant instant() { return clock.get(); }
        };
        var client = new ObjektNicknameClient(new ObjectMapper(), baseUrl, true, 0, mutableClock);
        var users = new CosmoUserCacheService(jdbc, api, client);

        assertThatThrownBy(() -> users.resolveExactNickname("any"))
                .isInstanceOf(CosmoPublicApi.Unavailable.class);
        assertThat(searches).hasSize(1);

        long started = System.nanoTime();
        assertThat(users.resolveNicknamesByAddresses(List.of(address('a'), address('b')))).isEmpty();
        assertThat(java.time.Duration.ofNanos(System.nanoTime() - started)).isLessThan(java.time.Duration.ofMillis(200));
        assertThat(profileCalls).hasValue(0);

        clock.updateAndGet(now -> now.plus(java.time.Duration.ofMinutes(31)));
        profileStatus.set(200);
        profileBody.set(user("RecoveredFan", 'a'));
        assertThat(users.resolveNicknameByAddress(address('a'))).contains("RecoveredFan");
        assertThat(profileCalls).hasValue(1);
    }

    @Test
    void batchBudgetExhaustionDoesNotSkipUnattemptedAddress() {
        delayMs = 1_100;
        var users = withObjektTop();
        var addresses = List.of(address('1'), address('2'), address('3'), address('4'), address('5'));
        profileBody.set("");
        server.removeContext("/");
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String addr = path.substring(path.lastIndexOf('/') + 1);
            profileCalls.incrementAndGet();
            try { Thread.sleep(delayMs); } catch (InterruptedException ex) { Thread.currentThread().interrupt(); }
            byte[] bytes = ("{\"address\":\"" + addr + "\",\"nickname\":\"Fan" + addr.charAt(2) + "\"}")
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });

        long started = System.nanoTime();
        var first = users.resolveNicknamesByAddresses(addresses);
        assertThat(java.time.Duration.ofNanos(System.nanoTime() - started)).isLessThan(java.time.Duration.ofMillis(5_400));
        assertThat(first.size()).isBetween(3, 4);

        delayMs = 0;
        var second = users.resolveNicknamesByAddresses(addresses);
        assertThat(second).hasSize(5);
        assertThat(second.get(address('5'))).isEqualTo("Fan5");
    }

    @Test
    void concurrentSearchSucceedsWhileAnotherVisitorLoadsMultipleProfiles() throws Exception {
        delayMs = 350;
        var users = withObjektTop();
        searchBody = results(false, user("SearchFan", '9'));
        profileBody.set(user("ProfileFan", '1'));

        var listFuture = java.util.concurrent.CompletableFuture.supplyAsync(() -> users.resolveNicknamesByAddresses(
                List.of(address('1'), address('2'), address('3'), address('4'), address('5'), address('6'))));
        Thread.sleep(100);
        var searchResult = users.resolveExactNickname("SearchFan");
        assertThat(searchResult.orElseThrow().address()).isEqualTo(address('9'));
        assertThat(listFuture.get(5, java.util.concurrent.TimeUnit.SECONDS)).isNotEmpty();
    }

    @Test
    void cooldownMapEnforcesSizeCapAndConcurrentRememberRemainsSafe() throws Exception {
        var users = withObjektTop();
        searchBody = results(false);
        var field = CosmoUserCacheService.class.getDeclaredField("missingNicknames");
        field.setAccessible(true);
        @SuppressWarnings("unchecked")
        var map = (java.util.Map<String, Long>) field.get(users);
        for (int i = 0; i < 2_050; i++) {
            map.put("missing" + i, System.currentTimeMillis() + 60_000L);
        }
        assertThat(map).hasSize(2_000);

        var executor = java.util.concurrent.Executors.newFixedThreadPool(4);
        try {
            var tasks = java.util.stream.IntStream.range(0, 16)
                    .mapToObj(i -> java.util.concurrent.CompletableFuture.runAsync(
                            () -> users.remember(address('a'), "ConcurrentFan", ""), executor))
                    .toList();
            java.util.concurrent.CompletableFuture.allOf(tasks.toArray(new java.util.concurrent.CompletableFuture[0]))
                    .get(5, java.util.concurrent.TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
        assertThat(users.findNicknameByAddress(address('a'))).contains("ConcurrentFan");
    }

    private CosmoUserCacheService withObjektTop() {
        return new CosmoUserCacheService(jdbc, api, nicknames(baseUrl, true));
    }

    private void expire() {
        jdbc.update("UPDATE cosmo_user_cache SET updated_at_ms = ?",
                System.currentTimeMillis() - java.time.Duration.ofHours(25).toMillis());
    }

    private static String address(char digit) {
        return "0x" + String.valueOf(digit).repeat(40);
    }

    private static String user(String nickname, char digit) {
        return "{\"id\":1,\"nickname\":\"" + nickname + "\",\"profileImageUrl\":\"https://example.com/other.webp\",\"address\":\""
                + address(digit).toUpperCase(java.util.Locale.ROOT).replace("0X", "0x") + "\"}";
    }

    private static String results(boolean hasNext, String... users) {
        return "{\"hasNext\":" + hasNext + ",\"results\":[" + String.join(",", users) + "]}";
    }
}
