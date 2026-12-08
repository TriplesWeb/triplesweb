-- 기동이 중간에 끊기면 표만 남고 Flyway 기록은 실패로 남는다.
-- repair가 실패 기록을 지운 뒤 같은 스크립트를 다시 실행하므로, 있는 표와 행은 유지한다.
CREATE TABLE IF NOT EXISTS media_nav_meta (
    id INT NOT NULL PRIMARY KEY,
    ready BOOLEAN NOT NULL
);

-- 운영 표에는 기본값 없는 subsections_classified가 이미 있을 수 있다.
-- 그 상태에서 (id, ready)만 넣으면 MariaDB 1364로 기동이 멈춘다.
ALTER TABLE media_nav_meta
    ADD COLUMN IF NOT EXISTS subsections_classified BOOLEAN NOT NULL DEFAULT FALSE;

ALTER TABLE media_nav_meta
    MODIFY subsections_classified BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS media_nav_tab (
    tab_key VARCHAR(32) NOT NULL PRIMARY KEY,
    label VARCHAR(80) NOT NULL,
    sort_order INT NOT NULL,
    sub_param VARCHAR(32) NULL,
    span_class VARCHAR(80) NULL,
    group_label VARCHAR(80) NULL
);

CREATE TABLE IF NOT EXISTS media_nav_subsection (
    tab_key VARCHAR(32) NOT NULL,
    sub_key VARCHAR(32) NOT NULL,
    label VARCHAR(80) NOT NULL,
    sort_order INT NOT NULL,
    PRIMARY KEY (tab_key, sub_key),
    CONSTRAINT fk_media_nav_sub_tab FOREIGN KEY (tab_key) REFERENCES media_nav_tab (tab_key) ON DELETE CASCADE
);

INSERT INTO media_nav_meta (id, ready, subsections_classified)
SELECT 1, TRUE, FALSE
WHERE NOT EXISTS (SELECT 1 FROM media_nav_meta WHERE id = 1);

INSERT INTO media_nav_tab (tab_key, label, sort_order, sub_param, span_class, group_label)
SELECT seed.tab_key, seed.label, seed.sort_order, seed.sub_param, seed.span_class, seed.group_label
FROM (
    SELECT 'mv' AS tab_key, 'MV' AS label, 1 AS sort_order, CAST(NULL AS VARCHAR(32)) AS sub_param, CAST(NULL AS VARCHAR(80)) AS span_class, CAST(NULL AS VARCHAR(80)) AS group_label
    UNION ALL SELECT 'signal', 'SIGNAL', 2, 'era', 'media-era-tabs media-subtabs', 'SIGNAL 시기'
    UNION ALL SELECT 'behind', '비하인드', 3, NULL, NULL, NULL
    UNION ALL SELECT 'secret', '시크릿베이스', 4, 'sub', 'media-subtabs', '시크릿베이스 시즌'
    UNION ALL SELECT 'shorts', 'Shorts & 릴스', 5, 'shortsCategory', 'media-shorts-tabs media-subtabs', 'Shorts 분류'
    UNION ALL SELECT 'music', '음방', 6, 'sub', 'media-subtabs', '음방 방송'
    UNION ALL SELECT 'fancam', '직캠', 7, 'sub', 'media-subtabs', '직캠 분류'
    UNION ALL SELECT 'contents', '기타 콘텐츠', 8, 'sub', 'media-subtabs', '기타 콘텐츠 분류'
    UNION ALL SELECT 'external', '외부 콘텐츠', 9, 'sub', 'media-subtabs', '외부 콘텐츠 분류'
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM media_nav_tab existing WHERE existing.tab_key = seed.tab_key
);

INSERT INTO media_nav_subsection (tab_key, sub_key, label, sort_order)
SELECT seed.tab_key, seed.sub_key, seed.label, seed.sort_order
FROM (
    SELECT 'signal' AS tab_key, 'gapyeong' AS sub_key, '가평 HAUS' AS label, 1 AS sort_order
    UNION ALL SELECT 'signal', 'tokyo', '도쿄 HAUS', 2
    UNION ALL SELECT 'signal', 'seongsu', '성수/여의도/남산', 3
    UNION ALL SELECT 'signal', 'allHaus', '모두 HAUS', 4
    UNION ALL SELECT 'signal', 'debut24', '24명 데뷔 이후', 5
    UNION ALL SELECT 'secret', 's1', '시즌1', 1
    UNION ALL SELECT 'secret', 's2', '시즌2', 2
    UNION ALL SELECT 'shorts', 'collaboration', '챌린지 품앗이', 1
    UNION ALL SELECT 'shorts', 'challenge', '챌린지', 2
    UNION ALL SELECT 'shorts', 'signal-preview', '시그널 미리보기', 3
    UNION ALL SELECT 'music', 'theshow', '더쇼', 1
    UNION ALL SELECT 'music', 'showchamp', '쇼챔', 2
    UNION ALL SELECT 'music', 'mcountdown', '엠카', 3
    UNION ALL SELECT 'music', 'musicbank', '뮤뱅', 4
    UNION ALL SELECT 'music', 'musiccore', '음중', 5
    UNION ALL SELECT 'music', 'inkigayo', '인가', 6
    UNION ALL SELECT 'music', 'other', '기타', 7
    UNION ALL SELECT 'fancam', 'group', '단체', 1
    UNION ALL SELECT 'fancam', 'solo', '개인', 2
    UNION ALL SELECT 'contents', 'teaser', '티저', 1
    UNION ALL SELECT 'contents', 'clip', '클립', 2
    UNION ALL SELECT 'contents', 'live', '라이브', 3
    UNION ALL SELECT 'contents', 'cover', '커버곡', 4
    UNION ALL SELECT 'contents', 'other', '기타', 5
    UNION ALL SELECT 'external', 'chaeyeon', '채연 유튜브', 1
    UNION ALL SELECT 'external', 'badge', '배지전쟁', 2
    UNION ALL SELECT 'external', 'hayeon', '하연 유튜브', 3
    UNION ALL SELECT 'external', 'guest', '게스트', 4
) seed
WHERE NOT EXISTS (
    SELECT 1 FROM media_nav_subsection existing
    WHERE existing.tab_key = seed.tab_key AND existing.sub_key = seed.sub_key
);
