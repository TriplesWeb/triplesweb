package com.example.triplesweb.controller;

import com.example.triplesweb.service.*;
import com.example.triplesweb.config.MustacheConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.*;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.hamcrest.Matchers.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(CosmoProfileController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({MustacheConfig.class, CosmoProfileService.class})
class CosmoProfileControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean CosmoCollectionService collections;
    @MockitoBean ObjektService catalog;
    @MockitoBean ArtistSnapshotService artists;

    private void givenProfile() {
        Map<String, Object> card = new LinkedHashMap<>(Map.of("slug", "cream02-hayeon-367z", "member", "HaYeon",
                "objektClass", "Double", "season", "Cream02", "artist", "triples", "collectionId", "Cream02 HaYeon 367Z",
                "hasSerial", true, "serial", "1", "hasImage", false, "hasDetail", false));
        when(collections.search("Fan", 0)).thenReturn(Map.of("nickname", "Fan", "profileUrl", "/cosmo/profiles/Fan",
                "ownedCount", 1, "hasProfileImage", false, "allCards", List.of(card)));
        when(catalog.findCollections("triples")).thenReturn(List.of(Map.of("slug", "cream02-hayeon-367z", "member", "HaYeon", "class", "Double")));
        when(artists.findAll()).thenReturn(List.of());
    }

    @Test void progressPageRendersActualCountsAndNoWalletIdentifiers() throws Exception {
        givenProfile();
        var result = mvc.perform(get("/cosmo/profiles/Fan").param("tab","overview")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Fan")))
                .andExpect(content().string(containsString("전체 현황")))
                .andExpect(content().string(containsString("멤버별 상세")))
                .andExpect(content().string(containsString("전체 수집 현황")))
                .andExpect(content().string(containsString("data-scroll-top")))
                .andExpect(content().string(containsString("profile-overall-pie")))
                .andExpect(content().string(containsString("전체 수집률 100퍼센트")))
                .andExpect(content().string(containsString("aria-valuenow=\"100\"")))
                .andExpect(content().string(containsString("1 / 1종")))
                .andExpect(content().string(containsString("멤버별 진행도 TOP 5")))
                .andExpect(content().string(containsString("profile-top-member-grid")))
                .andExpect(content().string(not(containsString("profile-overview-fold"))))
                .andExpect(content().string(not(containsString("profile-member-picker"))))
                .andExpect(content().string(not(containsString("보유 카드만 보기"))))
                .andExpect(content().string(not(containsString("보유 오브젝트</a>"))))
                .andExpect(content().string(not(containsString("토큰 ID")))).andReturn();
        java.nio.file.Files.writeString(java.nio.file.Path.of("build/profile-progress-preview.html"), result.getResponse().getContentAsString());
    }

    @Test void membersTabShowsPickerWithoutOverviewBreakdown() throws Exception {
        givenProfile();
        mvc.perform(get("/cosmo/profiles/Fan").param("tab", "members"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("profile-member-picker")))
                .andExpect(content().string(containsString("멤버를 선택하면")))
                .andExpect(content().string(not(containsString("시즌별"))))
                .andExpect(content().string(not(containsString("클래스별"))));
    }

    @Test void collectionTabRedirectsToOwnedCollectionPage() throws Exception {
        mvc.perform(get("/cosmo/profiles/Fan").param("tab", "collection").param("member", "HaYeon"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cosmo/profiles/Fan/collection"));
    }

    @Test void missingAndUnavailableProfilesHaveUsefulErrors() throws Exception {
        when(collections.search("Missing", 0)).thenThrow(new IllegalArgumentException("없는 닉네임 입니다."));
        mvc.perform(get("/cosmo/profiles/Missing").param("tab","overview")).andExpect(content().string(containsString("없는 닉네임 입니다.")));
        when(collections.search("Down", 0)).thenThrow(new IllegalStateException("private upstream detail"));
        mvc.perform(get("/cosmo/profiles/Down").param("tab","overview")).andExpect(content().string(containsString("잠시 후 다시 확인")))
                .andExpect(content().string(not(containsString("private upstream detail"))));
    }

    @Test void memberChecklistRendersOwnedAndMissingKindsWithFullImages() throws Exception {
        givenProfile();
        var member = new com.example.triplesweb.entity.Artist();
        member.setName("정하연"); member.setEngName("HaYeon"); member.setColor("#d81055");
        when(artists.findAll()).thenReturn(List.of(member));
        when(catalog.findCollections("triples")).thenReturn(List.of(
                Map.of("slug", "cream02-hayeon-367z", "member", "HaYeon", "class", "Double", "season", "Cream02",
                        "collectionNo", "367Z", "collectionId", "Cream02 HaYeon 367Z", "thumbnailImage", "https://example.com/owned.webp"),
                Map.of("slug", "cream02-hayeon-003z", "member", "HaYeon", "class", "Double", "season", "Cream02",
                        "collectionNo", "003Z", "collectionId", "Cream02 HaYeon 003Z", "thumbnailImage", "https://example.com/missing.webp")));
        var result = mvc.perform(get("/cosmo/profiles/Fan").param("tab", "members").param("member", "hayeon").param("ownership", "progress"))
                .andExpect(status().isOk()).andExpect(content().string(containsString("2종 중 1종 보유 · 1종 미보유")))
                .andExpect(content().string(containsString("--member-color:#d81055")))
                .andExpect(content().string(containsString("profile-member-picker")))
                .andExpect(content().string(containsString("profile-ownership-tabs")))
                .andExpect(content().string(containsString(">보유 1/2장</a>")))
                .andExpect(content().string(containsString(">미보유 1/2장</a>")))
                .andExpect(content().string(containsString("profile-checklist-card is-owned")))
                .andExpect(content().string(containsString("profile-checklist-card is-missing")))
                .andExpect(content().string(containsString("완료한 시즌 숨기기")))
                .andExpect(content().string(containsString("profile-summary-orbit")))
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(not(containsString("시즌별")))).andReturn();
        java.nio.file.Files.writeString(java.nio.file.Path.of("build/profile-checklist-preview.html"), result.getResponse().getContentAsString());
    }

    @Test void allTabShowsBothOwnershipStatesBySeason() throws Exception {
        givenProfile();
        when(catalog.findCollections("triples")).thenReturn(List.of(
            Map.of("slug", "cream02-hayeon-367z", "member", "HaYeon", "class", "Double", "season", "Cream02", "collectionNo", "367Z"),
            Map.of("slug", "other", "member", "HaYeon", "class", "First", "season", "Atom01", "collectionNo", "001A")));
        mvc.perform(get("/cosmo/profiles/Fan").param("tab", "members").param("member", "hayeon").param("ownership", "all"))
            .andExpect(status().isOk())
            .andExpect(content().string(containsString("시즌별 목록")))
            .andExpect(content().string(containsString("profile-checklist-card is-owned")))
            .andExpect(content().string(containsString("profile-checklist-card is-missing")))
            .andExpect(content().string(containsString(">진행도</a>")));
    }

    @Test void membersGroupToolbarOmitsAllFilter() throws Exception {
        givenProfile();
        var html = mvc.perform(get("/cosmo/profiles/Fan").param("tab", "members"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("profile-member-picker")))
                .andReturn().getResponse().getContentAsString();
        int actionsAt = html.indexOf("mpp-toolbar-actions");
        assertThat(actionsAt).isGreaterThanOrEqualTo(0);
        String actions = html.substring(actionsAt, html.indexOf("</div>", actionsAt));
        assertThat(actions).contains(">멤버</a>").contains(">기타 옵젝</a>").doesNotContain(">전체</a>");
    }

    @Test void membersDefaultOwnershipShowsProgressBeforeAllTab() throws Exception {
        givenProfile();
        when(catalog.findCollections("triples")).thenReturn(List.of(
                Map.of("slug", "cream02-hayeon-367z", "member", "HaYeon", "class", "Double", "season", "Cream02",
                        "collectionNo", "367Z", "collectionId", "Cream02 HaYeon 367Z", "thumbnailImage", "https://example.com/owned.webp"),
                Map.of("slug", "cream02-hayeon-003z", "member", "HaYeon", "class", "Double", "season", "Cream02",
                        "collectionNo", "003Z", "collectionId", "Cream02 HaYeon 003Z", "thumbnailImage", "https://example.com/missing.webp")));
        var html = mvc.perform(get("/cosmo/profiles/Fan").param("tab", "members").param("member", "hayeon"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("profile-member-overall")))
                .andExpect(content().string(containsString("profile-season-grid")))
                .andReturn().getResponse().getContentAsString();
        int tabsAt = html.indexOf("profile-ownership-tabs");
        assertThat(tabsAt).isGreaterThanOrEqualTo(0);
        assertThat(html.indexOf(">진행도</a>", tabsAt)).isLessThan(html.indexOf(">전체</a>", tabsAt));
    }

    @Test void ownershipOwnedFilterHidesMissingCardsOnMemberChecklist() throws Exception {
        givenProfile();
        when(catalog.findCollections("triples")).thenReturn(List.of(
                Map.of("slug", "cream02-hayeon-367z", "member", "HaYeon", "class", "Double", "season", "Cream02",
                        "collectionNo", "367Z", "collectionId", "Cream02 HaYeon 367Z", "thumbnailImage", "https://example.com/owned.webp"),
                Map.of("slug", "cream02-hayeon-003z", "member", "HaYeon", "class", "Double", "season", "Cream02",
                        "collectionNo", "003Z", "collectionId", "Cream02 HaYeon 003Z", "thumbnailImage", "https://example.com/missing.webp")));
        mvc.perform(get("/cosmo/profiles/Fan").param("tab", "members").param("member", "hayeon").param("ownership", "owned"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("profile-checklist-card is-owned")))
                .andExpect(content().string(not(containsString("profile-checklist-card is-missing"))))
                .andExpect(content().string(containsString("<p>1/2장</p>")))
                .andExpect(content().string(containsString(">보유 1/2장</a>")))
                .andExpect(content().string(containsString("1 / 2종")))
                .andExpect(content().string(containsString("profile-owned-summary")))
                .andExpect(content().string(containsString("collapse-title")))
                .andExpect(content().string(containsString("collapse-content")))
                .andExpect(content().string(not(containsString("<details open"))))
                .andExpect(content().string(not(containsString("profile-season-heading"))))
                .andExpect(content().string(not(containsString("role=\"progressbar\""))))
                .andExpect(content().string(not(containsString("100%</strong>"))))
                .andExpect(content().string(not(containsString("완료한 시즌 숨기기"))));
    }

    @Test void initialProfileRedirectsToOverview() throws Exception {
        mvc.perform(get("/cosmo/profiles/Fan")).andExpect(redirectedUrl("/cosmo/profiles/Fan?tab=overview"));
        verifyNoInteractions(collections);
    }

    @Test void missingOwnershipViewShowsClassCardsWithoutProgress() throws Exception {
        givenProfile();
        when(catalog.findCollections("triples")).thenReturn(List.of(
                Map.of("slug","cream02-hayeon-367z","member","HaYeon","class","Double","season","Cream02","collectionNo","001Z"),
                Map.of("slug","missing-a","member","HaYeon","class","Double","season","Cream02","collectionNo","002Z"),
                Map.of("slug","missing-b","member","HaYeon","class","Double","season","Cream02","collectionNo","003Z")));
        var result=mvc.perform(get("/cosmo/profiles/Fan").param("tab","members").param("member","HaYeon").param("ownership","missing"))
                .andExpect(status().isOk())                .andExpect(content().string(containsString("<p>2/3장</p>")))
                .andExpect(content().string(containsString(">미보유 2/3장</a>")))
                .andExpect(content().string(containsString("2 / 3종")))
                .andExpect(content().string(containsString("profile-owned-class")))
                .andExpect(content().string(containsString("profile-owned-summary")))
                .andExpect(content().string(containsString("collapse-title")))
                .andExpect(content().string(not(containsString("<details open"))))
                .andExpect(content().string(not(containsString("profile-season-fold"))))
                .andExpect(content().string(not(containsString("%</strong>"))))
                .andExpect(content().string(not(containsString("✓ 완료")))).andReturn();
        java.nio.file.Files.writeString(java.nio.file.Path.of("build/profile-missing-preview.html"),result.getResponse().getContentAsString());
    }
}
