package com.example.triplesweb.service;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

class BaseWalletHoldingsServiceTest {

    private static final String WALLET = "0x74696b9117242f587645cdd5bad701a4d340f2cf";
    private static final String OTHER = "0x1111111111111111111111111111111111111111";
    private static final String ZERO = "0x0000000000000000000000000000000000000000";

    private HttpServer server;
    private JdbcTemplate jdbc;
    private BaseWalletHoldingsService service;
    private final AtomicInteger getLogsCalls = new AtomicInteger();

    @BeforeEach
    void setup() throws Exception {
        var ds = new DriverManagerDataSource(
                "jdbc:h2:mem:holdings_" + System.nanoTime() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE base_wallet_snapshot (address VARCHAR(42) PRIMARY KEY, from_block BIGINT, through_block BIGINT, synced_at_ms BIGINT)");
        jdbc.execute("CREATE TABLE base_wallet_snapshot_token (address VARCHAR(42), token_id BIGINT, block_number BIGINT, log_index INT, received_at_ms BIGINT, PRIMARY KEY (address, token_id))");
        jdbc.execute("CREATE TABLE base_objekt_transfer (block_number BIGINT, log_index INT, tx_hash CHAR(66), token_id BIGINT, from_address CHAR(42), to_address CHAR(42), block_timestamp BIGINT, PRIMARY KEY (block_number, log_index))");
        jdbc.execute("CREATE TABLE base_objekt_transfer_cursor (id TINYINT PRIMARY KEY, next_block BIGINT, indexed_through BIGINT)");
        jdbc.execute("INSERT INTO base_objekt_transfer_cursor VALUES (1, 1001, 0)");
        jdbc.execute("CREATE TABLE objekt_observed_token (token_id VARCHAR(78) PRIMARY KEY, collection_slug VARCHAR(200), collection_id VARCHAR(200), artist VARCHAR(40), reported_serial BIGINT, confirmed_serial BIGINT)");
        jdbc.execute("CREATE TABLE objekt_mint_event (chain_id VARCHAR(40), contract VARCHAR(42), token_id VARCHAR(78), event_kind VARCHAR(8), slug VARCHAR(200), block_number BIGINT, log_index INT, tx_hash VARCHAR(66), PRIMARY KEY (chain_id, contract, block_number, log_index))");
        jdbc.execute("CREATE TABLE objekt_catalog (slug VARCHAR(200) PRIMARY KEY, collection_id VARCHAR(120), member VARCHAR(200), season VARCHAR(80), objekt_class VARCHAR(80), collection_no VARCHAR(40), artist VARCHAR(80), front_image VARCHAR(500), thumbnail_image VARCHAR(500), on_offline VARCHAR(40))");

        jdbc.execute("INSERT INTO objekt_catalog VALUES ('atom01-seoyeon-331z', 'Atom01 SeoYeon 331Z', 'SeoYeon', 'Atom01', 'Double', '331Z', 'triples', 'https://example.com/1.webp', '', 'online')");
        jdbc.execute("INSERT INTO objekt_catalog VALUES ('divine02-kotone-103z', 'Divine02 Kotone 103Z', 'Kotone', 'Divine02', 'First', '103Z', 'triples', 'https://example.com/2.webp', '', 'online')");
        jdbc.execute("INSERT INTO objekt_observed_token VALUES ('100', 'atom01-seoyeon-331z', 'Atom01 SeoYeon 331Z', 'triples', 42, NULL)");
        jdbc.execute("INSERT INTO objekt_mint_event VALUES ('8453', '0xfff1b07ea8439d571c35dd36e942c66e3f63f56c', '200', 'mint', 'divine02-kotone-103z', 100, 1, '0xaa')");
        jdbc.execute("INSERT INTO objekt_mint_event VALUES ('8453', '0xfff1b07ea8439d571c35dd36e942c66e3f63f56c', '201', 'mint', 'divine02-kotone-103z', 101, 1, '0xbb')");
        jdbc.execute("INSERT INTO objekt_mint_event VALUES ('2741', '0x99bb83ae9bb0c0a6be865cacf67760947f91cb70', '202', 'mint', 'divine02-kotone-103z', 102, 1, '0xcc')");

        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            String req = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String body;
            if (req.contains("eth_blockNumber")) {
                body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":\"0x3e8\"}"; // 1000 == cursor
            } else if (req.contains("eth_getLogs")) {
                getLogsCalls.incrementAndGet();
                if (req.contains("\"topics\":[\"0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef\",null,")) {
                    // Incoming mint for token 100 at block 500
                    String paddedWallet = "0x000000000000000000000000" + WALLET.substring(2);
                    String paddedZero = "0x000000000000000000000000" + ZERO.substring(2);
                    body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":[{\"blockNumber\":\"0x1f4\",\"logIndex\":\"0x1\",\"transactionHash\":\"0x1111\",\"blockTimestamp\":\"0x67000000\",\"topics\":[\"0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef\",\"" + paddedZero + "\",\"" + paddedWallet + "\",\"0x0000000000000000000000000000000000000000000000000000000000000064\"]}]}";
                } else {
                    body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":[]}";
                }
            } else {
                body = "{}";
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
        var tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        service = new BaseWalletHoldingsService(jdbc, tx, resolver, true, url, "0xfff1b07ea8439d571c35dd36e942c66e3f63f56c",
                100L, 600L, 10000L, new ObjektMetadataService(new CosmoPublicApi(new com.fasterxml.jackson.databind.ObjectMapper(), url, true, 0),
                new com.fasterxml.jackson.databind.ObjectMapper(), "", "", ""));
    }

    @AfterEach
    void close() {
        service.close();
        server.stop(0);
    }

    @Test
    void cachesFixedWindowSnapshotAndAppliesLiveDbDeltaWithEstimatedSerials() {
        // First call scans 100..600 once (incoming + outgoing = 2 getLogs calls)
        var first = service.loadHoldings(WALLET);
        assertThat(first).hasSize(1);
        assertThat(first.get(0)).containsEntry("slug", "atom01-seoyeon-331z").containsEntry("serial", "42");
        assertThat(getLogsCalls.get()).isEqualTo(2);

        // Live delta: receive token 201 (Base mint, estimated serial #2), 202 (Abstract fallback mint, #3), and transfer token 100 out
        jdbc.update("INSERT INTO base_objekt_transfer VALUES (700, 1, '0xtx2', 201, ?, ?, 1730000000)", OTHER, WALLET);
        jdbc.update("INSERT INTO base_objekt_transfer VALUES (700, 2, '0xtx2b', 202, ?, ?, 1730000005)", OTHER, WALLET);
        jdbc.update("INSERT INTO base_objekt_transfer VALUES (701, 1, '0xtx3', 100, ?, ?, 1730000010)", WALLET, OTHER);

        // Second call makes ZERO eth_getLogs calls for the fixed snapshot
        var second = service.loadHoldings(WALLET);
        assertThat(getLogsCalls.get()).isEqualTo(2);
        assertThat(second).hasSize(2);
        assertThat(second.get(0))
                .containsEntry("slug", "divine02-kotone-103z")
                .containsEntry("serial", "3")
                .containsEntry("hasSerial", true);
        assertThat(second.get(1))
                .containsEntry("slug", "divine02-kotone-103z")
                .containsEntry("serial", "2")
                .containsEntry("hasSerial", true);
    }

    @Test
    void combinesDbDeltaBeforeCursorAndTailRpcFromCursorWithoutGap() {
        // Seed snapshot so fixed scan is already cached
        jdbc.update("INSERT INTO base_wallet_snapshot VALUES (?, 100, 600, 1730000000000)", WALLET);
        // Cursor is at 800; DB has block 799 (< 800) and tail RPC has block 802 (>= 800..805)
        jdbc.update("UPDATE base_objekt_transfer_cursor SET next_block = 800 WHERE id = 1");
        jdbc.update("INSERT INTO base_objekt_transfer VALUES (799, 1, '0xdb799', 200, ?, ?, 1730000000)", OTHER, WALLET);
        jdbc.update("INSERT INTO base_objekt_transfer VALUES (801, 1, '0xdb801', 999, ?, ?, 1730000005)", OTHER, WALLET); // >= cursor, handled by tail

        // Override server to return head=805 (0x325) and token 201 at block 802 (0x322)
        server.removeContext("/");
        server.createContext("/", exchange -> {
            String req = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            String body;
            if (req.contains("eth_blockNumber")) {
                body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":\"0x325\"}";
            } else if (req.contains("eth_getLogs") && req.contains("\"topics\":[\"0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef\",null,")) {
                String paddedWallet = "0x000000000000000000000000" + WALLET.substring(2);
                String paddedOther = "0x000000000000000000000000" + OTHER.substring(2);
                // token 201 = 0xc9
                body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":[{\"blockNumber\":\"0x322\",\"logIndex\":\"0x1\",\"transactionHash\":\"0xtail802\",\"blockTimestamp\":\"0x67100000\",\"topics\":[\"0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef\",\"" + paddedOther + "\",\"" + paddedWallet + "\",\"0x00000000000000000000000000000000000000000000000000000000000000c9\"]}]}";
            } else {
                body = "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":[]}";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });

        var holdings = service.loadHoldings(WALLET);
        // Should contain token 201 (tail block 802, serial #2) and token 200 (DB block 799, serial #1), NOT 999
        assertThat(holdings).hasSize(2);
        assertThat(holdings).extracting(c -> c.get("serial")).containsExactly("2", "1");
    }

    @Test
    void excludesUnmappedTokensBeyondFallbackLimitFromTripleSHoldings() {
        jdbc.update("INSERT INTO base_wallet_snapshot VALUES (?, 100, 600, 1730000000000)", WALLET);
        // 1 mapped tripleS token (in objekt_mint_event, even without catalog artist) + 45 unmapped ARTMS tokens
        jdbc.update("INSERT INTO objekt_mint_event VALUES ('8453', '0xfff1b07ea8439d571c35dd36e942c66e3f63f56c', '300', 'mint', 'unlisted-triples-101z', 150, 1, '0x300')");
        jdbc.update("INSERT INTO base_objekt_transfer VALUES (700, 1, '0xtx300', 300, ?, ?, 1730000000)", OTHER, WALLET);
        for (int i = 0; i < 45; i++) {
            long artmsTokenId = 5000L + i;
            jdbc.update("INSERT INTO base_objekt_transfer VALUES (701, ?, ?, ?, ?, ?, 1730000001)",
                    i + 1, "0xartms" + i, artmsTokenId, OTHER, WALLET);
        }

        server.removeContext("/");
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            String body;
            if (path.contains("/bff/v3/objekts/nft-metadata/")) {
                body = "{\"name\":\"ARTMS Card #1\",\"image\":\"https://example.com/artms.webp\",\"attributes\":[{\"trait_type\":\"Artist\",\"value\":\"ARTMS\"},{\"trait_type\":\"Member\",\"value\":\"HeeJin\"}]}";
            } else {
                String req = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                body = req.contains("eth_blockNumber")
                        ? "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":\"0x3e8\"}"
                        : "{\"jsonrpc\":\"2.0\",\"id\":1,\"result\":[]}";
            }
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });

        var holdings = service.loadHoldings(WALLET);
        assertThat(holdings).hasSize(1);
        assertThat(holdings.get(0))
                .containsEntry("slug", "unlisted-triples-101z")
                .containsEntry("artist", "tripleS");
    }
}
