ALTER TABLE media
    MODIFY COLUMN youtube_id VARCHAR(32) NULL,
    ADD COLUMN IF NOT EXISTS provider VARCHAR(16) NOT NULL DEFAULT 'YOUTUBE',
    ADD COLUMN IF NOT EXISTS provider_post_id VARCHAR(64) CHARACTER SET ascii COLLATE ascii_bin NULL,
    ADD COLUMN IF NOT EXISTS source_url VARCHAR(512) NULL,
    ADD UNIQUE INDEX IF NOT EXISTS uk_media_provider_post (provider, provider_post_id);
