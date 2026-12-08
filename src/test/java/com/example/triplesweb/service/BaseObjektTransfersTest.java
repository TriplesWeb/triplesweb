package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;

class BaseObjektTransfersTest {
    private static final String LUNLUN = "0x74696b9117242f587645cdd5bad701a4d340f2cf";
    private static final String KEYRING = "0x436e8967b41561a0c770974c942343a1d8550365";
    private static final String HASH = "0x0e2c2ea5b37757e8ef2f38cdcfbb948d7dae9ff462e75e2c18fb11ef839ea514";
    private static final long BLOCK = 67_677_476;
    private static final String TIME = "0x" + Long.toHexString(1796725870);
    private static final String BLOCK_HEX = "0x" + Long.toHexString(BLOCK);

    @Test
    void indexesSampleOnceAndShowsOppositeDirectionsForTheTwoAccounts() throws Exception {
        var dataSource = new DriverManagerDataSource("jdbc:h2:mem:base-objekt-transfers;MODE=MariaDB;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new JdbcTemplate(dataSource);
        try (var migration = getClass().getResourceAsStream("/db/migration/V202612082100__base_objekt_transfers.sql")) {
            for (String statement : new String(Objects.requireNonNull(migration).readAllBytes(),
                    StandardCharsets.UTF_8).split(";")) {
                if (!statement.isBlank()) jdbc.execute(statement);
            }
        }
        var mapper = new ObjectMapper();
        var rpc = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
        rpc.createContext("/", exchange -> {
            String method = mapper.readTree(exchange.getRequestBody()).path("method").asText();
            Object result = switch (method) {
                case "eth_chainId" -> "0x2105";
                case "eth_getBlockByNumber" -> Map.of("number", BLOCK_HEX, "timestamp", TIME);
                case "eth_getLogs" -> List.of(
                        transfer("0x35", topic(LUNLUN), topic(KEYRING), "1e35050"),
                        transfer("0x37", topic("0xd09a3883863f447f70571497ce3b7c7c4cdfa412"),
                                topic("0xd3d5f29881ad87bb10c1100e2c709c9596de345f"), "1dae8c6"));
                default -> throw new AssertionError(method);
            };
            byte[] bytes = mapper.writeValueAsBytes(Map.of("jsonrpc", "2.0", "id", 1, "result", result));
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (var response = exchange.getResponseBody()) {
                response.write(bytes);
            }
        });
        rpc.start();

        try {
            var base = new BaseObjektTransfers(jdbc, new TransactionTemplate(new DataSourceTransactionManager(dataSource)),
                    true, "http://localhost:" + rpc.getAddress().getPort(), BLOCK);
            base.poll();
            base.poll();
            assertEquals(2, jdbc.queryForObject("SELECT COUNT(*) FROM base_objekt_transfer", Integer.class));
            for (var account : Map.of(LUNLUN, "보냄", KEYRING, "받음").entrySet()) {
                var page = base.account(account.getKey(), "");
                assertEquals(false, page.get("hasNext"));
                var rows = (List<?>) page.get("transfers");
                assertEquals(1, rows.size());
                var row = (Map<?, ?>) rows.get(0);
                assertEquals("31674448", row.get("tokenId"));
                assertEquals("2026-12-08T10:31:10Z", row.get("timestamp"));
                assertEquals(account.getValue(), row.get("direction"));
                assertEquals("transfer", row.get("action"));
                assertEquals("https://basescan.org/tx/" + HASH, row.get("transactionUrl"));
            }
        } finally {
            rpc.stop(0);
        }
    }

    private static Map<String, Object> transfer(String index, String from, String to, String tokenHex) {
        return Map.of("blockNumber", BLOCK_HEX, "logIndex", index, "transactionHash", HASH,
                "topics", List.of("0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef",
                        from, to, "0x" + "0".repeat(64 - tokenHex.length()) + tokenHex));
    }

    private static String topic(String address) {
        return "0x" + "0".repeat(24) + address.substring(2);
    }
}
