package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.JsonNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.JdbcTemplate;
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
    // COSMO's spin destination, observed on Base and also used by the legacy index.
    static final String SPIN = "0xd3d5f29881ad87bb10c1100e2c709c9596de345f";
    private static final int SPIN_REWARD_MIN_SECONDS = 3;
    private static final int SPIN_REWARD_MAX_SECONDS = 120;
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
                SELECT event.block_number, event.log_index, event.tx_hash, event.token_id,
                    event.from_address, event.to_address, event.block_timestamp,
                    event.from_address <> event.to_address AND EXISTS (
                        SELECT 1 FROM base_objekt_transfer reciprocal
                        WHERE reciprocal.tx_hash = event.tx_hash
                            AND reciprocal.from_address = event.to_address
                            AND reciprocal.to_address = event.from_address
                    ) AS reciprocal
                FROM base_objekt_transfer event
                WHERE (event.from_address = ? OR event.to_address = ?)
                    AND (event.block_number < ? OR (event.block_number = ? AND event.log_index < ?))
                ORDER BY event.block_number DESC, event.log_index DESC LIMIT 21
                """, (rs, row) -> new Row(rs.getLong(1), rs.getInt(2), rs.getString(3), rs.getLong(4),
                rs.getString(5), rs.getString(6), Instant.ofEpochSecond(rs.getLong(7)), rs.getBoolean(8)),
                address, address, block, block, index);

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("status", "available");
        result.put("source", "base");
        result.put("partial", progress.indexedThrough() < Instant.now().getEpochSecond() - MAX_STALENESS_SECONDS);
        result.put("startBlock", startBlock);
        List<Row> page = rows.stream().limit(PAGE_SIZE).toList();
        List<Row> spinCandidates = spinCandidates(address, page);
        Map<Row, Row> rewards = matchSpinRewards(spinCandidates);
        result.put("transfers", page.stream()
                .map(row -> row.forAccount(address, rewards, spinCandidates, progress.indexedThrough())).toList());
        result.put("hasNext", rows.size() > PAGE_SIZE);
        if (rows.size() > PAGE_SIZE) {
            Row last = rows.get(PAGE_SIZE - 1);
            result.put("cursorId", "base:" + last.block() + ":" + last.index());
            result.put("cursorTimestamp", last.time().toString());
        }
        return result;
    }

    private List<Row> spinCandidates(String address, List<Row> page) {
        List<Row> relevant = page.stream().filter(row -> row.from().equals(ZERO) || row.to().equals(SPIN)).toList();
        if (relevant.isEmpty()) return List.of();
        long newest = relevant.get(0).time().getEpochSecond();
        long oldest = relevant.get(relevant.size() - 1).time().getEpochSecond();
        // Include competing spins and mints near either edge so paging does not change a match.
        long padding = 2L * SPIN_REWARD_MAX_SECONDS;
        return jdbc.query("""
                SELECT block_number, log_index, tx_hash, token_id, from_address, to_address, block_timestamp
                FROM base_objekt_transfer
                WHERE block_timestamp BETWEEN ? AND ?
                    AND ((from_address = ? AND to_address = ?) OR (from_address = ? AND to_address = ?))
                ORDER BY block_number, log_index
                """, (rs, row) -> new Row(rs.getLong(1), rs.getInt(2), rs.getString(3), rs.getLong(4),
                rs.getString(5), rs.getString(6), Instant.ofEpochSecond(rs.getLong(7)), false),
                oldest - padding, newest + padding, address, SPIN, ZERO, address);
    }

    private static Map<Row, Row> matchSpinRewards(List<Row> candidates) {
        List<Row> spins = candidates.stream().filter(row -> row.to().equals(SPIN)).toList();
        List<Row> mints = candidates.stream().filter(row -> row.from().equals(ZERO)).toList();
        Map<Row, Row> rewards = new HashMap<>();
        for (Row spin : spins) {
            List<Row> possible = mints.stream().filter(spin::couldReward).toList();
            if (possible.size() != 1) continue;
            Row reward = possible.get(0);
            if (spins.stream().filter(other -> other.couldReward(reward)).count() == 1) {
                rewards.put(spin, reward);
            }
        }
        return rewards;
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

    private record Row(long block, int index, String hash, long token, String from, String to,
                       Instant time, boolean reciprocal) {
        private boolean couldReward(Row mint) {
            long elapsed = mint.time().getEpochSecond() - time.getEpochSecond();
            return elapsed >= SPIN_REWARD_MIN_SECONDS && elapsed <= SPIN_REWARD_MAX_SECONDS;
        }

        private boolean sameLog(Row other) {
            return block == other.block && index == other.index;
        }

        Map<String, Object> forAccount(String address, Map<Row, Row> rewards, List<Row> candidates,
                                       long indexedThrough) {
            String direction = address.equals(from) ? (address.equals(to) ? "자기 전송" : "보냄") : "받음";
            String action = from.equals(ZERO) ? "mint" : to.equals(ZERO) ? "burn" : "transfer";
            Map<String, Object> result = new LinkedHashMap<>(Map.of("timestamp", time.toString(),
                    "direction", direction, "action", action, "tokenId", Long.toString(token),
                    "transactionUrl", "https://basescan.org/tx/" + hash));
            if (direction.equals("보냄") && to.equals(SPIN)) {
                result.put("action", "spin");
                if (indexedThrough < time.getEpochSecond() + SPIN_REWARD_MAX_SECONDS) {
                    result.put("spinOutcome", "pending");
                    return result;
                }
                Row reward = rewards.entrySet().stream().filter(entry -> sameLog(entry.getKey()))
                        .map(Map.Entry::getValue).findFirst().orElse(null);
                if (reward != null) {
                    result.put("spinOutcome", "success");
                    result.put("rewardTokenId", Long.toString(reward.token()));
                    result.put("rewardTransactionUrl", "https://basescan.org/tx/" + reward.hash());
                } else {
                    boolean ambiguous = candidates.stream().anyMatch(candidate -> candidate.from().equals(ZERO)
                            && couldReward(candidate));
                    result.put("spinOutcome", ambiguous ? "unknown" : "fail");
                }
            } else if (action.equals("mint") && rewards.entrySet().stream().anyMatch(entry ->
                    entry.getValue().sameLog(this)
                            && indexedThrough >= entry.getKey().time().getEpochSecond() + SPIN_REWARD_MAX_SECONDS)) {
                result.put("action", "spin-reward");
            } else if (action.equals("transfer") && reciprocal && !from.equals(SPIN) && !to.equals(SPIN)) {
                result.put("action", "exchange");
            }
            return result;
        }
    }
}
