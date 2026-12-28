CREATE TABLE IF NOT EXISTS media_unit (
    media_id BIGINT NOT NULL,
    unit_id BIGINT NOT NULL,
    PRIMARY KEY (media_id, unit_id),
    INDEX idx_media_unit_unit_id (unit_id),
    CONSTRAINT fk_media_unit_media FOREIGN KEY (media_id) REFERENCES media(id) ON DELETE CASCADE
);
