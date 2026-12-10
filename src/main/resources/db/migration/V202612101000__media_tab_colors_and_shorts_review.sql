ALTER TABLE media_nav_tab ADD COLUMN IF NOT EXISTS color VARCHAR(7) NOT NULL DEFAULT '#00F5D4';
ALTER TABLE media_nav_subsection ADD COLUMN IF NOT EXISTS color VARCHAR(7) NOT NULL DEFAULT '#00F5D4';

ALTER TABLE media_external_review ADD COLUMN IF NOT EXISTS target_tab VARCHAR(32) NOT NULL DEFAULT 'external';

INSERT INTO media_external_review (media_id, retry_at, target_tab)
SELECT id, CURRENT_TIMESTAMP, 'shorts'
FROM media
WHERE tab = 'shorts'
ON DUPLICATE KEY UPDATE retry_at = CURRENT_TIMESTAMP, target_tab = 'shorts';
