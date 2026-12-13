-- 빈 출연 채우기 상태만 만든다. 이번 배포는 이미 끝난 것으로 두어
-- 기존 영상, 멤버 선택, 탭, 속탭은 읽지도 고치지도 않는다.
CREATE TABLE IF NOT EXISTS media_cast_backfill_state (
    id INT NOT NULL PRIMARY KEY,
    frozen BOOLEAN NOT NULL,
    finished BOOLEAN NOT NULL
);

INSERT INTO media_cast_backfill_state (id, frozen, finished)
SELECT 1, TRUE, TRUE
WHERE NOT EXISTS (SELECT 1 FROM media_cast_backfill_state WHERE id = 1);

CREATE TABLE IF NOT EXISTS media_cast_backfill_target (
    youtube_id VARCHAR(32) NOT NULL PRIMARY KEY
);
