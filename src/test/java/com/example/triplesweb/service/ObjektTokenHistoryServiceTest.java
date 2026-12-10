package com.example.triplesweb.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class ObjektTokenHistoryServiceTest {

    private static final String OWNER = "0xaadab543abd013eeaf34eb50219b9316aa5bbcbe";
    private static final String ADDR_B = "0x2222222222222222222222222222222222222222";
    private static final String ADDR_C = "0x3333333333333333333333333333333333333333";

    private HttpServer server;
    private JdbcTemplate jdbc;
    private ObjektMarketDataService marketData;
    private final AtomicInteger legacyIndexCalls = new AtomicInteger();
    private final AtomicInteger gapGetLogsCalls = new AtomicInteger();
    private final AtomicReference<String> getLogsResponse = new AtomicReference<>("{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":[]}");
    private final AtomicReference<String> getBlockResponse = new AtomicReference<>("{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"timestamp\":\"0x67500000\"}}");

    @BeforeEach
    void setup() throws Exception {
        var ds = new DriverManagerDataSource(
                "jdbc:h2:mem:history_" + System.nanoTime() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE objekt_observed_token (token_id VARCHAR(78) PRIMARY KEY, collection_slug VARCHAR(200), collection_id VARCHAR(200), artist VARCHAR(40), reported_serial BIGINT, confirmed_serial BIGINT)");
        jdbc.execute("CREATE TABLE objekt_observed_transfer (source_id VARCHAR(200) PRIMARY KEY, token_id VARCHAR(78), from_address CHAR(42), to_address CHAR(42), tx_hash CHAR(66), transferred_at_ms BIGINT, observed_at_ms BIGINT)");
        jdbc.execute("CREATE TABLE objekt_mint_event (chain_id VARCHAR(40), contract VARCHAR(42), token_id VARCHAR(78), event_kind VARCHAR(8), slug VARCHAR(200), block_number BIGINT, log_index INT, tx_hash VARCHAR(66), PRIMARY KEY (chain_id, contract, block_number, log_index))");
        jdbc.execute("CREATE TABLE base_objekt_transfer (block_number BIGINT, log_index INT, tx_hash CHAR(66), token_id BIGINT, from_address CHAR(42), to_address CHAR(42), block_timestamp BIGINT, PRIMARY KEY (block_number, log_index))");
        jdbc.execute("CREATE TABLE objekt_catalog (slug VARCHAR(200) PRIMARY KEY, on_offline VARCHAR(40))");
        jdbc.execute("CREATE TABLE cosmo_user_cache (address VARCHAR(42) PRIMARY KEY, nickname VARCHAR(120), profile_image_url VARCHAR(500), updated_at_ms BIGINT)");

        jdbc.execute("INSERT INTO objekt_catalog VALUES ('sample-slug', 'online')");
        jdbc.execute("INSERT INTO objekt_observed_token VALUES ('30570441', 'sample-slug', 'Cream02 HaYeon 367Z', 'triples', 1, NULL)");
        jdbc.execute("INSERT INTO objekt_observed_transfer VALUES ('s1', '30570441', '0x0000000000000000000000000000000000000000', '0x1111111111111111111111111111111111111111', '0xtx1', 1730000000000, 1730000000000)");
        jdbc.execute("INSERT INTO base_objekt_transfer VALUES (67700000, 1, '0xtx2', 30570441, '0x1111111111111111111111111111111111111111', '" + OWNER + "', 1731000000)");
        jdbc.execute("INSERT INTO cosmo_user_cache VALUES ('" + OWNER + "', 'FlexS5', '', 1731000000000)");

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String body;
            if (path.contains("/collections/") || path.contains("/profiles/")) {
                legacyIndexCalls.incrementAndGet();
                body = "{}";
            } else if (path.contains("nft-metadata")) {
                body = "{\"attributes\":[{\"trait_type\":\"Member\",\"value\":\"HaYeon\"},{\"trait_type\":\"Season\",\"value\":\"Cream02\"},{\"trait_type\":\"Collection\",\"value\":\"367Z\"}]}";
            } else if (path.contains("by-nickname")) {
                body = "{\"address\":\"" + OWNER + "\",\"nickname\":\"FlexS5\"}";
            } else {
                String req = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                if (req.contains("eth_getLogs")) {
                    gapGetLogsCalls.incrementAndGet();
                    body = getLogsResponse.get();
                } else if (req.contains("eth_getBlockByNumber")) {
                    body = getBlockResponse.get();
                } else {
                    body = "{\"result\":\"0x000000000000000000000000" + OWNER.substring(2) + "\"}";
                }
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
        String url = "http://127.0.0.1:" + server.getAddress().getPort();
        var resolver = new ObjektSerialResolver(jdbc);
        var userCache = new CosmoUserCacheService(jdbc, null, url);
        // Use a single 50k gap chunk (67670000..67677475) in tests
        var tokenHistory = new ObjektTokenHistoryService(jdbc, resolver, userCache, url, "0xfff", 67670000L, 67677476L);
        marketData = new ObjektMarketDataService(url, url, url, "0xfff");
        marketData.setTokenHistory(tokenHistory);
    }

    @AfterEach
    void close() {
        server.stop(0);
    }

    @Test
    @SuppressWarnings("unchecked")
    void lookupOwnerAndTransfersRunWithoutAnyObjektTopCalls() {
        var collection = Map.<String, Object>of("slug", "sample-slug", "member", "HaYeon", "season", "Cream02", "collectionNo", "367Z");

        var lookup = marketData.serialLookup(collection, 1, 0);
        assertThat(lookup).containsEntry("status", "available").containsEntry("source", "base").containsEntry("total", 2);
        assertThat((Map<String, Object>) lookup.get("owner")).containsEntry("status", "indexed").containsEntry("nickname", "FlexS5");
        assertThat((List<Map<String, Object>>) lookup.get("transfers")).hasSize(2);

        var owner = marketData.owner(collection, 1);
        assertThat(owner).containsEntry("status", "found").containsEntry("nickname", "FlexS5").containsEntry("tokenId", "30570441");

        var transfers = marketData.transfers(collection, 1, 0);
        assertThat(transfers).containsEntry("total", 2);
        assertThat(legacyIndexCalls.get()).isZero();
    }

    @Test
    @SuppressWarnings("unchecked")
    void mergesBaseGapLogsWhenObservedHistoryExistsAndCachesImmutableGap() {
        jdbc.execute("INSERT INTO objekt_observed_token VALUES ('40000001', 'gap-slug', 'Divine02', 'triples', 7, NULL)");
        jdbc.execute("INSERT INTO objekt_observed_transfer VALUES ('obs1', '40000001', '0x0000000000000000000000000000000000000000', '0x1111111111111111111111111111111111111111', '0xoldtx', 1730000000000, 1730000000000)");
        jdbc.execute("INSERT INTO cosmo_user_cache VALUES ('" + ADDR_B + "', 'GapOwner', '', 1731000000000)");

        String paddedFrom = "0x0000000000000000000000001111111111111111111111111111111111111111";
        String paddedTo = "0x000000000000000000000000" + ADDR_B.substring(2);
        getLogsResponse.set("{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":[{\"blockNumber\":\"0x408a000\",\"logIndex\":\"0x1\",\"transactionHash\":\"0xgaptx\",\"blockTimestamp\":\"0x67400000\",\"topics\":[\"0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef\",\"" + paddedFrom + "\",\"" + paddedTo + "\",\"0x0000000000000000000000000000000000000000000000000000000002625a01\"]}]}");

        var collection = Map.<String, Object>of("slug", "gap-slug");
        var first = marketData.serialLookup(collection, 7, 0);
        assertThat(first).containsEntry("total", 2);
        assertThat((Map<String, Object>) first.get("owner")).containsEntry("nickname", "GapOwner");
        assertThat(gapGetLogsCalls.get()).isEqualTo(1);

        // Second lookup reuses cached immutable gap logs without hitting RPC again
        var second = marketData.serialLookup(collection, 7, 0);
        assertThat(second).containsEntry("total", 2);
        assertThat(gapGetLogsCalls.get()).isEqualTo(1);
    }

    @Test
    @SuppressWarnings("unchecked")
    void recoversMissingBlockTimestampViaEthGetBlockByNumber() {
        jdbc.execute("INSERT INTO objekt_observed_token VALUES ('40000002', 'no-ts-slug', 'Divine02', 'triples', 8, NULL)");
        jdbc.execute("INSERT INTO cosmo_user_cache VALUES ('" + ADDR_B + "', 'FallbackOwner', '', 1731000000000)");

        String paddedFrom = "0x0000000000000000000000001111111111111111111111111111111111111111";
        String paddedTo = "0x000000000000000000000000" + ADDR_B.substring(2);
        getLogsResponse.set("{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":[{\"blockNumber\":\"0x408a001\",\"logIndex\":\"0x2\",\"transactionHash\":\"0xnots\",\"topics\":[\"0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef\",\"" + paddedFrom + "\",\"" + paddedTo + "\",\"0x0000000000000000000000000000000000000000000000000000000002625a02\"]}]}");
        getBlockResponse.set("{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":{\"timestamp\":\"0x67500000\"}}");

        var lookup = marketData.serialLookup(Map.of("slug", "no-ts-slug"), 8, 0);
        assertThat(lookup).containsEntry("total", 1);
        assertThat((Map<String, Object>) lookup.get("owner"))
                .containsEntry("nickname", "FallbackOwner")
                .containsEntry("timestamp", Instant.ofEpochSecond(0x67500000L).toString());
    }

    @Test
    @SuppressWarnings("unchecked")
    void preservesMultipleTransfersInSameTxHashAndSortsByLogIndex() {
        jdbc.execute("INSERT INTO objekt_observed_token VALUES ('40000003', 'multihop-slug', 'Divine02', 'triples', 9, NULL)");
        jdbc.execute("INSERT INTO cosmo_user_cache VALUES ('" + ADDR_B + "', 'UserB', '', 1731000000000)");
        jdbc.execute("INSERT INTO cosmo_user_cache VALUES ('" + ADDR_C + "', 'UserC', '', 1731000000000)");
        jdbc.execute("INSERT INTO base_objekt_transfer VALUES (67700100, 1, '0xsametx', 40000003, '0x1111111111111111111111111111111111111111', '" + ADDR_B + "', 1732000000)");
        jdbc.execute("INSERT INTO base_objekt_transfer VALUES (67700100, 2, '0xsametx', 40000003, '" + ADDR_B + "', '" + ADDR_C + "', 1732000000)");

        var lookup = marketData.serialLookup(Map.of("slug", "multihop-slug"), 9, 0);
        assertThat(lookup).containsEntry("total", 2);
        assertThat((Map<String, Object>) lookup.get("owner")).containsEntry("nickname", "UserC");
        var rows = (List<Map<String, Object>>) lookup.get("transfers");
        assertThat(rows).extracting(r -> r.get("nickname")).containsExactly("UserC", "UserB");
    }
}
