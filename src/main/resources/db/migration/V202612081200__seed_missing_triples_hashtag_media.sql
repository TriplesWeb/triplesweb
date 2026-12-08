-- 제목 또는 설명에 한글 해시태그 #트리플에스 가 있고, 채널 구독자가 1만 이상인 영상이다.
-- 검색 결과에 이미 있는 영상은 건너뛴다. curated_external 로 표시해 다음 수집에서 빠지지 않게 한다.
CREATE TEMPORARY TABLE tmp_missing_triples_hashtag (
    youtube_id VARCHAR(32) NOT NULL PRIMARY KEY,
    channel_id VARCHAR(64) NOT NULL,
    title VARCHAR(255) NOT NULL,
    duration VARCHAR(32) NOT NULL,
    views BIGINT NOT NULL,
    published_on DATE NOT NULL,
    artist_names VARCHAR(240) NOT NULL
) DEFAULT CHARSET=utf8mb4;

INSERT INTO tmp_missing_triples_hashtag (youtube_id, channel_id, title, duration, views, published_on, artist_names) VALUES
    ('lwYYfgNdP3k', 'UCoRXPcv8XK5fAplLbk9PTww', '[퇴근길 LIVE 4K] 퇴근의 새로운 Generation을 가져온 우리플에스(tripleS AAA) 퇴근길 현장!👼', '2:58', 14602, '2022-11-21', ''),
    ('TiI_Cc-lnlk', 'UCPde4guD9yFBRzkxk2PatoA', '[덕질캡처용♥CLEAN] 트리플에스 - 논 스케일 (tripleS - Non Scale) l #쇼챔피언 l EP.518', '3:44', 69286, '2024-05-27', ''),
    ('GCx6Php-83w', 'UC-oZBYC-XXCMde-13YjyD2g', '[전참시] ''45인승 대형버스''로 스케줄 소화하는 걸그룹 트리플에스 MBC240713방송', '24:08', 1034325, '2024-07-15', ''),
    ('mIdqSqx87TQ', 'UCtfyAiqf095_0_ux8ruwGfA', '[EN] 스쿨어택 사상 최다 멤버?! 고등학교 뿌시고 온 트리플에스의 역대급 스케일 무대! 🔫 [쏜다 - 트리플에스 편]', '17:03', 274585, '2024-09-24', ''),
    ('bRst4v0Ha_0', 'UCR5cyf8hncN_AaQPfmvmlgA', '[선공개] 트리플에스 - Rising [불후의 명곡2 전설을 노래하다/Immortal Songs 2] | KBS 방송', '3:05', 116948, '2024-10-04', ''),
    ('ACk8n1z3P6M', 'UCR5cyf8hncN_AaQPfmvmlgA', '트리플에스 – Girls Never Die [불후의 명곡2 전설을 노래하다/Immortal Songs 2] | KBS 241005 방송', '4:30', 275948, '2024-10-05', ''),
    ('FoFwp5GpBEc', 'UCpBlDSUyOpP1WqWVJxZpGLg', '[#MMA2024] tripleS (트리플에스) - 1theK 글로벌 아이콘 수상소감 | #tripleS #트리플에스 #MMA2024 #MMA', '3:35', 78434, '2024-11-30', ''),
    ('Y3Wcm5qF8Us', 'UCeLPm9yH_a_QH8n6445G-Ow', 'Girls Never Die - tripleS (트리플에스) [2024 KBS 가요대축제 글로벌 페스티벌] | KBS 241220 방송', '4:35', 266069, '2024-12-20', ''),
    ('E8sH7YS4-x0', 'UCmzvtlpNUKJTlrLCph6s3iw', 'tripleS(트리플에스)  - Intro + Girls Never Die (Master Ver.) | 32주년 한터뮤직어워즈 2024', '4:31', 43888, '2025-02-25', ''),
    ('qYm5m7VSXvM', 'UChG-8YiTBjtjN_ez7T30a6g', 'tripleS(트리플에스) ‘Black Soul Dress’ | Performance | Off The Stage | 4K', '4:29', 1114317, '2025-04-26', ''),
    ('N7yCWDMi57o', 'UCTORxLkxhENk8fO1izDmpgw', '트리플에스(tripleS), 24인 완전체 총출동 ''예쁜 애 옆에 예쁜 애들'' tripleS Group photo for 24 people [비하인드] #트리플에스 #tripleS', '2:32', 478, '2025-05-12', ''),
    ('m1CpGQt-Vkk', 'UCFZtvzOimN129PX7Gv3pPaw', '𝑷𝒍𝒂𝒚𝒍𝒊𝒔𝒕 암흑청춘 | 트리플에스 플레이리스트', '18:03', 86999, '2025-05-16', ''),
    ('4kEos3cvMWA', 'UC5BMQOsAB8hKUyHu9KI6yig', 'Are You Alive - tripleSトリプルエス 트리플에스 [Music Bank] | KBS WORLD TV 250523', '3:37', 44012, '2025-05-23', ''),
    ('0ga4dK5RiXo', 'UC5BMQOsAB8hKUyHu9KI6yig', '[🌎ENG Lyrics] tripleS (트리플에스) - Are You Alive | KBS WORLD TV 250530', '3:19', 38243, '2025-06-04', ''),
    ('Gq0DyrSJL_k', 'UCvwD7kOfqRP0O6i7DW6p3rw', 'tripleS 트리플에스 ''Cameo Love'' Official Audio', '2:36', 6201, '2025-11-24', ''),
    ('wGl6VZUtTxM', 'UCe52oeb7Xv_KaJsEzcKXJJg', 'tripleS (트리플에스).zip 📂 Generation부터 Christmas Alone까지 | Show! MusicCore', '31:35', 37655, '2025-12-04', ''),
    ('Trsl9FQPipk', 'UCTORxLkxhENk8fO1izDmpgw', '트리플에스 김유연·신위·정하연, 블루카펫 위 매력 폭발 ''너무 예쁘다''··· 2026FW서울패션위크 tripleS SFW [비하인드][4K] #트리플에스 #tripleS #SFW', '2:39', 584, '2026-02-04', '김유연,신위,정하연'),
    ('m16dAKv312I', 'UC2K3vjDDuRI3JWcvwIfefkQ', '[몰아보기] 트리플에스 - 주만사 EP.1~EP.12 (Full Ver.)', '2:33:19', 296, '2026-02-13', ''),
    ('zgsGMnp3QCA', 'UC5BMQOsAB8hKUyHu9KI6yig', '[COMEBACK] tripleS トリプルエス 트리플에스 - Baby Flower [Music Bank] | KBS WORLD TV 260605', '3:59', 58354, '2026-06-05', ''),
    ('nUTD5b6sVVg', 'UCAmff0euQRf6RwVlbB8PLMw', '[LIVE] tripleS (트리플에스) - Baby Flower | 두시탈출 컬투쇼', '3:15', 87256, '2026-06-07', ''),
    ('lEAYL_7kc5w', 'UCS_hnpJLQTvBkqALgapi_4g', '[안방1열 풀캠4K] 트리플에스 ''Sad Girls Schemin'''' (tripleS FullCam) @SBS Inkigayo 260607', '2:58', 14805, '2026-06-08', ''),
    ('bpDqrSlPWHQ', 'UC_vrqgb3YLoe2MYSJm2aO-A', 'Baby Flower - tripleS 트리플에스 [Music Bank] | KBS WORLD TV 260605', '3:59', 17002, '2026-06-12', ''),
    ('nTtJtg4AXuc', 'UC5BMQOsAB8hKUyHu9KI6yig', 'tripleS トリプルエス 트리플에스 - Sad Girls Schemin'' [Music Bank] | KBS WORLD TV 260612', '3:05', 49073, '2026-06-12', ''),
    ('UJfG4N2nQz0', 'UC5BMQOsAB8hKUyHu9KI6yig', 'tripleS トリプルエス 트리플에스 - Baby Flower [Music Bank] | KBS WORLD TV 260612', '3:48', 33187, '2026-06-12', ''),
    ('4qtb8oOymiU', 'UC5BMQOsAB8hKUyHu9KI6yig', '(Interview) Winner''s Ceremony - tripleS トリプルエス 트리플에스🏆 [Music Bank] | KBS WORLD TV 260612', '3:01', 47824, '2026-06-12', ''),
    ('VxyM8JOAPtU', 'UCe52oeb7Xv_KaJsEzcKXJJg', '[#직캠보고서🔍] #tripleS 전 분명 트리플에스 사녹 보러 왔는데 왜 꽃밭🌼에 있는 거죠? ㄴ 아주 정확히 도착하셨습니다. 음중 사전녹화 비하인드⏯️ (ENG/JPN SUB)', '39:23', 26315, '2026-06-19', ''),
    ('IU48v5tnw34', 'UC_vrqgb3YLoe2MYSJm2aO-A', 'Baby Flower - tripleS 트리플에스 [Music Bank] | KBS WORLD TV 260612', '3:48', 13379, '2026-06-19', ''),
    ('Tqoz25ENHrI', 'UCLzKdLArJQvW-D2dw6g5zAQ', '[4K] tripleS EYE CONTACT CAM :: 트리플에스 아이컨택캠 @ MUSIC BANK', '5:33', 6588, '2026-06-21', ''),
    ('Mdr8hw3tkpE', 'UC-oZBYC-XXCMde-13YjyD2g', '[전참시] 여고 수학여행인 줄 알았는데 트리플에스 지방 스케줄이었습니다  MBC250823방송 #전지적참견시점 #트리플에스', '36:03', 72047, '2026-06-25', ''),
    ('H2-F81-v8No', 'UCJBqBa1rBjefsNt_02ybHkA', '트리플에스, 편안한 꾸안꾸 패션에 꽃미소로 팬들 심장 완벽 저격 (KBS ''열린음악회'' 퇴근길) #tripleS #열린음악회 #트리플에스', '2:02', 3086, '2026-06-28', ''),
    ('DCePXR7NZIk', 'UCMZv5buY4V8qc4OYn90xfXg', '260628 지연 Ji Yeon트리플에스 tripleS💿Girls Never Die [8K 30P] 직캠 FANCAM | 부산원아시아페스티벌 | GalaxyMaru', '3:07', 45064, '2026-06-30', '지연'),
    ('ecxR8CwXKvg', 'UCGr_8whOtzqjgE1yEQcmWFw', '24인조 걸그룹. 트리플에스 소현과 모닝 러닝 후 커피 한잔 🏃🏻‍♂️☕️ tripleS', '34:29', 54360, '2026-07-14', ''),
    ('FqYLcwzve9Y', 'UCGq1Mc2P3lxcX4i0qfw5RQw', 'tripleS(트리플에스) - Girls Never Die | 2026 MyK FESTA | MyK Live DAY1', '3:11', 34091, '2026-08-13', ''),
    ('pK3EAjRoU8U', 'UC6BKT3iS9-2m6q3lEqz4a4Q', '트리플에스 나경 "깨어+Girls Never Die" 직캠 tripleS NaKyoung fancam 260909 성결대축제', '7:16', 125588, '2026-09-09', ''),
    ('70VLt5XCSnE', 'UCG1yCJ0i5iAH1lixElahYUw', '✨스페셜DJ 김유연 & 트리플에스 김수민 & 서다현 | 단체생활 비매너 참피언스리그 | 융텐 | 배성재의 텐 | 20260928', '1:31:44', 52265, '2026-09-28', '김유연,김수민,서다현'),
    ('WSGpKqRFnyU', 'UCIxkoptbMs72N2b6kzzZR9w', '트리플에스 콘서트 선공개 ''Andless'' / 2026 tripleS World Tour [ANDLESS] in Seoul Day2', '2:57', 13076, '2026-10-11', ''),
    ('U7YAHTkGLxU', 'UCY9QGuU9mBLBp_OCRNKeVSw', '트리플에스, 인천공항 출국 | tripleS Airport Departure', '2:39', 10021, '2026-10-22', ''),
    ('MIhFbeJH9Zc', 'UCyXJn8q5OhIumMo4759921Q', '#2026KGMA tripleS (트리플에스) - Peer + Baby Flower | ARTIST DAY', '4:14', 8115, '2026-11-10', ''),
    ('Ll9WsgLq00g', 'UCyB63TRow29xvz1n4En2U_g', 'tripleS (트리플에스) ''I Want You To Know'' 레전드 라이브 무대 | KPOP Studio Live Performance Version [4K]', '3:21', 1131, '2026-11-22', ''),
    ('71vcXGRirqo', 'UCyB63TRow29xvz1n4En2U_g', 'tripleS (트리플에스) ''Girls Capitalism'' [TripleS LOVElution] 2026 World Tour ANDLESS Fancam 261115', '3:36', 582, '2026-11-23', ''),
    ('FrPI7frB53s', 'UCW_KP4nBocZPJORoXEfn5RQ', '트리플에스 김채연 비수기 모음..실제참사', '1:01', 17996, '2026-12-02', '김채연'),
    ('_nC8FA4nLqk', 'UC6y6hbm6ryM6I4OTKhwqMaw', '트리플에스, 화면 꽉 채우는 예쁨… 출국길부터 비주얼 대잔치 💖 ㅣ tripleS / MTN STAR', '3:32', 10499, '2026-12-04', ''),
    ('QDrWB_vn4Hk', 'UCyXJn8q5OhIumMo4759921Q', '#2026KGMA #tripleS #트리플에스 | BACKSTAGE INTERVIEW (FULL)', '1:28', 587, '2026-12-06', '');

DELETE seed FROM tmp_missing_triples_hashtag seed
JOIN media m ON BINARY LOWER(m.youtube_id) = BINARY LOWER(seed.youtube_id);

INSERT INTO media (youtube_id, channel_id, tab, media_title, media_dur, view_count, published_on, sort_order, curated_external)
SELECT youtube_id, channel_id, 'external', title, duration, views, published_on,
       YEAR(published_on) * 10000 + MONTH(published_on) * 100 + DAY(published_on), TRUE
FROM tmp_missing_triples_hashtag;

INSERT INTO media_artist (media_id, artist_id)
SELECT m.id, a.artist_id
FROM tmp_missing_triples_hashtag seed
JOIN media m ON BINARY m.youtube_id = BINARY seed.youtube_id
JOIN artist a ON FIND_IN_SET(BINARY a.name, BINARY seed.artist_names) > 0;

DROP TEMPORARY TABLE tmp_missing_triples_hashtag;
