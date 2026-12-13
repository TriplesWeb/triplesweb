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
