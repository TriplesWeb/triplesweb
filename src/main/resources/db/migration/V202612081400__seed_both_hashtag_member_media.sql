-- 유튜브 상세 설명에 #트리플에스 와 #tripleS 가 함께 있고,
-- 제목과 설명에 각각 S1~S24 이름 또는 활동명이 있는 영상이다.
-- 채널 구독자와 영상 조회수는 모두 1만 이상이다.
-- 이미 있는 영상은 건너뛴다. curated_external 로 표시해 다음 수집에서 빠지지 않게 한다.
CREATE TEMPORARY TABLE tmp_both_hashtag_member_media (
    youtube_id VARCHAR(32) NOT NULL PRIMARY KEY,
    channel_id VARCHAR(64) NOT NULL,
    title VARCHAR(255) NOT NULL,
    duration VARCHAR(32) NOT NULL,
    views BIGINT NOT NULL,
    published_on DATE NOT NULL,
    artist_names VARCHAR(240) NOT NULL
) DEFAULT CHARSET=utf8mb4;

INSERT INTO tmp_both_hashtag_member_media (youtube_id, channel_id, title, duration, views, published_on, artist_names) VALUES
    ('AOxcrh1723I', 'UC5AvCi0P9NtXsdLfzzfXgJw', '20230802 배성재의 텐 with : 트리플에스 (김수민, 김나경) FULL.ver | 우리 똘똘 합니다', '1:31:21', 40894, '2023-08-02', '김수민,김나경'),
    ('2OySs_KQkt8', 'UC7dW-FuFzlMTht7E16wWExA', '[4K] 231011 트리플에스 (tripleS EVOLution) 데뷔 감격에 울어버린 코토네 직캠 (에볼루션 데뷔 쇼케이스) #트리플에스 #tripleS', '1:25', 17668, '2023-10-11', '코토네'),
    ('rNK9f9mLecU', 'UC5AvCi0P9NtXsdLfzzfXgJw', '20231016 배성재의 텐 with : 트리플 에스 유연, 박문성 (비연애 참피언스 리그) FULL.ver / 실명토크', '1:27:30', 50066, '2023-10-16', '정혜린,김채연,김유연,김나경,코토네,곽연지,마유'),
    ('a7EFtReZOv8', 'UC6BD5DA8qzt3c9qF419X83w', '231126 트리플에스 이지우 ''Invincible'' (tripleS Lee JiWoo Fancam) EVOLution 에볼루션 직캠 (위드뮤 팬사인회)(로운아트홀) by 쌈디', '3:18', 11021, '2023-11-29', '이지우'),
    ('szY8Dpip0m4', 'UC1rOT3z-8HaSUw3JDC2au6g', '[4k] tripleS(트리플에스) - Generation 나경 cam (240706 Girls Never Stop Fan concert)', '2:44', 31122, '2024-07-06', '김나경'),
    ('AMv1PPnc3l8', 'UCa2iidLe5Cs4UN1XlVMPKIw', '240802 #트리플에스 #tripleS #곽연지 #Kwak_YeonJi #Girls_Never_Die @울산 여름아놀자 #직캠 #fancam by #땀맨 #SweatMan', '3:11', 11386, '2024-08-18', '곽연지'),
    ('of1EN13b5H4', 'UCa2iidLe5Cs4UN1XlVMPKIw', '240802 #트리플에스 #tripleS #윤서연 #Yoon_SeoYeon #Girls’Capitalism @울산 여름아놀자 #직캠 #fancam by #땀맨 #SweatMan', '3:46', 11380, '2024-08-18', '윤서연'),
    ('EJnDKImYiF4', 'UC1rQlcqyynQ-_XLRZSAaREQ', 'tripleS(나경, 마유, 시온, 채원) ''Polaroid'' 녹음 메이킹', '3:01', 133920, '2024-11-15', '김나경,마유,박시온,김채원'),
    ('EnvbIF1fgdk', 'UCLvhr40dgoBcV4XBlOhauNw', 'tripleS (트리플에스) - PainDrop (by 서연, 지우, 유빈, 소현) (선의의 경쟁 OST) [Music Video]', '5:06', 155072, '2025-03-03', '윤서연,이지우,공유빈,박소현'),
    ('artOSoC3p5A', 'UCD0thlI0u85JXsFVQYtaD_g', '[4K] 250425 김채연 - Girls'' Capitalism | tripleS 목포 생활체육대축전', '3:40', 154142, '2025-04-25', '김채연'),
    ('4jRAYXEYca8', 'UCM3jwNRfl5-W8VzgT6DsaEQ', '[안방1열 직캠4K] 트리플에스 코토네 ''깨어'' (tripleS Kotone FanCam) @SBS Inkigayo 250518', '3:30', 10092, '2025-05-18', '코토네'),
    ('d2ucO5cAwlU', 'UCS_hnpJLQTvBkqALgapi_4g', 'tripleS 윤서연 "24명의 중심, ''깨어'' 있는게 기적" #순간뽀짝세상에이런아이돌이', '19:39', 70456, '2025-05-19', '윤서연'),
    ('VsQd70i5mzg', 'UChIgH6NybaNC_mkp4-gbX3A', '잔망루피 X tripleS 서연, 혜린, 유빈, 시온 ''PinkPower'' Official Teaser', '0:13', 48059, '2025-07-12', '윤서연,정혜린,공유빈,박시온'),
    ('Iu4qA8FrUz8', 'UChIgH6NybaNC_mkp4-gbX3A', '잔망루피 X tripleS 서연, 혜린, 유빈, 시온 ''PinkPower'' Official MV', '3:09', 1082192, '2025-07-16', '윤서연,정혜린,공유빈,박시온'),
    ('ucE4WaBRK8c', 'UCtOIa5jPzN7jetYvKeIZQ7A', '250923 트리플에스 김채연 직캠 ''깨어'' ''Girls'' Capitalism'' ''Non Scale'' ''Rising'' ''Girls Never Die'' @충남대학교', '22:22', 110270, '2025-09-23', '김채연'),
    ('yGivtk0j8ac', 'UCbQJiQNqAbki6aZ3p3vAeRg', '김채연 ChaeYeon tripleS 트리플에스 - Girls’ Capitalism + Love2Love 4K 세로 직캠 @250926 인덕대 축제', '6:56', 122307, '2025-09-28', '김채연'),
    ('KF0o3R4HzaU', 'UCbQJiQNqAbki6aZ3p3vAeRg', '곽연지 YeonJi tripleS 트리플에스 - FULL VER. 4K 세로 직캠 @251011 의령 리치리치 페스티벌', '22:06', 25249, '2025-10-11', '곽연지'),
    ('1fflJAm8g3k', 'UCX6rMyY82f__0ShNyCCv4JQ', '나경아 스트레스 많이 받을 거야 | 대체자 EP.01 | tripleS 나경', '12:19', 591542, '2026-01-30', '김나경'),
    ('JYbMbsHisQw', 'UCeLPm9yH_a_QH8n6445G-Ow', '[리무진서비스] EP.202 트리플에스 서다현 | tripleS Seo Dahyun | Girls Never Die, 그런 밤 (Some Nights), 물의 여행, UGLY', '31:14', 105185, '2026-02-17', '서다현'),
    ('NH8w1M9huwc', 'UCtfyAiqf095_0_ux8ruwGfA', '아이돌의 바쁜 일정 속 뜨겁게 달궈지며 원기 회복한♨️ tripleS 채연 서연 [성수기 EP.27] | 쑥뜸 | 효소찜질 | 리커버리노믹스', '18:05', 705734, '2026-03-13', '윤서연,김채연'),
    ('CB6ZnCHw7DI', 'UCtfyAiqf095_0_ux8ruwGfA', '나폴리 맛피아가 트리플에스를 위해 만든 봄 제철 음식🐙 [성수기 EP.29] | tripleS | 김채연 | 권성준 | 주꾸미', '27:06', 442626, '2026-03-27', '김채연'),
    ('SfkKAQPntXI', 'UCX6rMyY82f__0ShNyCCv4JQ', '알바생이 예쁘고 알바생이 예뻐요 | 대체자 EP.03 | tripleS 나경', '12:32', 1135017, '2026-03-27', '김나경'),
    ('LrpKTCzw4aU', 'UCtfyAiqf095_0_ux8ruwGfA', '천상여자 김지유 옷방👗 파묘하러 간 김채연 [성수기 EP.30] | 중고거래 | 아울렛 | 리커머스 리터러시', '23:42', 114742, '2026-04-03', '김채연'),
    ('tzcxbgJx8EY', 'UCbQJiQNqAbki6aZ3p3vAeRg', '정하연 HaYeon tripleS 트리플에스 - Q&A 4K 세로 직캠 @260405 tripleS Concerts', '3:31', 16113, '2026-04-06', '정하연'),
    ('WdjXNQ33xRQ', 'UCtfyAiqf095_0_ux8ruwGfA', '야장 끝판왕👊 김채연에게 인생 첫 소맥을 말아준 선민 삼촌 [성수기 EP.32] | tripleS | 김채연 | 이선민 | 야장', '28:59', 1272943, '2026-04-17', '김채연'),
    ('SDuhLOT8GNE', 'UCX6rMyY82f__0ShNyCCv4JQ', '얼마나 잘하고 싶은지 감도 안 옴 | 대체자 EP.04 | tripleS 나경', '13:50', 1111078, '2026-05-08', '김나경'),
    ('I3qhGxVLasI', 'UCn_T9wIiqniX99nxdLw_0OQ', 'INTP 배우 vs INTP 아이돌 | 서인국 & tripleS 김유연 [셀폰KODE]', '21:16', 602755, '2026-06-19', '김유연'),
    ('VHLs3NA0OiM', 'UCMZv5buY4V8qc4OYn90xfXg', '260628 지연 Ji Yeon트리플에스 tripleS💿Sad Girls Schemin [8K 30P] 직캠 FANCAM | 부산원아시아페스티벌 | GalaxyMaru', '3:04', 10695, '2026-06-30', '지연'),
    ('WNi6uG8uTaE', 'UCMZv5buY4V8qc4OYn90xfXg', '260628 정하연 Jeong HaYeon 트리플에스 tripleS💿깨어(Are You Alive) [8K 30P] 직캠 FANCAM | 부산원아시아페스티벌 | GalaxyMaru', '3:10', 57950, '2026-06-30', '정하연'),
    ('k39NyblRyHE', 'UCD0thlI0u85JXsFVQYtaD_g', '[4K] 260725 tripleS 김채연 - Baby Flower | 2026 두두썸동', '3:07', 11884, '2026-07-25', '김채연'),
    ('mF58Wt47JXU', 'UC1rOT3z-8HaSUw3JDC2au6g', '[4k] tripleS 곽연지 - 두두썸동 축제 fancam │260725 두두썸동', '15:17', 11153, '2026-07-25', '곽연지'),
    ('yi12lOpB2cU', 'UCX6rMyY82f__0ShNyCCv4JQ', '대체자에 누가 돌아왔~게 | 대체자 EP.05 | tripleS 나경', '14:30', 1657541, '2026-08-04', '김나경'),
    ('3CHYY50AobQ', 'UCMZv5buY4V8qc4OYn90xfXg', '260808 김채연 Kim Chae Yeon 트리플에스 tripleS💿Non Scale[8K 30P] 직캠 FANCAM | 홍천 오션월드 | GalaxyMaru', '3:26', 94651, '2026-08-09', '김채연'),
    ('1S7Q1xO2_Rg', 'UCMZv5buY4V8qc4OYn90xfXg', '260808 김채연 Kim Chae Yeon 트리플에스 tripleS💿Love2Love [8K 30P] 직캠 FANCAM | 홍천 오션월드 | GalaxyMaru', '3:04', 189160, '2026-08-11', '김채연'),
    ('bze5bt2K6uE', 'UCMZv5buY4V8qc4OYn90xfXg', '260808 김채연 Kim Chae Yeon 트리플에스 tripleS💿Girls Never Die [8K 30P] 직캠 FANCAM | 홍천 오션월드 | GalaxyMaru', '3:05', 102966, '2026-08-11', '김채연'),
    ('3eCh45j6k-I', 'UCD0thlI0u85JXsFVQYtaD_g', '[4K] 260909 tripleS 김나경 - 깨어 (Are You Alive) | 성결대학교 2026 영암축전 ARCHIVE', '3:06', 17040, '2026-09-09', '김나경'),
    ('ProeDIXMfHg', 'UCbQJiQNqAbki6aZ3p3vAeRg', '주빈 JooBin tripleS 트리플에스 - Rising + Love2Love 4K 세로 직캠 @260909 성결대 축제', '5:55', 12232, '2026-09-09', '주빈'),
    ('UWj016GIohQ', 'UCD0thlI0u85JXsFVQYtaD_g', '[4K] 260910 트리플에스 지연 - 깨어 (Are You Alive) | 2026 서울과학기술대학교 축제', '3:07', 39180, '2026-09-10', '지연'),
    ('Uo8hNy5XUHk', 'UCD0thlI0u85JXsFVQYtaD_g', '[4K] 260910 트리플에스 김유연 - Baby Flower | 2026 서울과학기술대학교 축제', '3:07', 16826, '2026-09-10', '김유연'),
    ('-MslKIsHrEs', 'UCCiiNOwUFXlqHXWxvOeBOgw', '260917 트리플에스(tripleS) 린 - 깨어 (Are You Alive) / 국립공주대학교 천안캠퍼스 축제', '3:14', 17028, '2026-09-17', '윤서연,정혜린,김유연,코토네,곽연지,마유,린,김채원'),
    ('LW0nyTCtzZY', 'UCq4UtAnO-6zloCOhdjY34hA', '260917 트리플에스 Triples 곽연지 Kwak YeonJi : 깨어 (Are You Alive) 직캠 @ 공주대 천안캠퍼스 / Plumia2 (4K 60p)', '3:12', 18625, '2026-09-17', '곽연지'),
    ('JUxw3X2JdS4', 'UC1rOT3z-8HaSUw3JDC2au6g', '[4k] tripleS - 정하연 fancam(baby flower, rising, Love 2 Love, 깨어, girls never die) │260920 안양춤축제', '22:30', 29547, '2026-09-20', '정하연'),
    ('ODUGSy_Gw94', 'UCCiiNOwUFXlqHXWxvOeBOgw', '260920 트리플에스(tripleS) 박소현 - Baby Flower / 안양춤축제', '3:12', 55324, '2026-09-20', '윤서연,정혜린,김채연,코토네,박소현,정하연,박시온,김채원'),
    ('hbn1MgqX6X4', 'UChNHHIb_CsB1x_u38HPVatw', '[4K CAM] 260920 트리플에스 김채연 tripleS Kim ChaeYeon ''Rising'' 직캠', '2:37', 11938, '2026-09-20', '김채연'),
    ('tWKqgpsOLjI', 'UChNHHIb_CsB1x_u38HPVatw', '[4K CAM] 260920 트리플에스 박소현 tripleS Park SoHyun ''Girls Never Die'' 직캠', '3:15', 39320, '2026-09-20', '박소현'),
    ('Kk3qvXkjsF8', 'UCMZv5buY4V8qc4OYn90xfXg', '260920 소현 So Hyun 트리플에스 tripleS💿Girls Never Die [8K 30P] 직캠 FANCAM | 안양춤축제 | GalaxyMaru', '3:09', 29377, '2026-09-24', '박소현'),
    ('Mw6pBsWMepo', 'UCDuXDrmYuHZNqtdkBHas4AQ', '아이돌이었던 내가 이세계 건축 마스터?!💫 (feat.트리플에스 유연) | 나의 이세계 건축기 EP.1', '14:58', 191263, '2026-10-01', '김유연'),
    ('-QFa9zHQ-tw', 'UC4i3FiN_gez6yni5x16qQJQ', '[tripleS(트리플에스)] 261010 ANDLESS in Seoul: ANDLESS - JiYeon 지연 FANCAM 직캠', '2:45', 14193, '2026-10-10', '지연'),
    ('363jxQQIM78', 'UC1rOT3z-8HaSUw3JDC2au6g', '[4k] tripleS - 박소현 Psycho(원곡: Red Velvet)│261010 ANDLESS IN SEOUL', '3:41', 12252, '2026-10-10', '박소현'),
    ('5AgT9eGLIog', 'UC4i3FiN_gez6yni5x16qQJQ', '[tripleS(트리플에스)] 261010 ANDLESS in Seoul: Psycho (Red Velvet Cover) - JiYeon 지연 FANCAM 직캠', '3:26', 27627, '2026-10-10', '지연'),
    ('CK3GeKwRams', 'UC4i3FiN_gez6yni5x16qQJQ', '[tripleS(트리플에스)] 261010 ANDLESS in Seoul: 누난 너무 예뻐 (SHINee Cover) - KwakYeonJi 곽연지 FANCAM 직캠', '3:30', 13379, '2026-10-10', '곽연지'),
    ('Zs6370eWHu0', 'UC1rOT3z-8HaSUw3JDC2au6g', '[4k] tripleS - 정하연 Sad Girls Schemin''│261010 ANDLESS IN SEOUL', '3:01', 77708, '2026-10-10', '정하연'),
    ('s64glQKcuRA', 'UC1rOT3z-8HaSUw3JDC2au6g', '[4k] tripleS - 정하연 깨어 (Are You Alive)│261010 ANDLESS IN SEOUL', '3:46', 27981, '2026-10-10', '정하연'),
    ('vm_5DbZXY_s', 'UCbQJiQNqAbki6aZ3p3vAeRg', '정혜린 HyeRin tripleS 트리플에스 - Andless 4K 세로 직캠 @261011 tripleS World Tour', '3:01', 13925, '2026-10-11', '정혜린'),
    ('f7ELXCjw35M', 'UC4i3FiN_gez6yni5x16qQJQ', '[tripleS(트리플에스)] 261010 ANDLESS in Seoul: Girls Never Die - JiYeon 지연 FANCAM 직캠', '3:25', 97475, '2026-10-12', '김나경,곽연지,지연'),
    ('rSOx_srtblk', 'UC1rOT3z-8HaSUw3JDC2au6g', '[4k] tripleS - 정하연 Andless│261011 ANDLESS IN SEOUL', '2:56', 11170, '2026-10-15', '정하연'),
    ('8NltOZWOsV0', 'UCue-teI3C_cR8JOXdkw9VLQ', '📞tripleS 박시온 – 미리보기 Preview | 여보세요? Hello? EP.27', '1:07', 10465, '2026-11-27', '박시온'),
    ('b9DR2yQ3tVY', 'UCue-teI3C_cR8JOXdkw9VLQ', '📞tripleS 박시온 – Cameo Love | 여보세요? Hello? EP.27', '2:45', 14878, '2026-12-02', '박시온');

DELETE seed FROM tmp_both_hashtag_member_media seed
JOIN media m ON BINARY LOWER(m.youtube_id) = BINARY LOWER(seed.youtube_id);

INSERT INTO media (youtube_id, channel_id, tab, media_title, media_dur, view_count, published_on, sort_order, curated_external)
SELECT youtube_id, channel_id, 'external', title, duration, views, published_on,
       YEAR(published_on) * 10000 + MONTH(published_on) * 100 + DAY(published_on), TRUE
FROM tmp_both_hashtag_member_media;

INSERT INTO media_artist (media_id, artist_id)
SELECT m.id, a.artist_id
FROM tmp_both_hashtag_member_media seed
JOIN media m ON BINARY m.youtube_id = BINARY seed.youtube_id
JOIN artist a ON FIND_IN_SET(BINARY a.name, BINARY seed.artist_names) > 0;

DROP TEMPORARY TABLE tmp_both_hashtag_member_media;
