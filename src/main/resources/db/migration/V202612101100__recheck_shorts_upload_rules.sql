INSERT INTO media_external_review (media_id, retry_at, target_tab)
SELECT id, CURRENT_TIMESTAMP, 'shorts'
FROM media
WHERE tab = 'shorts'
ON DUPLICATE KEY UPDATE retry_at = CURRENT_TIMESTAMP, target_tab = 'shorts';
