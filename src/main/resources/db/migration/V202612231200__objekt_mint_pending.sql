CREATE TABLE IF NOT EXISTS objekt_mint_pending (
    chain_id VARCHAR(32) NOT NULL,
    contract CHAR(42) NOT NULL,
    token_id VARCHAR(78) NOT NULL,
    block_number BIGINT NOT NULL,
    log_index INT NOT NULL,
    tx_hash CHAR(66) NOT NULL,
    block_timestamp BIGINT NULL,
    attempts INT NOT NULL DEFAULT 0,
    next_attempt_ms BIGINT NOT NULL DEFAULT 0,
    PRIMARY KEY (chain_id, contract, token_id),
    KEY idx_objekt_mint_pending_order (chain_id, contract, block_number, log_index)
);
