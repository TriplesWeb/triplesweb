package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class BaseObjektTransfers {
    static final long DEPLOYMENT_BLOCK = 62_393_121;
    private static final Logger log = LoggerFactory.getLogger(BaseObjektTransfers.class);
    private static final String CONTRACT = "0xfff1b07ea8439d571c35dd36e942c66e3f63f56c";
    private static final String TRANSFER = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";
    private static final String ZERO = "0x" + "0".repeat(40);
    private static final int PAGE_SIZE = 20;
    private static final int BATCH_BLOCKS = 100;
    private static final long MAX_STALENESS_SECONDS = 3600;

    private final JdbcTemplate jdbc;
    private final TransactionTemplate transactions;
    private final RestClient rpc;
    private final boolean enabled;
    private final long startBlock;

    public BaseObjektTransfers(JdbcTemplate jdbc, TransactionTemplate transactions,
            @Value("${objekt.transfers.base-enabled:false}") boolean enabled,
            @Value("${objekt.transfers.base-rpc-url:https://mainnet.base.org}") String rpcUrl,
            @Value("${objekt.transfers.base-start-block:62393121}") long startBlock) {
        this.jdbc = jdbc;
        this.transactions = transactions;
        this.enabled = enabled;
        if (startBlock < DEPLOYMENT_BLOCK) throw new IllegalArgumentException("Base 시작 블록이 배포 블록보다 작습니다.");
        this.startBlock = startBlock;
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(6));
        rpc = RestClient.builder().baseUrl(rpcUrl).requestFactory(factory).build();
    }

    public boolean enabled() {
        return enabled;
    }

    @Scheduled(fixedDelayString = "${objekt.transfers.base-poll-ms:5000}", initialDelay = 1000)
    public void poll() {
        if (!enabled) return;
        try {
            syncBatch();
        } catch (RuntimeException e) {
            log.warn("Base Objekt transfer sync failed ({})", e.getClass().getSimpleName());
        }
    }

    private void syncBatch() {
        if (quantity(call("eth_chainId", List.of())) != 8453) {
            throw new IllegalStateException("Base RPC 체인 ID를 확인해 주세요.");
        }
        Cursor cursor = cursor();
        long from = cursor.nextBlock() == 0 ? startBlock : cursor.nextBlock();
        JsonNode finalized = call("eth_getBlockByNumber", List.of("finalized", false));
        long tip = quantity(finalized.path("number"));
        long end = Math.min(tip, from + BATCH_BLOCKS - 1);
        if (end < from) return;

        JsonNode logs = call("eth_getLogs", List.of(Map.of("address", CONTRACT, "topics", List.of(TRANSFER),
                "fromBlock", hex(from), "toBlock", hex(end))));
        List<AbstractTransferLog> rows = AbstractTransferLog.parse(logs);
        if (!logs.isArray() || logs.size() != rows.size()) {
            throw new IllegalStateException("Base 로그를 모두 해석하지 못했습니다.");
        }
        Map<Long, Long> timestamps = new HashMap<>();
        for (AbstractTransferLog row : rows) {
            if (row.blockNumber() < from || row.blockNumber() > end || row.logIndex() < 0
                    || !row.txHash().matches("0x[0-9a-f]{64}") || row.tokenId() < 0
                    || !row.fromAddress().matches("0x[0-9a-f]{40}") || !row.toAddress().matches("0x[0-9a-f]{40}")) {
                throw new IllegalStateException("유효하지 않은 Base 전송 로그입니다.");
            }
            if (row.blockTimestamp() != null) timestamps.putIfAbsent(row.blockNumber(), row.blockTimestamp());
        }
        long indexedThrough = end == tip ? quantity(finalized.path("timestamp")) : timestamp(end);
        timestamps.put(end, indexedThrough);
        for (AbstractTransferLog row : rows) {
            timestamps.computeIfAbsent(row.blockNumber(), this::timestamp);
        }
        transactions.executeWithoutResult(status -> {
            if (jdbc.update("""
                    UPDATE base_objekt_transfer_cursor
                    SET next_block = ?, indexed_through = ?
                    WHERE id = 1 AND next_block = ?
                    """, end + 1, indexedThrough, cursor.nextBlock()) == 0) return;
            jdbc.batchUpdate("""
                    INSERT INTO base_objekt_transfer
                    (block_number, log_index, tx_hash, token_id, from_address, to_address, block_timestamp)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """, rows.stream().map(row -> new Object[] {
                    row.blockNumber(), row.logIndex(), row.txHash(), row.tokenId(), row.fromAddress(),
                    row.toAddress(), timestamps.get(row.blockNumber())
            }).toList());
        });
    }

    Map<String, Object> account(String address, String cursorId) {
        if (!enabled) throw new IllegalArgumentException("Base 전송 조회가 활성화되지 않았습니다.");
        Cursor progress = cursor();
        long block = Long.MAX_VALUE;
        int index = Integer.MAX_VALUE;
        if (!cursorId.isBlank()) {
            if (!cursorId.matches("base:[0-9]{1,18}:[0-9]{1,10}")) {
                throw new IllegalArgumentException("Base 다음 페이지 정보가 올바르지 않습니다.");
            }
            String[] parts = cursorId.split(":");
            block = Long.parseLong(parts[1]);
            index = Integer.parseInt(parts[2]);
        }

        List<Row> rows = jdbc.query("""
                SELECT block_number, log_index, tx_hash, token_id, from_address, to_address, block_timestamp
                FROM base_objekt_transfer
                WHERE (from_address = ? OR to_address = ?)
                    AND (block_number < ? OR (block_number = ? AND log_index < ?))
                ORDER BY block_number DESC, log_index DESC LIMIT 21
                """, (rs, row) -> new Row(rs.getLong(1), rs.getInt(2), rs.getString(3), rs.getLong(4),
                rs.getString(5), rs.getString(6), Instant.ofEpochSecond(rs.getLong(7))),
                address, address, block, block, index);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "available");
        result.put("source", "base");
        result.put("partial", progress.indexedThrough() < Instant.now().getEpochSecond() - MAX_STALENESS_SECONDS);
        result.put("startBlock", startBlock);
        result.put("transfers", rows.stream().limit(PAGE_SIZE).map(row -> row.forAccount(address)).toList());
        result.put("hasNext", rows.size() > PAGE_SIZE);
        if (rows.size() > PAGE_SIZE) {
            Row last = rows.get(PAGE_SIZE - 1);
            result.put("cursorId", "base:" + last.block() + ":" + last.index());
            result.put("cursorTimestamp", last.time().toString());
        }
        return result;
    }

    private Cursor cursor() {
        return jdbc.queryForObject("SELECT next_block, indexed_through FROM base_objekt_transfer_cursor WHERE id = 1",
                (rs, row) -> new Cursor(rs.getLong(1), rs.getLong(2)));
    }

    private long timestamp(long block) {
        return quantity(call("eth_getBlockByNumber", List.of(hex(block), false)).path("timestamp"));
    }

    private JsonNode call(String method, List<?> params) {
        JsonNode response = rpc.post().body(Map.of("jsonrpc", "2.0", "id", 1, "method", method, "params", params))
                .retrieve().body(JsonNode.class);
        if (response == null || response.has("error") || !response.hasNonNull("result")) {
            throw new IllegalStateException("Base RPC 응답 오류");
        }
        return response.get("result");
    }

    private static long quantity(JsonNode node) {
        String value = node.asText();
        if (!value.matches("0x[0-9a-fA-F]+")) throw new IllegalStateException("Base RPC 숫자 오류");
        return Long.parseLong(value.substring(2), 16);
    }

    private static String hex(long value) {
        return "0x" + Long.toHexString(value);
    }

    private record Cursor(long nextBlock, long indexedThrough) {}

    private record Row(long block, int index, String hash, long token, String from, String to, Instant time) {
        Map<String, Object> forAccount(String address) {
            String direction = address.equals(from) ? (address.equals(to) ? "자기 전송" : "보냄") : "받음";
            String action = from.equals(ZERO) ? "mint" : to.equals(ZERO) ? "burn" : "transfer";
            return Map.of("timestamp", time.toString(), "direction", direction, "action", action,
                    "tokenId", Long.toString(token), "transactionUrl", "https://basescan.org/tx/" + hash);
        }
    }
}
