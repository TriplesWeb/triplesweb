package com.example.triplesweb.controller;

import com.example.triplesweb.config.MustacheConfig;
import com.example.triplesweb.service.SiteSearchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SearchController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import(MustacheConfig.class)
class SearchControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean SiteSearchService search;

    @Test
    void emptyKeywordShowsErrorWithoutDuplicateInputs() throws Exception {
        when(search.search("", null)).thenReturn(new SiteSearchService.Page("", "cosmo", List.of(
                new SiteSearchService.Tab("cosmo", "코스모", "/search?tab=cosmo", "", List.of(), true)
        )));
        mvc.perform(get("/search")).andExpect(status().isOk())
                .andExpect(content().string(containsString("검색어를 입력해주세요.")))
                .andExpect(content().string(containsString("사이트 전체 검색")))
                .andExpect(content().string(not(containsString("site-search-field"))));
    }

    @Test
    void keywordRendersAllSectionsWithoutTabs() throws Exception {
        var hits = List.of(new SiteSearchService.Hit("HaYeon 323", "/cosmo/objekt/detail/hayeoncc323", "오브젝트", "Cream02"));
        var empty = List.<SiteSearchService.Hit>of();
        var cosmo = new SiteSearchService.Tab("cosmo", "코스모",
                "/search?keyword=323&tab=cosmo", "/cosmo/objekt?search=323", hits, true);
        var media = new SiteSearchService.Tab("media", "미디어",
                "/search?keyword=323&tab=media", "/archive/image_archive?q=323", empty, false);
        var info = new SiteSearchService.Tab("info", "정보",
                "/search?keyword=323&tab=info", "", empty, false);
        var schedule = new SiteSearchService.Tab("schedule", "일정",
                "/search?keyword=323&tab=schedule", "/schedule", empty, false);
        var members = List.of(new SiteSearchService.Member("지연", "JiYeon",
                "/images/image-upload-pending.png", "/triples/artist?tab=member-24"));
        when(search.searchInitial("323", "cosmo")).thenReturn(
                new SiteSearchService.Page("323", "cosmo", List.of(cosmo, media, info, schedule), members));

        String body = mvc.perform(get("/search").param("keyword", "323").param("tab", "cosmo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("멤버 검색 결과")))
                .andExpect(content().string(containsString("search-member")))
                .andExpect(content().string(containsString("지연")))
                .andExpect(content().string(containsString("JiYeon")))
                .andExpect(content().string(containsString("/triples/artist?tab=member-24")))
                .andExpect(content().string(containsString("search-section")))
                .andExpect(content().string(not(containsString("search-tabs"))))
                .andExpect(content().string(containsString("HaYeon 323")))
                .andExpect(content().string(containsString("/cosmo/objekt?search=323")))
                .andExpect(content().string(containsString("코스모에서 더 보기")))
                .andExpect(content().string(containsString("더보기")))
                .andExpect(content().string(containsString("미디어")))
                .andExpect(content().string(containsString("정보")))
                .andExpect(content().string(containsString("일정")))
                .andExpect(content().string(containsString("이 분류에 없음")))
                .andReturn().getResponse().getContentAsString();
        assertThat(body.indexOf("멤버 검색 결과")).isLessThan(body.indexOf("search-section"));
        assertThat(body.indexOf("지연")).isLessThan(body.indexOf("HaYeon 323"));
        assertThat(body).doesNotContain("data-search-section=\"about\"")
                .contains("data-search-section=\"cosmo\"")
                .contains("data-search-section=\"media\"")
                .contains("data-search-section=\"info\"")
                .contains("data-search-section=\"schedule\"");
    }

    @Test
    void objektImagesRenderAndAbsentMembersAreNotShown() throws Exception {
        var image = new SiteSearchService.Hit("지우 306Z", "/cosmo/objekt/detail/card", "오브젝트", "Cream02", true,
                "https://example.org/thumb.jpg");
        var missingImage = new SiteSearchService.Hit("지우 350Z", "/cosmo/objekt/detail/card2", "오브젝트", "", true, "");
        var hits = List.of(image, missingImage);
        var cosmo = new SiteSearchService.Tab("cosmo", "코스모", "", "/cosmo/objekt?search=지우", hits, true);
        when(search.searchInitial("지우", null)).thenReturn(new SiteSearchService.Page("지우", "cosmo", List.of(cosmo)));
        mvc.perform(get("/search").param("keyword", "지우"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("멤버 검색 결과"))))
                .andExpect(content().string(containsString("class=\"search-objekt\"")))
                .andExpect(content().string(containsString("https://example.org/thumb.jpg")))
                .andExpect(content().string(containsString("aria-hidden=\"true\">image")));
    }

    @Test
    void matchingAboutSectionIsRendered() throws Exception {
        var hit = new SiteSearchService.Hit("ASSEMBLE", "/triples/album/14", "앨범", "앨범");
        var about = new SiteSearchService.Tab("about", "About 트리플에스", "", "", List.of(hit), false);
        when(search.searchInitial("ASSEMBLE", null)).thenReturn(new SiteSearchService.Page("ASSEMBLE", "cosmo", List.of(about)));

        mvc.perform(get("/search").param("keyword", "ASSEMBLE"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-search-section=\"about\"")))
                .andExpect(content().string(containsString("/triples/album/14")))
                .andExpect(content().string(not(containsString("코스모 아이디로 보기"))));
    }

    @Test
    void deferredSectionsRenderLoadersAndPartialReturnsOnlyThatSection() throws Exception {
        var hit = new SiteSearchService.Hit("지우 306Z", "/cosmo/objekt/detail/card", "오브젝트", "Cream02");
        var cosmo = new SiteSearchService.Tab("cosmo", "코스모", "/search?keyword=%EC%A7%80%EC%9A%B0&tab=cosmo", "",
                List.of(hit), true);
        var media = new SiteSearchService.Tab("media", "미디어", "/search?keyword=%EC%A7%80%EC%9A%B0&tab=media", "",
                List.of(), false, true);
        when(search.searchInitial("지우", null)).thenReturn(
                new SiteSearchService.Page("지우", "cosmo", List.of(cosmo, media)));
        mvc.perform(get("/search").param("keyword", "지우"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("지우 306Z")))
                .andExpect(content().string(containsString(
                        "data-search-load=\"/search?keyword=%EC%A7%80%EC%9A%B0&tab=media&partial=1\"")))
                .andExpect(content().string(containsString("불러오는 중")))
                .andExpect(content().string(containsString("search-page.js")))
                // 미룬 분류가 있으면 '결과 없음'은 숨겨 둔 채로 두었다가 스크립트가 판단한다.
                .andExpect(content().string(not(containsString("사이트 전체에서 검색 결과가 없습니다."))));

        var loaded = new SiteSearchService.Tab("media", "미디어", "/search?keyword=%EC%A7%80%EC%9A%B0&tab=media", "",
                List.of(new SiteSearchService.Hit("지우 MV", "/media/mv/abc", "MV", "")), false);
        when(search.searchTab("지우", "media")).thenReturn(loaded);
        mvc.perform(get("/search").param("keyword", "지우").param("tab", "media").param("partial", "1"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("data-search-section=\"media\"")))
                .andExpect(content().string(containsString("지우 MV")))
                .andExpect(content().string(not(containsString("data-search-load"))))
                .andExpect(content().string(not(containsString("<html"))));

        mvc.perform(get("/search").param("keyword", "지우").param("tab", "nope").param("partial", "1"))
                .andExpect(status().isNotFound());
    }

    @Test
    void allDeferredWithoutHitsKeepsEmptyMessageHiddenForScript() throws Exception {
        var cosmo = new SiteSearchService.Tab("cosmo", "코스모", "/search?keyword=zz&tab=cosmo", "", List.of(), true);
        var media = new SiteSearchService.Tab("media", "미디어", "/search?keyword=zz&tab=media", "", List.of(), false, true);
        when(search.searchInitial("zz", null)).thenReturn(new SiteSearchService.Page("zz", "cosmo", List.of(cosmo, media)));
        mvc.perform(get("/search").param("keyword", "zz"))
                .andExpect(content().string(containsString("hidden data-search-empty")))
                .andExpect(content().string(containsString("사이트 전체에서 검색 결과가 없습니다.")));
    }
}
