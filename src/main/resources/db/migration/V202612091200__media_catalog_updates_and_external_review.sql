ALTER TABLE media ADD COLUMN IF NOT EXISTS admin_classified BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE media ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;

CREATE TABLE IF NOT EXISTS media_removal (
    youtube_id VARCHAR(32) NOT NULL PRIMARY KEY
);

CREATE TABLE IF NOT EXISTS media_external_review (
    media_id BIGINT NOT NULL PRIMARY KEY,
    retry_at TIMESTAMP NOT NULL,
    INDEX idx_media_external_review_retry (retry_at, media_id)
);

INSERT INTO media_external_review (media_id, retry_at)
SELECT id, CURRENT_TIMESTAMP
FROM media
WHERE tab = 'external'
  AND NOT EXISTS (SELECT 1 FROM media_external_review WHERE media_id = media.id);
