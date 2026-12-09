-- Base serial estimation & collection holdings support (no ALTER on 19.6M-row objekt_observed_token)
CREATE INDEX idx_base_transfer_token ON base_objekt_transfer (token_id, block_number, log_index);

CREATE TABLE IF NOT EXISTS cosmo_user_cache (
    address VARCHAR(42) NOT NULL PRIMARY KEY,
    nickname VARCHAR(120) NOT NULL,
    profile_image_url VARCHAR(500) NOT NULL DEFAULT '',
    updated_at_ms BIGINT NOT NULL,
    INDEX idx_cosmo_user_cache_nickname (nickname)
);

CREATE TABLE IF NOT EXISTS base_wallet_snapshot (
    address VARCHAR(42) NOT NULL PRIMARY KEY,
    from_block BIGINT NOT NULL,
    through_block BIGINT NOT NULL,
    synced_at_ms BIGINT NOT NULL
);

CREATE TABLE IF NOT EXISTS base_wallet_snapshot_token (
    address VARCHAR(42) NOT NULL,
    token_id BIGINT NOT NULL,
    block_number BIGINT NOT NULL,
    log_index INT NOT NULL,
    received_at_ms BIGINT NOT NULL,
    PRIMARY KEY (address, token_id)
);
