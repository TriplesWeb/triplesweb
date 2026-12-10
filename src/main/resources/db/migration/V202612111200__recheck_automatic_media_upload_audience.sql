INSERT INTO media_external_review (media_id, retry_at, target_tab)
SELECT id, CURRENT_TIMESTAMP, tab
FROM media
WHERE admin_classified = FALSE
ON DUPLICATE KEY UPDATE retry_at = CURRENT_TIMESTAMP;
