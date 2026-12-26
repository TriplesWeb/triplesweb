package com.example.triplesweb.controller;

import com.example.triplesweb.navigation.SiteNavigation;
import com.example.triplesweb.service.SiteSearchService;
import com.example.triplesweb.service.StaticAssetVersionService;
import com.samskivert.mustache.Mustache;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class HomeSearchPagesFixtureTest {

    private record FixtureMember(int number, String name, String color) {
        SiteSearchService.UnitArtist toUnitArtist() {
            return new SiteSearchService.UnitArtist(name, "/images/artist/bite/" + number + ".png",
                    "/about/members?tab=member-" + number, color);
        }
    }

    private static final List<FixtureMember> MEMBERS = List.of(
            new FixtureMember(1, "윤서연", "#22aeff"),
            new FixtureMember(2, "정혜린", "#9200ff"),
            new FixtureMember(3, "이지우", "#fff800"),
            new FixtureMember(4, "김채연", "#98f21d"),
            new FixtureMember(5, "김유연", "#db0c74"),
            new FixtureMember(6, "김수민", "#fc83a4"),
            new FixtureMember(7, "김나경", "#6799a0"),
            new FixtureMember(8, "공유빈", "#ffe3e2"),
            new FixtureMember(9, "카에데", "#ffc935"),
            new FixtureMember(10, "서다현", "#ff9ad6"),
            new FixtureMember(11, "코토네", "#ffde00"),
            new FixtureMember(12, "곽연지", "#5974ff"),
            new FixtureMember(13, "니엔", "#ff953f"),
            new FixtureMember(14, "박소현", "#1222b5"),
            new FixtureMember(15, "신위", "#d51313"),
            new FixtureMember(16, "마유", "#fe8e76"),
            new FixtureMember(17, "린", "#ac62b7"),
            new FixtureMember(18, "주빈", "#b7f54c"),
            new FixtureMember(19, "정하연", "#52d9bb"),
            new FixtureMember(20, "박시온", "#ff428a"),
            new FixtureMember(21, "김채원", "#c7a3e0"),
            new FixtureMember(22, "설린", "#7bba8d"),
            new FixtureMember(23, "서아", "#cff3ff"),
            new FixtureMember(24, "지연", "#ffab62")
    );

    private static List<SiteSearchService.UnitArtist> roster(int... numbers) {
        return java.util.Arrays.stream(numbers)
                .mapToObj(n -> MEMBERS.get(n - 1).toUnitArtist())
                .toList();
    }

    @Test
    void writesHomeSearchAndHeaderFixturesFromRealTemplates() throws Exception {
        Path output = Path.of("build/home-search-pages");
        Files.createDirectories(output);
        var compiler = Mustache.compiler().defaultValue("").withLoader(name -> new InputStreamReader(
                new ClassPathResource("templates/" + name + ".mustache").getInputStream(), StandardCharsets.UTF_8));
        StaticAssetVersionService assets = new StaticAssetVersionService();
        Mustache.Lambda asset = (frag, out) -> out.write(assets.versionedUrl(frag.execute()));

        Map<String, Object> home = new HashMap<>();
        home.put("asset", asset);
        home.put("siteNavigation", SiteNavigation.PRIMARY);
        home.put("isHomePage", true);
        home.put("homeAlbumHero", Map.of("href", "/about/albums/14", "imageUrl", "/images/archive/folder-triples.png",
                "title", "LOVE&POP", "summary", "요약", "ctaLabel", "앨범 자세히 보기"));
        home.put("homeScheduleMonth", "2026-12");
        home.put("homeScheduleMonthLabel", "2026년 12월");
        home.put("homeScheduleToday", "2026-12-23");
        home.put("hasUpcomingSchedules", true);
        home.put("upcomingSchedules", List.of(
                upcoming("12.23 (수)", "오늘", "★ NXT 기념일", "유닛", "#00f5d4", "/schedule?date=2026-12-23"),
                upcoming("1.8 (금)", "D-16", "🎂 곽연지 생일", "생일", "#5974ff", "/schedule?date=2027-01-08"),
                upcoming("1.8 (금)", "D-16", "🎂 서다현 생일", "생일", "#ff9ad6", "/schedule?date=2027-01-08"),
                upcoming("1.15 (금)", "D-23", "★ Aria 기념일", "유닛", "#00f5d4", "/schedule?date=2027-01-15"),
                upcoming("1.16 (토)", "D-24", "🎂 주빈 생일", "생일", "#b7f54c", "/schedule?date=2027-01-16"),
                upcoming("2.3 (수)", "D-42", "🎂 공유빈 생일", "생일", "#ffe3e2", "/schedule?date=2027-02-03")));
        home.put("moreUpcoming", 1);
        home.put("schedulesJson", """
                [{"id":"u1","kind":"UNIT","start":"2026-12-23","end":"2026-12-23","title":"NXT 기념일","shortTitle":"NXT","color":"#00f5d4","categoryLabel":"유닛","href":"/schedule?date=2026-12-23"},
                {"id":"b12","kind":"BIRTHDAY","start":"2027-01-08","end":"2027-01-08","title":"곽연지 생일","shortTitle":"연지","color":"#5974ff","categoryLabel":"생일","href":"/schedule?date=2027-01-08"},
                {"id":"b10","kind":"BIRTHDAY","start":"2027-01-08","end":"2027-01-08","title":"서다현 생일","shortTitle":"다현","color":"#ff9ad6","categoryLabel":"생일","href":"/schedule?date=2027-01-08"},
                {"id":"u2","kind":"UNIT","start":"2027-01-15","end":"2027-01-15","title":"Aria 기념일","shortTitle":"Aria","color":"#00f5d4","categoryLabel":"유닛","href":"/schedule?date=2027-01-15"},
                {"id":"b18","kind":"BIRTHDAY","start":"2027-01-16","end":"2027-01-16","title":"주빈 생일","shortTitle":"주빈","color":"#b7f54c","categoryLabel":"생일","href":"/schedule?date=2027-01-16"},
                {"id":"b8","kind":"BIRTHDAY","start":"2027-02-03","end":"2027-02-03","title":"공유빈 생일","shortTitle":"유빈","color":"#ffe3e2","categoryLabel":"생일","href":"/schedule?date=2027-02-03"},
                {"id":"b24","kind":"BIRTHDAY","start":"2027-02-13","end":"2027-02-13","title":"지연 생일","shortTitle":"지연","color":"#ffab62","categoryLabel":"생일","href":"/schedule?date=2027-02-13"}]
                """);
        var day = java.time.LocalDate.of(2026, 12, 11);
        home.put("homeVideos", new com.example.triplesweb.service.HomeVideoSection.Content(
                new com.example.triplesweb.service.HomeVideoSection.Hero("eznv4iznl_w", "Aura ‘Dream Drip’", day),
                List.of(new com.example.triplesweb.service.HomeVideoSection.TabLink("뮤직비디오", "/media/official?tab=mv"),
                        new com.example.triplesweb.service.HomeVideoSection.TabLink("비하인드", "/media/official?tab=behind")),
                java.util.stream.IntStream.range(0, 8).mapToObj(index ->
                        new com.example.triplesweb.service.HomeVideoSection.Card("uqJ6GDJSyfY",
                                List.of("LOVE & POP Pt.2 : Andless", "재킷 촬영 비하인드",
                                        "Girls Never Die", "음악 방송 무대").get(index % 4), "4:16",
                                index % 2 == 0 ? "뮤직비디오" : "비하인드", day.minusDays(index + 1))).toList()));
        String main = compiler.compile(Files.readString(Path.of("src/main/resources/templates/main.mustache"))).execute(home);
        assertThat(main).contains("다가오는 일정", "오늘 기준", "12.23 (수)", "외 1개 · 전체 달력", "id=\"homeScheduleData\"");
        Files.writeString(output.resolve("main.html"), main);

        Map<String, Object> emptyHome = new HashMap<>(home);
        emptyHome.put("homeVideos", com.example.triplesweb.service.HomeVideoSection.empty());
        emptyHome.put("hasUpcomingSchedules", false);
        emptyHome.put("upcomingSchedules", List.of());
        emptyHome.put("schedulesJson", "[]");
        Files.writeString(output.resolve("main-empty.html"),
                compiler.compile(Files.readString(Path.of("src/main/resources/templates/main.mustache"))).execute(emptyHome));

        List<Map<String, Object>> realisticVideos = List.of(
                videoCard("[MV] tripleS(트리플에스) ‘Girls Never Die’ Official MV (Performance Ver.)",
                        "/media/official/gnd001", "MV", "#00F5D4", "", "", "조회수 1,248,300 · 2026.12.26", "3:42",
                        "/images/archive/unit-folders/35.png"),
                videoCard("[SIGNAL] 2026 시카고 월드투어 비하인드 첫날 리허설부터 앵콜 무대까지 | 261224",
                        "/media/official/sig002", "SIGNAL", "#5BC0FF", "24명 데뷔 이후", "#A98BFF",
                        "조회수 84,210 · 2026.12.24", "14:18", "/images/archive/unit-folders/38.png"),
                videoCard("[직캠] tripleS(트리플에스) 카에데 ‘Are You Alive’ 4K 직캠 (Chicago Encore)",
                        "/media/official/cam003", "직캠", "#FF8FA3", "개인", "#FFC935",
                        "조회수 52,940 · 2026.12.22", "3:19", "/images/artist/bite/9.png"),
                videoCard("[음방] tripleS(트리플에스) ‘Hit the Floor’ 인기가요 무대 풀버전",
                        "/media/official/mus004", "음방", "#FFB36B", "인가", "#FF7A59",
                        "조회수 198,400 · 2026.12.20", "3:28", "/images/archive/unit-folders/30.png"),
                videoCard("[비하인드] tripleS msnz 자켓 촬영 & 유닛별 유닛 토크 하이라이트 모음",
                        "/media/official/bhd005", "비하인드", "#8DECD9", "", "",
                        "조회수 41,710 · 2026.12.18", "18:05", "/images/archive/unit-folders/42.png")
        );

        List<Map<String, Object>> realisticSchedules = List.of(
                scheduleCard("2026 tripleS World Tour [ANDLESS] in Chicago", "/schedule/101", "공연",
                        "12월", "26", "토", "오늘", "today", false, "2026-12-26", "#a7d5ff"),
                scheduleCard("곽연지 생일", "/schedule?date=2027-01-08", "생일",
                        "1월", "8", "금", "D-13", "upcoming", false, "2027-01-08", "#5974ff"),
                scheduleCard("2026 tripleS Fan-Con [Girls Never Stop]", "/schedule/88", "팬콘",
                        "11월", "15", "일", "지난 일정", "past", true, "2026-11-15", "#9a9da7")
        );

        List<SiteSearchService.Hit> realisticInfo = List.of(
                new SiteSearchService.Hit("2026 tripleS World Tour [ANDLESS]", "/info/events/18",
                        "콘서트", "2026.12.26 ~ 2026.12.27 · 시카고", false, "/images/archive/unit-folders/35.png"),
                new SiteSearchService.Hit("tripleS Official Lightstick Ver.2 & 투어 MD", "/info/goods/12",
                        "굿즈", "2026.12.10 ~ 2026.12.31", false, "/images/archive/folder-dimension.png"),
                new SiteSearchService.Hit("시카고 스페셜 팬사인회 현장 안내", "/info/events/21",
                        "팬미팅", "2026.12.27 · 시카고", false, "")
        );

        SiteSearchService.Member kaede = new SiteSearchService.Member("카에데", "Kaede", "/images/artist/bite/9.png",
                "/about/members?tab=member-9");

        String all24Names = MEMBERS.stream().map(FixtureMember::name).collect(java.util.stream.Collectors.joining(" · "));
        List<Map<String, Object>> realisticMediaExtra = List.of(
                archiveCard("카에데 쇼케이스 포토월 고화질 비하인드 컷 모음",
                        "/media/archive/all?type=image&q=%EC%B9%B4%EC%97%90%EB%8D%B0",
                        "사진", "윤서연 · 주빈", "윤서연 · 주빈", "/images/archive/unit-folders/35.png", "photo_library"),
                archiveCard("2026 tripleS 완전체 쇼케이스 비하인드 단체 사진 및 현장 스케치 전체 모음집",
                        "/media/archive/all?type=image&q=%EC%99%84%EC%A0%84%EC%B2%B4",
                        "사진", "전원", all24Names, "/images/archive/folder-triples.png", "photo_library"),
                archiveCard("msnz moon 유닛 연습실 메이킹 비하인드 클립",
                        "/media/archive/all?type=video&q=msnz",
                        "영상", "윤서연 외 5명", "윤서연 · 정혜린 · 이지우 · 김채연 · 김유연 · 김수민",
                        "/images/archive/unit-folders/38.png", "movie"),
                archiveCard("카에데 ‘Are You Alive’ 댄스 챌린지 릴스",
                        "/media/official/ig:kaede1",
                        "릴스", "2026.12.25", "2026.12.25", "/images/artist/bite/9.png", "movie")
        );

        Map<String, Object> kaedeAbout = sectionMap("about", "About 트리플에스", "groups",
                "/search?keyword=카에데&tab=about", "2", "1", false, false, false, false, "",
                List.of(new SiteSearchService.Hit("ASSEMBLE24", "/about/albums/14", "앨범", "2024-05-08",
                        false, "/images/archive/folder-triples.png")), List.of());
        Map<String, Object> kaedeMedia = sectionMap("media", "미디어", "play_circle",
                "/search?keyword=카에데&tab=media", "14", "14", false, true, false, false,
                "/media/official?artist=%EC%B9%B4%EC%97%90%EB%8D%B0", realisticVideos, realisticMediaExtra);
        Map<String, Object> kaedeInfo = sectionMap("info", "정보", "campaign",
                "/search?keyword=카에데&tab=info", "3", "3", false, false, false, false, "", realisticInfo, List.of());
        Map<String, Object> kaedeSchedule = sectionMap("schedule", "일정", "calendar_month",
                "/search?keyword=카에데&tab=schedule", "3", "3", false, false, false, false, "", realisticSchedules, List.of());
        Map<String, Object> kaedeCosmo = sectionMap("cosmo", "코스모", "smartphone",
                "/search?keyword=카에데&tab=cosmo", "9", "9", false, false, true, false, "/cosmo/objekts?search=카에데",
                List.of(
                        new SiteSearchService.Hit("카에데 301Z", "/cosmo/objekts/kaede301z", "오브젝트",
                                "Cream02 · Special", true, "/images/artist/bite/9.png"),
                        new SiteSearchService.Hit("카에데 302Z", "/cosmo/objekts/kaede302z", "오브젝트",
                                "Cream02 · First", true, "/images/artist/bite/9.png"),
                        new SiteSearchService.Hit("카에데 303Z", "/cosmo/objekts/kaede303z", "오브젝트",
                                "Cream02 · Double", true, "/images/artist/bite/9.png"),
                        new SiteSearchService.Hit("카에데 304Z", "/cosmo/objekts/kaede304z", "오브젝트",
                                "Divine01 · First", true, "/images/artist/bite/9.png"),
                        new SiteSearchService.Hit("카에데 305Z", "/cosmo/objekts/kaede305z", "오브젝트",
                                "Divine01 · Special", true, "/images/artist/bite/9.png"),
                        new SiteSearchService.Hit("tripleS <ANDLESS> in Vancouver Encore Gravity", "/cosmo/gravity/257", "그래비티",
                                "종료", false, "/images/archive/folder-dimension.png"),
                        new SiteSearchService.Hit("카에데 스페셜 배너 없는 그래비티", "/cosmo/gravity/219", "그래비티",
                                "종료", false, ""),
                        new SiteSearchService.Hit("카에데 Cream02 301Z 교환 구합니다 (서연/유빈/나경 보유, 서울 직거래 가능)",
                                "/cosmo/trade/42", "교환", "cosmo_fan99"),
                        new SiteSearchService.Hit("카에데 미개봉 스페셜 오브젝트 양도합니다 (택배/반택 가능)",
                                "/cosmo/sell/51", "거래", "wav_trader")), List.of());

        Map<String, Object> search = new HashMap<>();
        search.put("asset", asset);
        search.put("siteNavigation", SiteNavigation.PRIMARY);
        search.put("keyword", "카에데");
        search.put("hasKeyword", true);
        search.put("activeTab", "all");
        search.put("allHref", "/search?keyword=카에데");
        search.put("allActive", true);
        search.put("emptyLabels", null);
        search.put("hasAnyResults", true);
        search.put("hasPending", false);
        search.put("hasMembers", true);
        search.put("memberResults", List.of(kaede));
        search.put("hasShortcuts", true);
        search.put("shortcuts", List.of(new SiteNavigation.Link("멤버", "/about/members")));
        search.put("tabs", List.of(kaedeAbout, kaedeMedia, kaedeInfo, kaedeSchedule, kaedeCosmo));
        String searchHtml = compiler.compile(Files.readString(Path.of("src/main/resources/templates/search.mustache"))).execute(search);
        assertThat(searchHtml).contains("카에데", "바로가기", "조회수 1,248,300 · 2026.12.26")
                .doesNotContain("사이트 전체에서 검색 결과가 없습니다");
        var rendered = Jsoup.parse(searchHtml);
        assertThat(rendered.select(".search-tile__date, .search-video__duration"))
                .allSatisfy(chip -> assertThat(chip.text()).isNotBlank());
        assertThat(rendered.select(".search-tile:not(.search-video) .search-video__play, "
                + ".search-tile--objekt .search-tile__art > :not(img), #search-schedule img")).isEmpty();
        assertThat(rendered.select(".search-tile--objekt .search-tile__art > img")).hasSize(5);
        Files.writeString(output.resolve("search-results.html"), searchHtml);

        var searchTemplate = compiler.compile(Files.readString(Path.of("src/main/resources/templates/search.mustache")));

        // Aura: 윤서연(1), 주빈(18), 박시온(20), 서아(23)
        SiteSearchService.UnitCard auraUnit = new SiteSearchService.UnitCard(
                "Aura", null, "2026-09-12", "/images/archive/unit-folders/42.png", "/about/units?tab=unit-42",
                roster(1, 18, 20, 23),
                List.of(
                        new SiteNavigation.Link("앨범", "/about/albums/42"),
                        new SiteNavigation.Link("공식 미디어", "/media/official?q=Aura"),
                        new SiteNavigation.Link("일정", "/schedule?date=2026-09-12")));
        writeUnitFixture(output, searchTemplate, search, "Aura", List.of(auraUnit), realisticInfo);

        // AAA: 정혜린(2), 김유연(5), 김나경(7), 공유빈(8)
        SiteSearchService.UnitCard aaaUnit = new SiteSearchService.UnitCard(
                "Acid Angel from Asia", "AAA", "2022-10-28", "/images/archive/unit-folders/27.png", "/about/units?tab=unit-27",
                roster(2, 5, 7, 8),
                List.of(
                        new SiteNavigation.Link("앨범", "/about/albums/1"),
                        new SiteNavigation.Link("공식 미디어", "/media/official?q=Acid%20Angel%20from%20Asia"),
                        new SiteNavigation.Link("일정", "/schedule?date=2026-10-28")));
        writeUnitFixture(output, searchTemplate, search, "AAA", List.of(aaaUnit), realisticInfo);

        // VV: 12명 유닛 (정혜린, 김유연, 김나경, 공유빈, 카에데, 코토네, 곽연지, 니엔, 박소현, 신위, 린, 지연)
        SiteSearchService.UnitCard vvUnit = new SiteSearchService.UnitCard(
                "Visionary Vision", "VV", "2024-06-18", "/images/archive/unit-folders/35.png", "/about/units?tab=unit-35",
                roster(2, 5, 7, 8, 9, 11, 12, 13, 14, 15, 17, 24),
                List.of(
                        new SiteNavigation.Link("앨범", "/about/albums/15"),
                        new SiteNavigation.Link("공식 미디어", "/media/official?q=Visionary%20Vision"),
                        new SiteNavigation.Link("일정", "/schedule?date=2024-06-18")));
        writeUnitFixture(output, searchTemplate, search, "VV", List.of(vvUnit), realisticInfo);

        // msnz: 4개 유닛 각 6명 (S1~S24 전원)
        List<SiteSearchService.UnitCard> msnzUnits = List.of(
                new SiteSearchService.UnitCard("msnz moon", "moon", "2025-11-24", "/images/archive/unit-folders/38.png",
                        "/about/units?tab=unit-38", roster(1, 2, 3, 4, 5, 6),
                        List.of(new SiteNavigation.Link("앨범", "/about/albums/38"),
                                new SiteNavigation.Link("공식 미디어", "/media/official?q=msnz%20moon"))),
                new SiteSearchService.UnitCard("msnz sun", "sun", "2025-11-24", "/images/archive/unit-folders/39.png",
                        "/about/units?tab=unit-39", roster(7, 8, 9, 10, 11, 12),
                        List.of(new SiteNavigation.Link("앨범", "/about/albums/39"),
                                new SiteNavigation.Link("공식 미디어", "/media/official?q=msnz%20sun"))),
                new SiteSearchService.UnitCard("msnz neptune", "neptune", "2025-11-24", "/images/archive/unit-folders/40.png",
                        "/about/units?tab=unit-40", roster(13, 14, 15, 16, 17, 18),
                        List.of(new SiteNavigation.Link("앨범", "/about/albums/40"),
                                new SiteNavigation.Link("공식 미디어", "/media/official?q=msnz%20neptune"))),
                new SiteSearchService.UnitCard("msnz zenith", "zenith", "2025-11-24", "/images/archive/unit-folders/41.png",
                        "/about/units?tab=unit-41", roster(19, 20, 21, 22, 23, 24),
                        List.of(new SiteNavigation.Link("앨범", "/about/albums/41"),
                                new SiteNavigation.Link("공식 미디어", "/media/official?q=msnz%20zenith")))
        );
        writeUnitFixture(output, searchTemplate, search, "msnz", msnzUnits, realisticInfo);

        // 24명 유닛: ASSEMBLE24
        SiteSearchService.UnitCard full24Unit = new SiteSearchService.UnitCard(
                "ASSEMBLE24", "OT24", "2024-05-08", "/images/archive/folder-triples.png", "/about/units?tab=unit-24",
                MEMBERS.stream().map(FixtureMember::toUnitArtist).toList(),
                List.of(
                        new SiteNavigation.Link("앨범", "/about/albums/14"),
                        new SiteNavigation.Link("공식 미디어", "/media/official?q=ASSEMBLE24"),
                        new SiteNavigation.Link("일정", "/schedule?date=2026-05-08")));
        writeUnitFixture(output, searchTemplate, search, "ASSEMBLE24", List.of(full24Unit), realisticInfo);

        // 시카고: 일정·정보·미디어 검색어 (대표 카드 없음)
        Map<String, Object> chicago = new HashMap<>(search);
        chicago.put("keyword", "시카고");
        chicago.put("allHref", "/search?keyword=%EC%8B%9C%EC%B9%B4%EA%B3%A0");
        chicago.put("allActive", true);
        chicago.put("hasMembers", false);
        chicago.put("memberResults", List.of());
        chicago.put("unitResults", List.of());
        chicago.put("hasShortcuts", false);
        chicago.put("emptyLabels", "About 트리플에스");
        chicago.put("tabs", List.of(
                new SiteSearchService.Tab("media", "미디어", "/search?keyword=%EC%8B%9C%EC%B9%B4%EA%B3%A0&tab=media", "", List.of(), false, true),
                new SiteSearchService.Tab("schedule", "일정", "/search?keyword=%EC%8B%9C%EC%B9%B4%EA%B3%A0&tab=schedule", "", List.of(), false, true),
                new SiteSearchService.Tab("cosmo", "코스모", "/search?keyword=%EC%8B%9C%EC%B9%B4%EA%B3%A0&tab=cosmo", "", List.of(), false, true),
                new SiteSearchService.Tab("info", "정보", "/search?keyword=%EC%8B%9C%EC%B9%B4%EA%B3%A0&tab=info", "", realisticInfo, false),
                new SiteSearchService.Tab("about", "About 트리플에스", "/search?keyword=%EC%8B%9C%EC%B9%B4%EA%B3%A0&tab=about", "", List.of(), false)));
        Files.writeString(output.resolve("search-시카고.html"), searchTemplate.execute(chicago));

        var fragmentTemplate = compiler.compile(Files.readString(Path.of("src/main/resources/templates/search-section-fragment.mustache")));
        Files.writeString(output.resolve("search-fragment-media.html"), fragmentTemplate.execute(Map.of("section",
                sectionMap("media", "미디어", "play_circle", "/search?keyword=%EC%8B%9C%EC%B9%B4%EA%B3%A0&tab=media",
                        "12", "12", false, true, false, false, "/media/official?q=%EC%8B%9C%EC%B9%B4%EA%B3%A0",
                        realisticVideos, realisticMediaExtra))));
        Files.writeString(output.resolve("search-fragment-schedule.html"), fragmentTemplate.execute(Map.of("section",
                sectionMap("schedule", "일정", "calendar_month", "/search?keyword=%EC%8B%9C%EC%B9%B4%EA%B3%A0&tab=schedule",
                        "3", "3", false, false, false, false, "", realisticSchedules, List.of()))));
        Files.writeString(output.resolve("search-fragment-cosmo.html"), fragmentTemplate.execute(Map.of("section",
                new SiteSearchService.Tab("cosmo", "코스모", "", "", List.of(), false))));

        var extraOnly = new HashMap<>(search);
        extraOnly.put("tabs", List.of(
                sectionMap("media", "미디어", "play_circle", "/search?keyword=Andless&tab=media",
                        "4", "4", false, true, false, false, "/media/archive/all?q=Andless",
                        List.of(), realisticMediaExtra),
                sectionMap("cosmo", "코스모", "smartphone", "/search?keyword=Andless&tab=cosmo",
                        "8", "8", false, false, true, false, "/cosmo/gravity",
                        List.of(new SiteSearchService.Hit("Andless 그래비티", "/cosmo/gravity/10", "그래비티", "종료"),
                                new SiteSearchService.Hit("Andless 교환", "/cosmo/trade/10", "교환", "작성자")), List.of())));
        String extraOnlyHtml = searchTemplate.execute(extraOnly);
        assertThat(extraOnlyHtml).doesNotContain("id=\"search-title-media\"", "id=\"search-title-cosmo\"")
                .contains("id=\"search-title-media-extra\"", "id=\"search-title-cosmo-extra\"", "코스모에서 더 보기");
        Files.writeString(output.resolve("search-extra-only.html"), extraOnlyHtml);

        Map<String, Object> emptySearch = new HashMap<>(search);
        emptySearch.put("keyword", "없는검색어");
        emptySearch.put("allActive", true);
        emptySearch.put("hasAnyResults", false);
        emptySearch.put("hasMembers", false);
        emptySearch.put("memberResults", List.of());
        emptySearch.put("unitResults", List.of());
        emptySearch.put("hasShortcuts", false);
        emptySearch.put("shortcuts", List.of());
        emptySearch.put("tabs", List.of(
                new SiteSearchService.Tab("cosmo", "코스모", "/search?keyword=없는검색어&tab=cosmo", "", List.of(), false),
                new SiteSearchService.Tab("media", "미디어", "/search?keyword=없는검색어&tab=media", "", List.of(), false),
                new SiteSearchService.Tab("info", "정보", "/search?keyword=없는검색어&tab=info", "", List.of(), false),
                new SiteSearchService.Tab("schedule", "일정", "/search?keyword=없는검색어&tab=schedule", "", List.of(), false)));
        String emptyHtml = searchTemplate.execute(emptySearch);
        assertThat(emptyHtml).contains("사이트 전체에서 검색 결과가 없습니다");
        Files.writeString(output.resolve("search-empty.html"), emptyHtml);

        Map<String, Object> header = new HashMap<>();
        header.put("asset", asset);
        header.put("siteNavigation", SiteNavigation.PRIMARY);
        header.put("isHomePage", true);
        String headerHtml = compiler.compile(Files.readString(Path.of("src/main/resources/templates/layout/header.mustache"))).execute(header);
        Files.writeString(output.resolve("header.html"),
                "<!doctype html><html lang=\"ko\" class=\"dark\"><head><meta charset=\"utf-8\"><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                        + "<link rel=\"stylesheet\" href=\"/css/site.css\"><link rel=\"stylesheet\" href=\"/css/site-ui.css\">"
                        + "<link rel=\"stylesheet\" href=\"/css/site-header.css\"><link rel=\"stylesheet\" href=\"/css/search-control.css\">"
                        + "<script src=\"/js/search-control.js\" defer></script><script src=\"/js/site-header.js\" defer></script>"
                        + "<script src=\"/js/header-site-search-suggest.js\" defer></script>"
                        + "</head><body class=\"site-page main-page\">" + headerHtml + "</body></html>");
    }

    private static void writeUnitFixture(Path output, com.samskivert.mustache.Template template,
                                         Map<String, Object> base, String keyword,
                                         List<SiteSearchService.UnitCard> unitResults,
                                         List<SiteSearchService.Hit> infoHits) throws Exception {
        Map<String, Object> model = new HashMap<>(base);
        model.put("keyword", keyword);
        model.put("allHref", "/search?keyword=" + keyword);
        model.put("allActive", true);
        model.put("hasMembers", false);
        model.put("memberResults", List.of());
        model.put("unitResults", unitResults);
        model.put("hasMultipleUnits", unitResults.size() >= 2);
        model.put("hasShortcuts", false);
        model.put("emptyLabels", null);
        // About 탭은 대표 유닛 카드만 있고 하단 타일은 비어 있는 실제 경우를 그대로 재현한다.
        Map<String, Object> aboutOnlyReps = new LinkedHashMap<>();
        aboutOnlyReps.put("id", "about");
        aboutOnlyReps.put("label", "About 트리플에스");
        aboutOnlyReps.put("icon", "groups");
        aboutOnlyReps.put("href", "/search?keyword=" + keyword + "&tab=about");
        aboutOnlyReps.put("countLabel", String.valueOf(unitResults.size()));
        aboutOnlyReps.put("sectionCountLabel", "0");
        aboutOnlyReps.put("empty", false);
        aboutOnlyReps.put("active", false);
        aboutOnlyReps.put("deferred", false);
        aboutOnlyReps.put("failed", false);
        aboutOnlyReps.put("hasCards", false);
        aboutOnlyReps.put("hits", List.of());
        model.put("tabs", List.of(
                aboutOnlyReps,
                new SiteSearchService.Tab("media", "미디어", "/search?keyword=" + keyword + "&tab=media", "", List.of(), false, true),
                new SiteSearchService.Tab("schedule", "일정", "/search?keyword=" + keyword + "&tab=schedule", "", List.of(), false, true),
                new SiteSearchService.Tab("cosmo", "코스모", "/search?keyword=" + keyword + "&tab=cosmo", "", List.of(), false, true),
                new SiteSearchService.Tab("info", "정보", "/search?keyword=" + keyword + "&tab=info", "", infoHits, false)));
        Files.writeString(output.resolve("search-" + keyword + ".html"), template.execute(model));
    }

    private static Map<String, Object> sectionMap(String id, String label, String icon, String href,
                                                  String countLabel, String sectionCountLabel, boolean active,
                                                  boolean media, boolean cosmo, boolean empty, String moreHref,
                                                  List<?> hits, List<?> extra) {
        Map<String, Object> map = new LinkedHashMap<>();
        map.put("id", id);
        map.put("label", label);
        map.put("description", new SiteSearchService.Tab(id, label, href, moreHref, List.of(), active).getDescription());
        map.put("icon", icon);
        map.put("href", href);
        map.put("countLabel", countLabel);
        map.put("sectionCountLabel", sectionCountLabel);
        map.put("active", active);
        map.put("media", media);
        map.put("cosmo", cosmo);
        map.put("empty", empty);
        map.put("deferred", false);
        map.put("failed", false);
        boolean hasHits = hits != null && !hits.isEmpty();
        boolean hasExtra = extra != null && !extra.isEmpty();
        map.put("hasCards", hasHits || hasExtra);
        map.put("showPrimary", hasHits && (!cosmo
                || hits.stream().anyMatch(h -> h instanceof SiteSearchService.Hit hit && hit.isObjekt())));
        map.put("hasOtherCosmoHits", cosmo && hasHits
                && hits.stream().anyMatch(h -> !(h instanceof SiteSearchService.Hit hit && hit.isObjekt())));
        map.put("hasExtra", hasExtra);
        map.put("extra", extra == null ? List.of() : extra);
        map.put("hasMore", moreHref != null && !moreHref.isBlank());
        map.put("moreHref", moreHref);
        map.put("hits", hits == null ? List.of() : hits);
        if (cosmo && hits != null) {
            map.put("objektHits", hits.stream().filter(h -> h instanceof SiteSearchService.Hit hit && hit.isObjekt()).toList());
            map.put("otherCosmoHits", hits.stream().filter(h -> !(h instanceof SiteSearchService.Hit hit && hit.isObjekt())).toList());
        }
        return map;
    }

    private static Map<String, Object> archiveCard(String label, String href, String kind,
                                                   String snippet, String snippetTitle,
                                                   String imageUrl, String fallbackIcon) {
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("label", label);
        card.put("href", href);
        card.put("kind", kind);
        card.put("snippet", snippet);
        card.put("snippetTitle", snippetTitle);
        card.put("hasImage", imageUrl != null && !imageUrl.isEmpty());
        card.put("imageUrl", imageUrl == null ? "" : imageUrl);
        card.put("fallbackIcon", fallbackIcon);
        return card;
    }

    private static Map<String, Object> videoCard(String label, String href, String tabLabel, String tabColor,
                                                 String subKind, String subKindColor, String snippet,
                                                 String duration, String imageUrl) {
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("label", label);
        card.put("href", href);
        card.put("kind", subKind.isEmpty() ? tabLabel : tabLabel + " · " + subKind);
        card.put("hasMediaBadges", true);
        card.put("tabLabel", tabLabel);
        card.put("tabColor", tabColor);
        if (!subKind.isEmpty()) {
            card.put("subKind", subKind);
            card.put("subKindColor", subKindColor);
        }
        card.put("color", subKindColor.isEmpty() ? tabColor : subKindColor);
        card.put("snippet", snippet);
        card.put("duration", duration);
        card.put("video", true);
        card.put("hasImage", true);
        card.put("imageUrl", imageUrl);
        card.put("fallbackIcon", "play_circle");
        return card;
    }

    private static Map<String, Object> scheduleCard(String label, String href, String kind,
                                                    String month, String day, String weekday,
                                                    String status, String statusKind, boolean past,
                                                    String snippet, String color) {
        Map<String, Object> card = new LinkedHashMap<>();
        card.put("label", label);
        card.put("href", href);
        card.put("kind", kind);
        card.put("hasDateParts", true);
        card.put("dateMonth", month);
        card.put("dateDay", day);
        card.put("dateWeekday", weekday);
        card.put("status", status);
        card.put("statusKind", statusKind);
        card.put("past", past);
        card.put("snippet", snippet);
        card.put("color", color);
        return card;
    }

    private static Map<String, String> upcoming(String date, String badge, String title, String category,
                                                String color, String href) {
        return Map.of("dateLabel", date, "dayBadge", badge, "displayTitle", title, "categoryLabel", category,
                "color", color, "href", href);
    }
}
