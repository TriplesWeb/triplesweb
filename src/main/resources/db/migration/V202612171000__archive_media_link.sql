CREATE TABLE archive_media_link (
    lower_archive_id BIGINT NOT NULL,
    higher_archive_id BIGINT NOT NULL,
    x_post_id VARCHAR(20) NOT NULL,
    PRIMARY KEY (lower_archive_id, higher_archive_id),
    INDEX idx_archive_media_link_higher (higher_archive_id),
    CONSTRAINT chk_archive_media_link_order CHECK (lower_archive_id < higher_archive_id),
    CONSTRAINT fk_archive_media_link_lower FOREIGN KEY (lower_archive_id) REFERENCES archive(id) ON DELETE CASCADE,
    CONSTRAINT fk_archive_media_link_higher FOREIGN KEY (higher_archive_id) REFERENCES archive(id) ON DELETE CASCADE
);
