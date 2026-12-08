CREATE TABLE base_objekt_transfer_cursor (
    id TINYINT NOT NULL PRIMARY KEY,
    next_block BIGINT NOT NULL,
    indexed_through BIGINT NOT NULL
);

INSERT INTO base_objekt_transfer_cursor (id, next_block, indexed_through) VALUES (1, 0, 0);

CREATE TABLE base_objekt_transfer (
    block_number BIGINT NOT NULL,
    log_index INT NOT NULL,
    tx_hash CHAR(66) NOT NULL,
    token_id BIGINT NOT NULL,
    from_address CHAR(42) NOT NULL,
    to_address CHAR(42) NOT NULL,
    block_timestamp BIGINT NOT NULL,
    PRIMARY KEY (block_number, log_index),
    UNIQUE KEY uk_base_transfer_tx_log (tx_hash, log_index),
    KEY idx_base_transfer_from (from_address, block_number, log_index),
    KEY idx_base_transfer_to (to_address, block_number, log_index)
);
