-- 기동이 중간에 끊기면 표만 남고 Flyway 기록은 실패로 남는다.
-- repair가 실패 기록을 지운 뒤 같은 스크립트를 다시 실행하므로, 있는 표는 건너뛴다.
CREATE TABLE IF NOT EXISTS media_fancam_channel (
    channel_id VARCHAR(64) NOT NULL PRIMARY KEY
);

INSERT IGNORE INTO media_fancam_channel (channel_id)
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
