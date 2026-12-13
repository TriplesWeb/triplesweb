-- 이미 올라온 영상 중 출연이 비어 있는 행만 한 번 채우기 위한 고정 목록.
-- 기동이 중간에 끊겨도 표는 남고, 다음 기동은 이 목록만 다시 본다.
CREATE TABLE IF NOT EXISTS media_cast_backfill_state (
    id INT NOT NULL PRIMARY KEY,
    frozen BOOLEAN NOT NULL,
    finished BOOLEAN NOT NULL
);

INSERT INTO media_cast_backfill_state (id, frozen, finished)
SELECT 1, FALSE, FALSE
WHERE NOT EXISTS (SELECT 1 FROM media_cast_backfill_state WHERE id = 1);

CREATE TABLE IF NOT EXISTS media_cast_backfill_target (
    youtube_id VARCHAR(32) NOT NULL PRIMARY KEY
);
