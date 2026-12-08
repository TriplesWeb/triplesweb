CREATE TABLE media_nav_meta (
    id INT NOT NULL PRIMARY KEY,
    ready BOOLEAN NOT NULL
);

CREATE TABLE media_nav_tab (
    tab_key VARCHAR(32) NOT NULL PRIMARY KEY,
    label VARCHAR(80) NOT NULL,
    sort_order INT NOT NULL,
    sub_param VARCHAR(32) NULL,
    span_class VARCHAR(80) NULL,
    group_label VARCHAR(80) NULL
);

CREATE TABLE media_nav_subsection (
    tab_key VARCHAR(32) NOT NULL,
    sub_key VARCHAR(32) NOT NULL,
    label VARCHAR(80) NOT NULL,
    sort_order INT NOT NULL,
    PRIMARY KEY (tab_key, sub_key),
    CONSTRAINT fk_media_nav_sub_tab FOREIGN KEY (tab_key) REFERENCES media_nav_tab (tab_key) ON DELETE CASCADE
);

INSERT INTO media_nav_meta (id, ready) VALUES (1, TRUE);

INSERT INTO media_nav_tab (tab_key, label, sort_order, sub_param, span_class, group_label) VALUES
    ('mv', 'MV', 1, NULL, NULL, NULL),
    ('signal', 'SIGNAL', 2, 'era', 'media-era-tabs media-subtabs', 'SIGNAL 시기'),
    ('behind', '비하인드', 3, NULL, NULL, NULL),
    ('secret', '시크릿베이스', 4, 'sub', 'media-subtabs', '시크릿베이스 시즌'),
    ('shorts', 'Shorts & 릴스', 5, 'shortsCategory', 'media-shorts-tabs media-subtabs', 'Shorts 분류'),
    ('music', '음방', 6, 'sub', 'media-subtabs', '음방 방송'),
    ('fancam', '직캠', 7, 'sub', 'media-subtabs', '직캠 분류'),
    ('contents', '기타 콘텐츠', 8, 'sub', 'media-subtabs', '기타 콘텐츠 분류'),
    ('external', '외부 콘텐츠', 9, 'sub', 'media-subtabs', '외부 콘텐츠 분류');

INSERT INTO media_nav_subsection (tab_key, sub_key, label, sort_order) VALUES
    ('signal', 'gapyeong', '가평 HAUS', 1),
    ('signal', 'tokyo', '도쿄 HAUS', 2),
    ('signal', 'seongsu', '성수/여의도/남산', 3),
    ('signal', 'allHaus', '모두 HAUS', 4),
    ('signal', 'debut24', '24명 데뷔 이후', 5),
    ('secret', 's1', '시즌1', 1),
    ('secret', 's2', '시즌2', 2),
    ('shorts', 'collaboration', '챌린지 품앗이', 1),
    ('shorts', 'challenge', '챌린지', 2),
    ('shorts', 'signal-preview', '시그널 미리보기', 3),
    ('music', 'theshow', '더쇼', 1),
    ('music', 'showchamp', '쇼챔', 2),
    ('music', 'mcountdown', '엠카', 3),
    ('music', 'musicbank', '뮤뱅', 4),
    ('music', 'musiccore', '음중', 5),
    ('music', 'inkigayo', '인가', 6),
    ('music', 'other', '기타', 7),
    ('fancam', 'group', '단체', 1),
    ('fancam', 'solo', '개인', 2),
    ('contents', 'teaser', '티저', 1),
    ('contents', 'clip', '클립', 2),
    ('contents', 'live', '라이브', 3),
    ('contents', 'cover', '커버곡', 4),
    ('contents', 'other', '기타', 5),
    ('external', 'chaeyeon', '채연 유튜브', 1),
    ('external', 'badge', '배지전쟁', 2),
    ('external', 'hayeon', '하연 유튜브', 3),
    ('external', 'guest', '게스트', 4);
