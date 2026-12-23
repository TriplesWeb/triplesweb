package com.example.triplesweb.controller;

import com.example.triplesweb.navigation.SiteNavigation;
import com.example.triplesweb.service.SiteSearchService;
import com.example.triplesweb.service.StaticAssetVersionService;
import com.samskivert.mustache.Mustache;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class HomeSearchPagesFixtureTest {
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
        home.put("homeAlbumHero", Map.of("href", "/about/albums/14", "imageUrl", "/images/sss-mascot.png",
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
        String main = compiler.compile(Files.readString(Path.of("src/main/resources/templates/main.mustache"))).execute(home);
        assertThat(main).contains("다가오는 일정", "오늘 기준", "12.23 (수)", "외 1개 · 전체 달력", "id=\"homeScheduleData\"");
        Files.writeString(output.resolve("main.html"), main);

        Map<String, Object> emptyHome = new HashMap<>(home);
        emptyHome.put("hasUpcomingSchedules", false);
        emptyHome.put("upcomingSchedules", List.of());
        emptyHome.put("schedulesJson", "[]");
        Files.writeString(output.resolve("main-empty.html"),
                compiler.compile(Files.readString(Path.of("src/main/resources/templates/main.mustache"))).execute(emptyHome));

        SiteSearchService.Member member = new SiteSearchService.Member("카에데", "Kaede", "/images/sss-mascot.png",
                "/about/members?tab=member-16", List.of(
                new SiteNavigation.Link("오브젝트", "/cosmo/objekts?member=카에데"),
                new SiteNavigation.Link("아카이브", "/media/archive?members=카에데"),
                new SiteNavigation.Link("공식 미디어", "/media/official?artist=카에데"),
                new SiteNavigation.Link("일정", "/schedule?artist=카에데")));
        SiteSearchService.Tab about = new SiteSearchService.Tab("about", "About 트리플에스",
                "/search?keyword=카에데&tab=about", "",
                List.of(new SiteSearchService.Hit("+(KR)ystal Eyes", "/about/units?tab=unit-5", "유닛", "디멘션")), false);
        SiteSearchService.Tab cosmo = new SiteSearchService.Tab("cosmo", "코스모",
                "/search?keyword=카에데&tab=cosmo", "/cosmo/objekts?search=카에데",
                List.of(new SiteSearchService.Hit("카에데 101", "/cosmo/objekts/kaede", "오브젝트", "Cream02", true, "/images/sss-mascot.png")), true);
        SiteSearchService.Tab media = new SiteSearchService.Tab("media", "미디어",
                "/search?keyword=카에데&tab=media", "", List.of(), false);
        SiteSearchService.Tab info = new SiteSearchService.Tab("info", "정보",
                "/search?keyword=카에데&tab=info", "",
                List.of(new SiteSearchService.Hit("시카고 공연", "/info/events/18", "공연/이벤트", "시카고")), false);
        SiteSearchService.Tab schedule = new SiteSearchService.Tab("schedule", "일정",
                "/search?keyword=카에데&tab=schedule", "", List.of(), false);
        Map<String, Object> search = new HashMap<>();
        search.put("asset", asset);
        search.put("siteNavigation", SiteNavigation.PRIMARY);
        search.put("keyword", "카에데");
        search.put("hasAnyResults", true);
        search.put("hasPending", false);
        search.put("hasMembers", true);
        search.put("memberResults", List.of(member));
        search.put("hasShortcuts", true);
        search.put("shortcuts", List.of(new SiteNavigation.Link("멤버", "/about/members")));
        search.put("tabs", List.of(about, cosmo, media, info, schedule));
        String searchHtml = compiler.compile(Files.readString(Path.of("src/main/resources/templates/search.mustache"))).execute(search);
        assertThat(searchHtml).contains("카에데", "바로가기", "이 분류에 없음").doesNotContain("사이트 전체에서 검색 결과가 없습니다");
        Files.writeString(output.resolve("search-results.html"), searchHtml);

        Map<String, Object> emptySearch = new HashMap<>(search);
        emptySearch.put("keyword", "없는검색어");
        emptySearch.put("hasAnyResults", false);
        emptySearch.put("hasMembers", false);
        emptySearch.put("memberResults", List.of());
        emptySearch.put("hasShortcuts", false);
        emptySearch.put("shortcuts", List.of());
        emptySearch.put("tabs", List.of(
                new SiteSearchService.Tab("cosmo", "코스모", "/search?keyword=없는검색어&tab=cosmo", "", List.of(), true),
                new SiteSearchService.Tab("media", "미디어", "/search?keyword=없는검색어&tab=media", "", List.of(), false),
                new SiteSearchService.Tab("info", "정보", "/search?keyword=없는검색어&tab=info", "", List.of(), false),
                new SiteSearchService.Tab("schedule", "일정", "/search?keyword=없는검색어&tab=schedule", "", List.of(), false)));
        String emptyHtml = compiler.compile(Files.readString(Path.of("src/main/resources/templates/search.mustache"))).execute(emptySearch);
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

    private static Map<String, String> upcoming(String date, String badge, String title, String category,
                                                String color, String href) {
        return Map.of("dateLabel", date, "dayBadge", badge, "displayTitle", title, "categoryLabel", category,
                "color", color, "href", href);
    }
}
