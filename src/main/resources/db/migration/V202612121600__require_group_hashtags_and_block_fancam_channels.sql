CREATE TABLE media_fancam_channel (
    channel_id VARCHAR(64) NOT NULL PRIMARY KEY
);

INSERT INTO media_fancam_channel (channel_id)
SELECT DISTINCT channel_id
FROM media
WHERE channel_id IS NOT NULL
  AND channel_id <> ''
  AND channel_id <> 'UCJnL-TBcsYrF2SLs7tmiC8Q'
  AND (
      LOWER(media_title) LIKE '%fancam%'
      OR media_title LIKE '%팬캠%'
      OR LOWER(description) LIKE '%fancam%'
      OR description LIKE '%팬캠%'
  );

INSERT INTO media_external_review (media_id, retry_at, target_tab)
SELECT id, CURRENT_TIMESTAMP, tab
FROM media
WHERE admin_classified = FALSE
ON DUPLICATE KEY UPDATE retry_at = CURRENT_TIMESTAMP, target_tab = tab;
