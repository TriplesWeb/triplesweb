package com.example.triplesweb.controller;

import com.samskivert.mustache.Mustache;
import com.example.triplesweb.navigation.SiteNavigation;
import com.example.triplesweb.service.StaticAssetVersionService;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

/** Render every public page family with deterministic, deliberately long content. */
class MobilePageTemplatesTest {
    @Test void sharedMobileAssetsReachAllPublicTemplatesAndRenderFixtures() throws Exception {
        Path root=Path.of("src/main/resources/templates"), output=Path.of("build/mobile-pages");
        Files.createDirectories(output);
        var compiler=Mustache.compiler().defaultValue("").withLoader(name -> new InputStreamReader(
                new ClassPathResource("templates/"+name+".mustache").getInputStream(), StandardCharsets.UTF_8));
        String longText="모바일에서도 읽을 수 있어야 하는 아주 긴 제목과 계정 이름 및 오브젝트 정보";
        var post=Map.<String,Object>of("id",1,"displayId",1,"title",longText,"userId",longText,"formattedDate","2026-10-27","category","trade");
        String rich="<p>"+"https://example.com/"+"longpath".repeat(30)+"</p><table style='width:1200px'><tr><td>가로로 긴 표</td></tr></table>";
        Map<String,Object> model=new HashMap<>();
        StaticAssetVersionService assets = new StaticAssetVersionService();
        model.put("asset", (Mustache.Lambda) (frag, out) -> out.write(assets.versionedUrl(frag.execute())));
        model.put("siteNavigation", SiteNavigation.PRIMARY);
        model.putAll(post); model.put("categoryName","교환"); model.put("member",false);
        model.put("articleList",List.of(post)); model.put("popularArticles",List.of(post)); model.put("article",Map.of("id",1,"title",longText,"content",rich,"userId",longText));
        model.put("item",Map.of("id",1,"name",longText,"price",1000,"description",rich));
        model.put("items",List.of(Map.of("id",1,"name",longText,"price",1000,"imageUrl","/images/no-image.png")));
        model.put("articleForm",Map.of("title",longText,"content",rich));
        model.put("objekt",Map.of("frontImage","","backImage","","thumbnailImage","","collectionId",longText,"member","HaYeon","season","Cream02","class","Special","collectionNo","367Z"));
        model.put("seasonOptions",List.of("Atom01","Binary01","Cream02"));
        model.put("seasonChoices",List.of(Map.of("value","Atom01","label","Atom01"),Map.of("value","Binary01","label","Binary01"),Map.of("value","Cream02","label","Cream02")));
        model.put("objektSeasonOptions",List.of("Atom01","Binary01","Cream02"));
        // 시즌 뱃지 브라우저 픽스처: Cream02 카드가 렌더되어야 objekt-season-schedule 검사가 통과한다.
        Map<String,Object> creamObjekt=new LinkedHashMap<>();
        creamObjekt.put("publicKey","hayeoncc367z");
        creamObjekt.put("seasonKey","Cream02");
        creamObjekt.put("classKey","special");
        creamObjekt.put("artist","triples");
        creamObjekt.put("collectionNo","367Z");
        creamObjekt.put("numberValue",367);
        creamObjekt.put("createdAt","2026-01-01");
        creamObjekt.put("member","HaYeon");
        creamObjekt.put("searchText","Cream02 HaYeon 367Z");
        creamObjekt.put("collectionId","Cream02 HaYeon 367Z");
        creamObjekt.put("thumbnailImage","/images/no-image.png");
        creamObjekt.put("frontImage","/images/no-image.png");
        creamObjekt.put("class","Special");
        creamObjekt.put("season","Cream02");
        creamObjekt.put("seasonColor","#FF8389");
        creamObjekt.put("memberHref","/cosmo/objekts/member?name=HaYeon");
        creamObjekt.put("mintCountKnown",false);
        model.put("objekts",List.of(creamObjekt));
        creamObjekt.put("cardTitle","HaYeon 367Z");
        model.put("cards",List.of(Map.ofEntries(
                Map.entry("serial","27"), Map.entry("hasSerial",true),
                Map.entry("collectionId","Cream02 HaYeon 367Z"), Map.entry("cardTitle","HaYeon 367Z"),
                Map.entry("member","HaYeon"), Map.entry("season","Cream02"), Map.entry("seasonColor","#FF8389"),
                Map.entry("objektClass","Double"), Map.entry("collectionNo","367Z"),
                Map.entry("hasImage",true), Map.entry("thumbnailImage","/images/no-image.png"),
                Map.entry("hasDetail",false))));
        model.put("hasCards",true);
        model.put("showObjektPicker",true);
        model.put("objektKey","uuid"); model.put("memberUrl","/cosmo/objekts?member=HaYeon");model.put("lookupUrl","/lookup");model.put("favoriteDesired",true);
        model.put("isOverviewTab",true);model.put("hasProfile",true);model.put("hasCollection",true);model.put("hasOverallProgress",true);model.put("hasStats",true);
        model.put("nickname","MobileFan");model.put("requestedNickname","MobileFan");model.put("ownedCount",3);model.put("uniqueCount",2);
        model.put("overallOwned",4);model.put("overallMissing",6);model.put("overallTotal",10);model.put("overallPercent",40);
        model.put("overviewUrl","/cosmo/profiles/MobileFan?tab=overview");model.put("membersTabUrl","/cosmo/profiles/MobileFan?tab=members");model.put("transfersUrl","/cosmo/objekts/transfers?nickname=MobileFan");
        model.put("seasonStats",List.of(orbit("Cream02",50,1,2),orbit("Binary01",0,0,2)));
        model.put("classStats",List.of(orbit("Special",50,1,2),orbit("First",100,2,2)));
        int count=0;
        try(var files=Files.walk(root)) {
            for(Path path:files.filter(p->p.toString().endsWith(".mustache")).toList()) {
                String source=Files.readString(path);
                if(!source.contains("<html") && !source.contains("{{>layout/head-open}}"))continue;
                assertThat(source).containsAnyOf(
                        "{{>layout/head-open}}","{{>layout/favicon}}","{{>layout/triples-head}}","{{>layout/site-head}}");
                Map<String,Object> pageModel=model;
                if("main.mustache".equals(root.relativize(path).toString().replace('\\','/'))){
                    pageModel=new HashMap<>(model);
                    pageModel.put("isHomePage", true);
                }
                String result=compiler.compile(source).execute(pageModel);
                assertThat(result).contains("/css/site-mobile.css", "name=\"viewport\"");
                String name=root.relativize(path).toString().replace('/', '_').replace('\\', '_');
                if (name.equals("cosmo_profile.mustache") || name.equals("cosmo_transfers.mustache")) {
                    String tabs = result.substring(result.indexOf("<nav class=\"profile-progress-tabs"));
                    tabs = tabs.substring(0, tabs.indexOf("</nav>"));
                    assertThat(tabs.indexOf("멤버별 상세")).isLessThan(tabs.indexOf("전송 내역"));
                    assertThat(tabs.indexOf("전송 내역")).isLessThan(tabs.indexOf("전체 현황"));
                }
                if (name.equals("cosmo_profile.mustache")) assertThat(result).doesNotContain("tripleS · Welcome·Zero 제외 · 카탈로그 종류 기준");
                if (name.equals("cosmo_collection.mustache")) assertThat(result).doesNotContain("닉네임 컬렉션</div></section>");
                Files.writeString(output.resolve(name+".html"),result);count++;
            }
        }
        for (String category : List.of("trade", "sell", "group-orders")) {
            var board = new HashMap<>(model);
            board.put("category", category);
            board.put("isMarketBoard", !"group-orders".equals(category));
            board.put("isTrade", "trade".equals(category));
            board.put("isSell", "sell".equals(category));
            board.put("categoryName", Map.of("trade","교환","sell","거래","group-orders","분철").get(category));
            var row = new HashMap<>(post);
            row.put("hasMemberSwap", true); row.put("hasHaveLead", true); row.put("haveLeadName", "서연");
            row.put("haveLeadColor", "#8decd9"); row.put("showTradeSwap", "trade".equals(category));
            row.put("hasWantLead", "trade".equals(category)); row.put("wantLeadName", "코토네");
            row.put("wantLeadColor", "#ff8389");
            row.put("boardBase", "/"+category);
            Map<String,Object> thumb=Map.of("hasImage",true,"thumbnailImage","/images/no-image.png","collectionNo","367Z");
            row.put("hasObjektPreview", true);
            row.put("hasHavePreview", true); row.put("havePreview", List.of(thumb));
            if ("trade".equals(category)) {
                row.put("hasWantPreview", true); row.put("wantPreview", List.of(thumb));
            }
            board.put("boardBase", "/"+category);
            board.put("articleList", List.of(row));
            Files.writeString(output.resolve("board-" + category + ".html"),
                compiler.compile(Files.readString(root.resolve("article/article.mustache"))).execute(board));
        }
        assertThat(count).isGreaterThanOrEqualTo(30);
        var auth=new HashMap<>(model);auth.put("member",Map.of("userId",longText,"level",1,"points",100));
        String header=compiler.compile(Files.readString(root.resolve("layout/header.mustache"))).execute(auth);
        assertThat(header).contains("header-objekt-jump").contains("href=\"/cosmo/objekts\"").contains("aria-label=\"오브젝트\"");
        assertThat(header.indexOf("id=\"navbar\"")).isLessThan(header.indexOf("header-objekt-jump"));
        assertThat(header.indexOf("ml-auto")).isLessThan(header.indexOf("header-objekt-jump"));
        assertThat(header.indexOf("data-header-search")).isLessThan(header.indexOf("header-objekt-jump"));
        assertThat(header.indexOf("data-cosmo-id-open")).isLessThan(header.indexOf("header-objekt-jump"));
        var homeAuth=new HashMap<>(auth);homeAuth.put("isHomePage", true);
        String homeHeader=compiler.compile(Files.readString(root.resolve("layout/header.mustache"))).execute(homeAuth);
        assertThat(homeHeader).contains("header-objekt-jump").contains("href=\"/cosmo/objekts\"");
        Files.writeString(output.resolve("header-auth.html"),"<!doctype html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1'><link rel='stylesheet' href='/css/gravity.css'><link rel='stylesheet' href='/css/site-mobile.css'><link rel='stylesheet' href='/css/site-header.css'><link rel='stylesheet' href='/css/search-control.css'><link rel='stylesheet' href='/css/editorial-refresh.css'></head><body class='site-page'>"+header+"<main><h1>모바일 메뉴</h1><input aria-label='검색' placeholder='검색'></main></body></html>");
        Files.writeString(output.resolve("header-bare.html"),"<!doctype html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1'><link rel='stylesheet' href='/css/site-mobile.css'><link rel='stylesheet' href='/css/site-header.css'><link rel='stylesheet' href='/css/search-control.css'><link rel='stylesheet' href='/css/editorial-refresh.css'></head><body>"+header+"<main><h1>스타일 체계가 다른 화면의 메뉴</h1><input aria-label='검색' placeholder='검색'></main></body></html>");
        Files.writeString(output.resolve("header-home.html"),"<!doctype html><html><head><meta charset='UTF-8'><meta name='viewport' content='width=device-width, initial-scale=1'><link rel='stylesheet' href='/css/gravity.css'><link rel='stylesheet' href='/css/site-mobile.css'><link rel='stylesheet' href='/css/site-header.css'><link rel='stylesheet' href='/css/search-control.css'><link rel='stylesheet' href='/css/editorial-refresh.css'></head><body class='site-page main-page'>"+homeHeader+"<main><h1>홈</h1><input aria-label='검색' placeholder='검색'></main></body></html>");
        assertThat(header).contains("data-cosmo-id-open", "data-alerts-open", "사이트 전체 검색");
        assertThat(header).contains("header-objekt-jump__label").contains(">Objekt<");
        assertThat(header).contains("id=\"siteAdminBtn\"").contains("data-site-admin-open").contains("관리자 로그인");
        assertThat(header).doesNotContain("id=\"siteAdminMobileBtn\"").doesNotContain("data-site-admin-mobile-label");
        assertThat(header).doesNotContain("mobile-shortcuts").doesNotContain("mobile-menu-brand").contains("data-nav=\"home\"");
        assertThat(header).contains("site-user-menu__name").doesNotContain("site-user-menu__meta");
    }
    @Test void searchPageFixtureRendersMemberCardAndSections() throws Exception {
        Path root=Path.of("src/main/resources/templates"), output=Path.of("build/mobile-pages");
        Files.createDirectories(output);
        var compiler=Mustache.compiler().defaultValue("").withLoader(name -> new InputStreamReader(
                new ClassPathResource("templates/"+name+".mustache").getInputStream(), StandardCharsets.UTF_8));
        StaticAssetVersionService assets = new StaticAssetVersionService();
        Map<String,Object> searchPage=new HashMap<>();
        searchPage.put("asset", (Mustache.Lambda) (frag, out) -> out.write(assets.versionedUrl(frag.execute())));
        searchPage.put("siteNavigation", SiteNavigation.PRIMARY);
        searchPage.put("keyword", "323");
        searchPage.put("hasAnyResults", true);
        searchPage.put("hasMembers", true);
        searchPage.put("activeTab", "cosmo");
        searchPage.put("memberResults", List.of(Map.of(
                "name", "지연",
                "engName", "JiYeon",
                "profileImage", "/images/no-image.png",
                "profileUrl", "/about/members?tab=member-24")));
        Map<String,Object> cosmoTab = new LinkedHashMap<>();
        cosmoTab.put("id", "cosmo"); cosmoTab.put("label", "코스모");
        cosmoTab.put("href", "/search?keyword=323&tab=cosmo"); cosmoTab.put("count", 1);
        cosmoTab.put("hasHits", true); cosmoTab.put("active", true); cosmoTab.put("hasMore", true);
        cosmoTab.put("moreHref", "/cosmo/objekts?search=323");
        cosmoTab.put("hits", List.of(Map.of("label","HaYeon 323","href","/cosmo/objekts/hayeoncc323","kind","오브젝트","snippet","Cream02")));
        Map<String,Object> mediaTab = new LinkedHashMap<>();
        mediaTab.put("id", "media"); mediaTab.put("label", "미디어");
        mediaTab.put("href", "/search?keyword=323&tab=media"); mediaTab.put("count", 0);
        mediaTab.put("hasHits", false); mediaTab.put("active", false); mediaTab.put("hasMore", true);
        mediaTab.put("moreHref", "/media/archive/image_archive?q=323"); mediaTab.put("hits", List.of());
        Map<String,Object> infoTab = new LinkedHashMap<>();
        infoTab.put("id", "info"); infoTab.put("label", "정보");
        infoTab.put("href", "/search?keyword=323&tab=info"); infoTab.put("count", 0);
        infoTab.put("hasHits", false); infoTab.put("active", false); infoTab.put("hasMore", true);
        infoTab.put("moreHref", ""); infoTab.put("hits", List.of());
        Map<String,Object> scheduleTab = new LinkedHashMap<>();
        scheduleTab.put("id", "schedule"); scheduleTab.put("label", "일정");
        scheduleTab.put("href", "/search?keyword=323&tab=schedule"); scheduleTab.put("count", 0);
        scheduleTab.put("hasHits", false); scheduleTab.put("active", false); scheduleTab.put("hasMore", true);
        scheduleTab.put("moreHref", "/schedule"); scheduleTab.put("hits", List.of());
        searchPage.put("tabs", List.of(cosmoTab, mediaTab, infoTab, scheduleTab));
        String html=compiler.compile(Files.readString(root.resolve("search.mustache"))).execute(searchPage);
        assertThat(html).contains("search-section").doesNotContain("search-tabs", "data-search-section=\"about\"").contains("지연").contains("HaYeon 323");
        Files.writeString(output.resolve("search-tabs.html"), html);
    }

    private static Map<String,Object> orbit(String name,int percent,int owned,int total) {
        return Map.of("member",name,"label",name,"percent",percent,"owned",owned,"total",total,"copies",owned,"hasTotal",true,"color","#8decd9","progressUrl","/cosmo/profiles/MobileFan?tab=members","isEmpty",owned==0);
    }
}
