package com.example.triplesweb.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class ObjektTokenHistoryServiceTest {

    private static final String OWNER = "0xaadab543abd013eeaf34eb50219b9316aa5bbcbe";

    private HttpServer server;
    private JdbcTemplate jdbc;
    private ObjektMarketDataService marketData;
    private final AtomicInteger legacyIndexCalls = new AtomicInteger();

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
                body = "{\"result\":\"0x000000000000000000000000" + OWNER.substring(2) + "\"}";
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
        var tokenHistory = new ObjektTokenHistoryService(jdbc, resolver, userCache, url, "0xfff", 67121578L, 67677476L);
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
}
