package com.example.triplesweb.controller;

import com.example.triplesweb.config.MustacheConfig;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.entity.UnitMember;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.repository.AlbumRepository;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.ScheduleRepository;
import com.example.triplesweb.repository.UnitRepository;
import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.ChemistryGroupService;
import com.example.triplesweb.service.ChemistryService;
import com.example.triplesweb.service.MediaChannelSyncService;
import com.example.triplesweb.service.MediaGroupCast;
import com.example.triplesweb.service.MediaNavService;
import com.example.triplesweb.service.MediaService;
import com.example.triplesweb.service.MediaViewCountService;
import com.example.triplesweb.service.MediaYoutubeCastService;
import com.example.triplesweb.service.UnitService;
import com.example.triplesweb.util.MemberPortraitOptions;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.jsoup.Jsoup;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.model;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(MediaArchiveController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({MustacheConfig.class, MediaCatalogCache.class, com.example.triplesweb.service.SocialMediaUploadFiles.class})
class MediaArchiveControllerTest {
    @Autowired MockMvc mvc;
    @Autowired ObjectMapper objectMapper;
    @Autowired MediaCatalogCache catalogCache;
    @MockitoBean MediaService media;
    @MockitoBean com.example.triplesweb.service.FileStorageService socialStorage;
    @MockitoBean MediaViewCountService mediaViewCounts;
    @MockitoBean MediaYoutubeCastService youtubeCast;
    @MockitoBean MediaGroupCast groupCast;
    @MockitoBean MediaNavService mediaNav;
    @MockitoBean MediaChannelSyncService youtubeSync;
    @MockitoBean ArtistRepository artistRepository;
    @MockitoBean AlbumRepository albumRepository;
    @MockitoBean ScheduleRepository scheduleRepository;
    @MockitoBean AboutAdminAuth aboutAdminAuth;
    @MockitoBean UnitService unitService;
    @MockitoBean ChemistryService chemistryService;
    @MockitoBean ChemistryGroupService chemistryGroupService;

    @BeforeEach
    void stubs() {
        catalogCache.evict();
        lenient().when(media.detach(any())).thenAnswer(invocation -> invocation.getArgument(0));
        lenient().when(artistRepository.findAll()).thenReturn(List.of());
        lenient().when(albumRepository.findAlbumLinksByMusicVideos(any())).thenReturn(List.of());
        lenient().when(albumRepository.findAlbumLinksByTracks(any())).thenReturn(List.of());
        lenient().when(aboutAdminAuth.isAdmin(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(false);
        List<MediaDto> videos = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            videos.add(video(i, i < 5 ? "shorts" : "contents", "영상 " + i, i < 5 ? "0:40" : "3:11", "2024-05-06"));
        }
        when(media.listAll()).thenReturn(videos);
    }

    @Test
    void catalogRevisionChangesWithTheListingAndDoesNotReadYoutubeOrTheCatalog() throws Exception {
        String initial = catalogCache.revision();
        mvc.perform(get("/api/media/official/catalog-revision"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.revision").value(initial));
        catalogCache.evictAndWarm();
        assertThat(catalogCache.revision()).isNotEqualTo(initial);
        mvc.perform(get("/media/official").param("partial", "1").param("page", "100"))
                .andExpect(status().isOk())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().string(containsString("data-catalog-revision=\"" + catalogCache.revision() + "\"")))
                .andExpect(content().string(containsString("data-current-page=\"2\"")));
        verify(youtubeSync, never()).importFreshShorts();
        verifyNoInteractions(youtubeCast);
    }

    @Test
    void showsPlaylistAndSuggestionsOnlyOnTheAllTab() throws Exception {
        for (String tab : List.of("mv", "signal", "shorts", "music", "contents", "external")) {
            String html = mvc.perform(get("/media/official").param("tab", tab))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(Jsoup.parse(html).select("#mediaPlaylist, #mediaSuggest, [data-playlist-add]")).isEmpty();
        }
    }

    @Test
    void recommendsFiveDistinctVideosFromTheFirstItemsActualTab() throws Exception {
        MediaDto anchor = video(0, "shorts", "서연 지우", "0:37", "2026-11-07");
        List<MediaDto> candidates = new ArrayList<>();
        candidates.add(anchor);
        candidates.add(video(1, "mv", "뮤직비디오", "4:00", "2026-11-07"));
        for (int i = 2; i <= 10; i++) {
            candidates.add(video(i, "shorts", "쇼츠 " + i, "0:38", "2026-11-08"));
        }
        candidates.add(candidates.get(2));
        when(media.findOne(MediaTab.MV, anchor.getYoutubeId())).thenReturn(Optional.of(anchor));
        when(media.allByTab("shorts")).thenReturn(candidates);

        String response = mvc.perform(get("/api/media/official/recommendations")
                        .param("youtubeId", anchor.getYoutubeId()).param("tab", "mv"))
                .andExpect(status().isOk())
                .andExpect(header().doesNotExist("Cache-Control"))
                .andExpect(jsonPath("$.length()").value(5))
                .andReturn().getResponse().getContentAsString();
        var rows = objectMapper.readTree(response);
        List<String> ids = new ArrayList<>();
        for (var row : rows) {
            assertThat(row.get("tab").asText()).isEqualTo("shorts");
            ids.add(row.get("youtubeId").asText());
        }
        assertThat(ids).doesNotContain(anchor.getYoutubeId()).doesNotHaveDuplicates();
    }

    @Test
    void acceptsBoundedPersonalizationOnBothRecommendationPaths() throws Exception {
        MediaDto anchor = video(0, "mv", "앵커", "3:11", "2024-05-06");
        MediaDto saved = video(80, "mv", "재생목록", "3:11", "2024-05-06");
        MediaDto other = video(81, "mv", "추천", "3:11", "2024-05-06");
        when(media.findOne(MediaTab.MV, anchor.getYoutubeId())).thenReturn(Optional.of(anchor));
        when(media.allByTab("mv")).thenReturn(List.of(anchor, saved, other));
        List<String> history = IntStream.rangeClosed(1, 31).mapToObj(i -> "test%07d".formatted(i)).toList();
        Set<String> expected = new java.util.LinkedHashSet<>(history.subList(0, 30));
        expected.add(saved.getYoutubeId());
        when(media.catalogByYoutubeId(expected)).thenReturn(Map.of(saved.getYoutubeId(), saved));

        for (String route : List.of("/api/media/official/recommendations", "/media/recommendations.json")) {
            mvc.perform(get(route).param("youtubeId", anchor.getYoutubeId()).param("tab", "mv")
                            .param("history", "invalid, " + history.get(0) + "," + history.get(0) + "," + String.join(",", history))
                            .param("playlist", saved.getYoutubeId() + ",bad," + saved.getYoutubeId()))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Cache-Control", "private, no-store"))
                    .andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].youtubeId").value(other.getYoutubeId()));
            mvc.perform(get(route).param("youtubeId", anchor.getYoutubeId()).param("tab", "mv")
                            .param("history", "").param("playlist", ""))
                    .andExpect(status().isOk())
                    .andExpect(header().doesNotExist("Cache-Control"))
                    .andExpect(jsonPath("$.length()").value(2));
        }
        verify(media, org.mockito.Mockito.times(2)).catalogByYoutubeId(expected);
    }

    @Test
    void fiveColumnsPageThirtyVideosAndPreserveLayoutInNavigation() throws Exception {
        List<MediaDto> entries = new ArrayList<>();
        for (int i = 0; i < 65; i++) {
            entries.add(video(i, "contents", "공연 " + i, "3:10", "2026-11-23"));
        }
        when(media.allByTab("contents")).thenReturn(entries);
        List<String> seen = new ArrayList<>();
        for (int pageNumber = 1; pageNumber <= 3; pageNumber++) {
            String html = mvc.perform(get("/media/official").queryParam("tab", "contents")
                            .queryParam("cols", "5").queryParam("q", "공연")
                            .queryParam("page", String.valueOf(pageNumber)))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            var page = Jsoup.parse(html);
            assertThat(page.select(".media-grid").attr("data-cols")).isEqualTo("5");
            var cards = page.select(".media-grid article.media-card a");
            assertThat(cards).hasSize(pageNumber == 3 ? 5 : 30);
            seen.addAll(cards.eachAttr("data-ytid"));
            assertThat(page.select(".ar-pager a[href]").eachAttr("href"))
                    .allSatisfy(href -> assertThat(href).contains("cols=5", "tab=contents", "&q="));
            assertThat(page.select(".ar-page-jump input[name=cols]").val()).isEqualTo("5");
        }
        assertThat(seen).hasSize(65).doesNotHaveDuplicates();
        mvc.perform(get("/media/official").queryParam("tab", "contents").queryParam("cols", "5").queryParam("go", "2"))
                .andExpect(redirectedUrl("/media/official?tab=contents&cols=5&page=2"));
    }

    @Test
    void unclassifiedSecretSeasonTwoShowsItsSubsection() throws Exception {
        MediaDto season = video(80, "secret", "S16 Mayu 마유 | SecretBase season2", "6:22", "2026-12-03");
        when(media.listAll()).thenReturn(List.of(season));

        String html = mvc.perform(get("/media/official"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(html).select(".media-card__kind").eachText())
                .containsExactly("시크릿베이스 · 시즌2");
        verify(mediaViewCounts, atLeastOnce()).apply(any());
    }

    @Test
    void initialScreenKeepsShortLengthLongFormAndLimitsShortsToTheirSection() throws Exception {
        MediaDto clip = video(70, "external", "안정 연하와 햇살 연상", "0:11", "2026-12-04");
        clip.setChannelId(MediaSubsection.CHAEYEON_CHANNEL);
        MediaDto full = video(71, "external", "긴 외부 영상", "4:12", "2026-12-03");
        MediaDto reel = video(72, "shorts", "릴스 한 편", "0:20", "2026-12-02");
        when(media.listAll()).thenReturn(List.of(clip, full, reel));
        when(media.allByTab("external")).thenReturn(List.of(clip, full));

        String home = mvc.perform(get("/media/official"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document homePage = Jsoup.parse(home);
        assertThat(homePage.select(".media-archive .media-card__title").eachText())
                .contains("안정 연하와 햇살 연상", "긴 외부 영상")
                .doesNotContain("릴스 한 편");
        assertThat(homePage.select(".media-shorts .media-short__caption strong").eachText())
                .containsExactly("릴스 한 편");

        String external = mvc.perform(get("/media/official").param("tab", "external"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(external).select(".media-archive .media-card__title").eachText())
                .containsExactlyInAnyOrder("안정 연하와 햇살 연상", "긴 외부 영상");
    }

    @Test
    void pagesArchiveAndLimitsVisibleCards() throws Exception {
        Artist artist = new Artist();
        artist.setName("윤서연");
        artist.setEngName("SeoYeon");
        artist.setProfileImage("/portrait.png");
        when(artistRepository.findAll()).thenReturn(List.of(artist));
        String first = mvc.perform(get("/media/official"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("@triplescosmos")))
                .andExpect(content().string(containsString("등록순")))
                .andExpect(content().string(containsString("삭제 하시겠습니까?")))
                .andExpect(content().string(not(containsString("채널 동기화"))))
                .andExpect(content().string(containsString("ar-page-jump")))
                .andExpect(content().string(containsString("name=\"go\"")))
                .andExpect(content().string(containsString("Shorts와 릴스 전체 보기")))
                .andExpect(content().string(containsString("추천 동영상")))
                .andExpect(content().string(not(containsString("쇼츠 추가"))))
                .andExpect(content().string(containsString("Shorts &amp; 릴스")))
                .andExpect(content().string(containsString("직캠")))
                .andExpect(content().string(containsString("음방")))
                .andExpect(content().string(containsString("외부 콘텐츠")))
                .andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document document = Jsoup.parse(first);
        assertThat(document.select("article.media-card")).hasSize(24);
        assertThat(document.select(".media-playlist__head .media-playlist-add")).hasSize(1);
        assertThat(document.select("article.media-card [data-admin-only] .media-card__edit.site-btn--primary")).hasSize(24);
        assertThat(document.select("article.media-card .media-card__actions[data-admin-only] form[data-media-delete]"))
                .hasSize(24);
        assertThat(document.select("[data-short-add]")).isEmpty();
        assertThat(document.select(".media-short__actions [data-media-edit]")).hasSize(5);
        assertThat(document.select(".media-shorts.is-preview .media-short__actions [data-media-edit]")).hasSize(5);
        assertThat(document.select(".media-short__actions [data-media-edit]").eachAttr("data-tab"))
                .containsOnly("shorts");
        assertThat(document.select(".media-shorts.is-preview form[data-media-delete]")).isEmpty();
        assertThat(document.select("#mediaAddModal")).hasSize(1);
        for (String mode : List.of("Add", "Edit")) {
            var form = document.selectFirst("#media" + mode + "Form");
            assertThat(form).isNotNull();
            assertThat(form.select(".ar-dialog-body > .ar-date-field:first-child [name=publishedOn]")).hasSize(1);
            assertThat(form.select(".member-portrait-picker [data-keep-option=true]")).hasSize(1);
            assertThat(form.select("[data-unit-checks], [data-artist-inputs]")).hasSize(2);
            assertThat(form.select(".ar-dialog-foot [role=status]")).hasSize(1);
            assertThat(form.select("textarea[name=description]")).hasSize(mode.equals("Edit") ? 1 : 0);
        }
        assertThat(document.select("#mediaAddOpen.ar-submit")).hasSize(1);
        assertThat(document.select("#mediaAddForm [name=provider], #mediaAddForm [name=sourceUrl]")).isEmpty();
        assertThat(document.select("#mediaSocialOpen[data-admin-only]")).hasSize(1);
        var socialForm = document.selectFirst("#mediaSocialModal form#mediaSocialForm");
        assertThat(socialForm).isNotNull();
        assertThat(socialForm.attr("action")).isEqualTo("/media/official/social/upload");
        assertThat(socialForm.attr("enctype")).isEqualTo("multipart/form-data");
        assertThat(socialForm.select("select[name=provider] option").eachAttr("value"))
                .containsExactly("TIKTOK", "INSTAGRAM");
        assertThat(socialForm.select("input[type=file][name=video], input[type=file][name=cover]")).hasSize(2);
        assertThat(socialForm.select("textarea[name=description]")).isEmpty();
        assertThat(socialForm.select("label.ar-date-field").eachText()).containsExactly("공개일 (비우면 오늘)");
        assertThat(socialForm.select("select[name=tab]")).isEmpty();
        assertThat(socialForm.select("input[type=hidden][name=tab]").eachAttr("value")).containsExactly("shorts");
        assertThat(socialForm.select("label:has(#mediaSocialSub)").text()).startsWith("하위 탭");
        assertThat(socialForm.select("#mediaSocialSub, #media-social-picker, [data-artist-inputs]"))
                .extracting(node -> node.id()).containsExactly("mediaSocialSub", "media-social-picker", "");
        assertThat(document.select("#mediaPickModal #mediaPickConfirm").text()).isEqualTo("선택 완료");
        assertThat(document.select("#mediaPickModal #mediaPickCount[role=status][aria-live=polite] + #mediaPickConfirm"))
                .hasSize(1);
        assertThat(document.select("#mediaPickMini")).hasSize(1);
        assertThat(document.select("#mediaMemberPanel")).hasSize(1);
        assertThat(document.select("#mediaPickPager")).hasSize(1);
        assertThat(document.select("#ytModalUnit.media-player-units")).hasSize(1);
        assertThat(document.select("#ytModalDelete[data-confirm-compact]")).hasSize(1);
        assertThat(document.select("#ytModalDelete").attr("data-confirm-accept")).isEqualTo("삭제");
        assertThat(document.select("#mediaEditTab option")).hasSize(9);
        assertThat(document.select("#mediaPickMemberToggle")).hasSize(1);
        assertThat(document.select("#mediaPickMemberModal")).hasSize(1);
        assertThat(document.select("[data-media-cols-select] option").eachText()).containsExactly("3줄", "4줄", "5줄");
        assertThat(document.select("[data-media-cols-select] option[selected]").attr("value")).isEqualTo("3");
        assertThat(document.select(".media-feature__head h2").text()).isEqualTo("재생목록");
        assertThat(document.select(".media-channel").attr("aria-label")).isEqualTo("YouTube 채널");
        assertThat(document.select(".media-channel").text().trim()).isEmpty();
        assertThat(document.select(".media-short__kind").eachText()).containsOnly("Shorts & 릴스 · 챌린지");
        assertThat(document.select(".media-archive .media-card__title").eachText())
                .noneMatch(title -> title.equals("영상 0") || title.equals("영상 1"));

        String second = mvc.perform(get("/media/official").param("page", "2"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document secondPage = Jsoup.parse(second);
        assertThat(secondPage.select("article.media-card")).hasSize(1);
        assertThat(secondPage.select(".ar-page-jump-meta").text()).isEqualTo("2/2");
    }

    @Test
    void longFormDeleteRefreshKeepsAnEmptyPageAndOffersAnExplicitReturn() throws Exception {
        MediaDto clip = video(43, "contents", "테스트 영상", "4:00", "2026-10-24");
        List<MediaDto> clips = new ArrayList<>();
        for (int i = 0; i < 24; i++) clips.add(video(i, "contents", "테스트 " + i, "4:00", "2026-10-23"));
        clips.add(clip);
        when(media.allByTab("contents")).thenReturn(clips);
        when(media.remove(clip.getYoutubeId())).thenAnswer(invocation -> clips.remove(clip));
        String listPath = "/media/official?tab=contents&q=테스트&sort=oldest&page=2";
        mvc.perform(post("/media/official/{id}/delete", clip.getYoutubeId())
                        .param("tab", "contents").param("returnTo", listPath)
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isNoContent());
        verify(aboutAdminAuth).requireAdmin(any(), any());
        verify(media).remove(clip.getYoutubeId());
        var kept = mvc.perform(get("/media/official").param("tab", "contents").param("q", "테스트")
                        .param("sort", "oldest").param("page", "2").param("partial", "1")
                        .header("X-Media-Keep-Page", "1"))
                .andExpect(status().isOk()).andReturn();
        var document = Jsoup.parse(kept.getResponse().getContentAsString());
        assertThat(document.select("main.media-shell").attr("data-current-page")).isEqualTo("2");
        assertThat(document.select("article.media-card")).isEmpty();
        assertThat(document.select(".media-empty").text()).isEqualTo("현재 페이지에 영상이 없습니다.");
        assertThat(document.select(".ar-pager-step[href]").attr("href"))
                .startsWith("/media/official?page=1&tab=contents&sort=oldest").contains("&q=");
        assertThat(document.select(".ar-page-jump-field input").val()).isEqualTo("1");
    }

    @Test
    void addAndEditModalsFollowSavedTabsAndSubsections() throws Exception {
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, List.of(
                new MediaNavService.TabDef("fancam", "직캠", "sub", "media-subtabs", "직캠",
                        List.of(new MediaNavService.SubDef("group", "단체"), new MediaNavService.SubDef("solo", "개인"))),
                new MediaNavService.TabDef("stage", "무대", "sub", "media-subtabs", "무대",
                        List.of(new MediaNavService.SubDef("encore", "앵콜")))
        )));

        String html = mvc.perform(get("/media/official").param("tab", "stage"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document document = Jsoup.parse(html);
        assertThat(document.select("#mediaAddTab option").eachText()).containsExactly("직캠", "무대");
        assertThat(document.select("#mediaEditTab option").eachText()).containsExactly("직캠", "무대");
        assertThat(document.select("#mediaSocialForm select[name=tab]")).isEmpty();
        assertThat(document.select("#mediaPickTab option").eachText()).containsExactly("전체", "직캠", "무대");
        assertThat(document.select("#mediaAddSub option").eachText()).containsExactly("전체");
        assertThat(document.select("#mediaEditSub option").eachText()).containsExactly("전체");
        assertThat(document.getElementById("mediaNavChoices").data())
                .contains("\"stage\"")
                .contains("앵콜")
                .contains("encore")
                .contains("단체");
        assertThat(html).contains("해당 유닛의 멤버 한 명을 누르면 그 멤버만 선택됩니다.");
    }

    private static final String SOCIAL_VIDEO = "/uploads/videos/media-social/2026-12-21/" + "a".repeat(32) + ".webm";
    private static final String SOCIAL_COVER = "/uploads/images/media-social/2026-12-21/" + "b".repeat(32) + ".jpg";

    private static org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder socialUpload() {
        return org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/media/official/social/upload")
                .file(new org.springframework.mock.web.MockMultipartFile("video", "clip.webm", "video/webm",
                        new byte[]{0x1a, 0x45, (byte) 0xdf, (byte) 0xa3}))
                .file(new org.springframework.mock.web.MockMultipartFile("cover", "cover.jpg", "image/jpeg",
                        new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff}));
    }

    @Test
    void guestsCannotUploadSocialFiles() throws Exception {
        org.mockito.Mockito.doThrow(new org.springframework.web.server.ResponseStatusException(
                org.springframework.http.HttpStatus.FORBIDDEN)).when(aboutAdminAuth).requireAdmin(any(), any());
        mvc.perform(socialUpload().param("provider", "TIKTOK")).andExpect(status().isForbidden());
        verifyNoInteractions(socialStorage);
        verify(media, never()).registerMedia(any(), any(), any());
    }

    @Test
    void uploadsFilesAndUsesTheStorageKeyWithoutYoutube() throws Exception {
        String key = "ig:Reel_1";
        String url = "https://www.instagram.com/reel/Reel_1/";
        Artist artist = new Artist();
        artist.setName("코토네");
        when(artistRepository.findAll()).thenReturn(List.of(artist));
        when(socialStorage.saveWithMeta(any(), org.mockito.ArgumentMatchers.eq("media-social")))
                .thenReturn(com.example.triplesweb.entity.SavedMeta.builder().url(SOCIAL_VIDEO).build(),
                        com.example.triplesweb.entity.SavedMeta.builder().url(SOCIAL_COVER).build());
        mvc.perform(socialUpload().param("provider", "INSTAGRAM").param("sourceUrl", url).param("title", "릴스 제목")
                        .param("youtubeId", "abcdefghijk").param("videoUrl", "/uploads/videos/evil.mp4")
                        .param("coverUrl", "/uploads/images/evil.jpg").param("providerPostId", "injected")
                        .param("views", "99").param("tab", " shorts ").param("subsection", "challenge")
                        .param("description", "이 설명은 저장하지 않음")
                        .param("artistNames", "코토네"))
                .andExpect(status().isNoContent());
        verify(media).registerMedia(org.mockito.ArgumentMatchers.eq("shorts"),
                org.mockito.ArgumentMatchers.argThat(form -> form.getYoutubeId().matches("ig:[a-f0-9]{20}")
                        && form.isSocial() && form.isAddFirst() && url.equals(form.getSourceUrl())
                        && SOCIAL_VIDEO.equals(form.getVideoUrl()) && SOCIAL_COVER.equals(form.getCoverUrl())
                        && form.getViews() == null && "shorts".equals(form.getTab())
                        && form.getDescription() == null && "challenge".equals(form.getSubsection())),
                org.mockito.ArgumentMatchers.eq("코토네"));
        mvc.perform(post("/media/official/new").param("provider", "TIKTOK"))
                .andExpect(status().isBadRequest()).andExpect(content().string(
                        "릴스·TikTok은 「릴스·틱톡 업로드」 버튼으로 등록해 주세요."));
        when(media.updateDetails(key, null, null, "", "all", null, "새 제목", null, "")).thenReturn(true);
        mvc.perform(post("/media/official/{youtubeId}/edit", key).param("title", "새 제목").param("sourceUrl", "")
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/media/official/{youtubeId}/delete", key).header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isNoContent());
        verify(media).remove(key);
        mvc.perform(get("/api/media/official/youtube-members").param("youtubeId", key))
                .andExpect(status().isOk()).andExpect(content().json("[]"));
        verifyNoInteractions(youtubeCast);
        verify(media, never()).makeYoutubeInfo(any());
    }

    @Test
    void rejectsInvalidProviderSourceAndMissingCoverBeforeStorage() throws Exception {
        mvc.perform(socialUpload().param("provider", "YOUTUBE")).andExpect(status().isBadRequest());
        mvc.perform(socialUpload().param("provider", "TIKTOK").param("sourceUrl", "https://instagram.com/reel/Abc"))
                .andExpect(status().isBadRequest());
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart("/media/official/social/upload")
                        .file(new org.springframework.mock.web.MockMultipartFile("video", "clip.webm", "video/webm",
                                new byte[]{0x1a, 0x45, (byte) 0xdf, (byte) 0xa3}))
                        .param("provider", "TIKTOK"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(socialStorage);
    }

    @Test
    void removesSavedFilesWhenRegistrationFails() throws Exception {
        when(socialStorage.saveWithMeta(any(), org.mockito.ArgumentMatchers.eq("media-social")))
                .thenReturn(com.example.triplesweb.entity.SavedMeta.builder().url(SOCIAL_VIDEO).build(),
                        com.example.triplesweb.entity.SavedMeta.builder().url(SOCIAL_COVER).build());
        org.mockito.Mockito.doThrow(new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.CONFLICT, "이미 등록된 영상입니다."))
                .when(media).registerMedia(org.mockito.ArgumentMatchers.eq("shorts"), any(), any());
        mvc.perform(socialUpload().param("provider", "TIKTOK").param("tab", " ")).andExpect(status().isConflict());
        verify(socialStorage).deleteFile(SOCIAL_VIDEO);
        verify(socialStorage).deleteFile(SOCIAL_COVER);
    }

    @Test
    void rejectsOtherUploadTabsBeforeSavingFiles() throws Exception {
        mvc.perform(socialUpload().param("provider", "TIKTOK").param("tab", "mv"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("릴스·틱톡은 Shorts & 릴스 탭에만 올릴 수 있습니다."));
        mvc.perform(socialUpload().param("provider", "TIKTOK").param("tab", "ALL"))
                .andExpect(status().isBadRequest())
                .andExpect(content().string("릴스·틱톡은 Shorts & 릴스 탭에만 올릴 수 있습니다."));
        verifyNoInteractions(socialStorage);
        when(socialStorage.saveWithMeta(any(), org.mockito.ArgumentMatchers.eq("media-social")))
                .thenReturn(com.example.triplesweb.entity.SavedMeta.builder().url(SOCIAL_VIDEO).build(),
                        com.example.triplesweb.entity.SavedMeta.builder().url(SOCIAL_COVER).build());
        mvc.perform(socialUpload().param("provider", "TIKTOK").param("title", "대문자 탭")
                        .param("tab", "SHORTS").param("subsection", "challenge"))
                .andExpect(status().isNoContent());
        verify(media).registerMedia(org.mockito.ArgumentMatchers.eq("shorts"), any(), any());
    }

    @Test
    void exposesSubsectionValidationFailuresFromRegistration() throws Exception {
        when(socialStorage.saveWithMeta(any(), org.mockito.ArgumentMatchers.eq("media-social")))
                .thenReturn(com.example.triplesweb.entity.SavedMeta.builder().url(SOCIAL_VIDEO).build(),
                        com.example.triplesweb.entity.SavedMeta.builder().url(SOCIAL_COVER).build());
        org.mockito.Mockito.doThrow(new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.BAD_REQUEST, "선택한 하위 탭을 다시 확인해 주세요."))
                .when(media).registerMedia(org.mockito.ArgumentMatchers.eq("shorts"), any(), any());
        mvc.perform(socialUpload().param("provider", "TIKTOK").param("subsection", "teaser"))
                .andExpect(status().isBadRequest()).andExpect(content().string("선택한 하위 탭을 다시 확인해 주세요."));
        verify(socialStorage).deleteFile(SOCIAL_VIDEO);
        verify(socialStorage).deleteFile(SOCIAL_COVER);
    }

    @Test
    void placesNewSocialCardsInTheShortsPreviewAndFiltersBySubsection() throws Exception {
        MediaDto mv = video(91, "mv", "뮤비 릴스", "0:20", "2026-12-20");
        MediaDto shorts = video(92, "shorts", "쇼츠 릴스", "0:20", "2026-12-19");
        for (MediaDto item : List.of(mv, shorts)) {
            item.setProvider(com.example.triplesweb.media.MediaProvider.INSTAGRAM);
            item.setProviderPostId("reel" + item.getId());
        }
        shorts.setSubsection("challenge");
        when(media.listAll()).thenReturn(List.of(mv, shorts));
        when(media.allByTab("mv")).thenReturn(List.of(mv));
        when(media.allByTab("shorts")).thenReturn(List.of(shorts));
        var mvPage = Jsoup.parse(mvc.perform(get("/media/official").param("tab", "mv"))
                .andReturn().getResponse().getContentAsString());
        assertThat(mvPage.select(".media-archive .media-card__title").eachText()).containsExactly("뮤비 릴스");
        var shortsPage = Jsoup.parse(mvc.perform(get("/media/official").param("tab", "shorts"))
                .andReturn().getResponse().getContentAsString());
        assertThat(shortsPage.select(".media-shorts .media-short__caption strong").eachText()).containsExactly("쇼츠 릴스");
        var allPage = Jsoup.parse(mvc.perform(get("/media/official").param("tab", "all"))
                .andReturn().getResponse().getContentAsString());
        assertThat(allPage.select(".media-archive .media-card__title").eachText()).containsExactly("뮤비 릴스");
        assertThat(allPage.select(".media-shorts.is-preview .media-short__caption strong").eachText())
                .containsExactly("쇼츠 릴스");
        var searchPage = Jsoup.parse(mvc.perform(get("/media/official").param("q", "쇼츠"))
                .andReturn().getResponse().getContentAsString());
        assertThat(searchPage.select(".media-archive .media-card__title")).isEmpty();
        assertThat(searchPage.select(".media-short__caption strong").eachText()).containsExactly("쇼츠 릴스");
        var categoryPage = Jsoup.parse(mvc.perform(get("/media/official").param("tab", "shorts")
                        .param("shortsCategory", "challenge")).andReturn().getResponse().getContentAsString());
        assertThat(categoryPage.select(".media-short__caption strong").eachText()).containsExactly("쇼츠 릴스");
        var otherCategory = Jsoup.parse(mvc.perform(get("/media/official").param("tab", "shorts")
                        .param("shortsCategory", "collaboration")).andReturn().getResponse().getContentAsString());
        assertThat(otherCategory.select(".media-short__caption strong")).isEmpty();
        shorts.setArtistNames("코토네");
        mv.setArtistNames("코토네");
        var memberPage = Jsoup.parse(mvc.perform(get("/media/official").param("tab", "all")
                        .param("members", "코토네")).andReturn().getResponse().getContentAsString());
        assertThat(memberPage.select(".media-archive .media-card__title").eachText()).containsExactly("뮤비 릴스");
        assertThat(memberPage.select(".media-shorts .media-short__caption strong").eachText())
                .containsExactly("쇼츠 릴스");
        assertThat(allPage.select(".media-archive .media-card")).hasSize(1);
    }

    @Test
    void removesVideoWhenSavingTheCoverFails() throws Exception {
        when(socialStorage.saveWithMeta(any(), org.mockito.ArgumentMatchers.eq("media-social")))
                .thenReturn(com.example.triplesweb.entity.SavedMeta.builder().url(SOCIAL_VIDEO).build())
                .thenThrow(new java.io.IOException("커버 저장 실패"));
        mvc.perform(socialUpload().param("provider", "TIKTOK")).andExpect(status().isInternalServerError())
                .andExpect(content().string("업로드를 저장하지 못했습니다. 다시 시도해 주세요."));
        verify(socialStorage).deleteFile(SOCIAL_VIDEO);
        verify(media, never()).registerMedia(any(), any(), any());
    }

    @Test
    void socialDetailAndPickCatalogExposeTheSourceWithoutYoutubeMarkup() throws Exception {
        String key = "ig:Reel_1";
        String url = "https://www.instagram.com/reel/Reel_1/";
        var reel = MediaDto.builder().id(91L).youtubeId(key).tab("shorts").title("릴스")
                .provider(com.example.triplesweb.media.MediaProvider.INSTAGRAM)
                .providerPostId("Reel_1").sourceUrl(url).videoUrl(SOCIAL_VIDEO).coverUrl(SOCIAL_COVER).build();
        when(media.findOne(MediaTab.MV, key)).thenReturn(java.util.Optional.of(reel));
        when(media.findOne(MediaTab.SHORTS, key)).thenReturn(java.util.Optional.of(reel));
        when(media.listAll()).thenReturn(List.of(reel, video(1, "mv", "유튜브", "2:00", "2026-12-20")));
        String html = mvc.perform(get("/media/official/{youtubeId}", key)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(html).select("[data-social-detail] a").attr("href")).isEqualTo(url);
        assertThat(Jsoup.parse(html).select("iframe")).isEmpty();
        assertThat(Jsoup.parse(html).select("[data-social-detail] video").attr("poster")).isEqualTo(SOCIAL_COVER);
        assertThat(Jsoup.parse(html).select("[data-social-detail] video").attr("src")).isEqualTo(SOCIAL_VIDEO);
        mvc.perform(get("/api/media/official/pick-catalog").param("includeShorts", "true"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].youtubeId").value(key))
                .andExpect(jsonPath("$[0].social").value(true))
                .andExpect(jsonPath("$[0].provider").value("INSTAGRAM"))
                .andExpect(jsonPath("$[0].sourceUrl").value(url))
                .andExpect(jsonPath("$[0].providerLabel").value("Instagram 릴스"))
                .andExpect(jsonPath("$[1].social").value(false));
    }

    @Test
    void socialDetailLinksBackToTheCustomTab() throws Exception {
        MediaDto reel = video(91, "stage", "무대 릴스", "0:20", "2026-12-20");
        reel.setProvider(com.example.triplesweb.media.MediaProvider.INSTAGRAM);
        reel.setProviderPostId("reel91");
        when(media.findOne(MediaTab.MV, reel.getYoutubeId())).thenReturn(java.util.Optional.of(reel));
        when(media.allByTab("stage")).thenReturn(List.of(reel, video(92, "stage", "관련 무대", "2:00", "2026-12-19")));
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, List.of(
                new MediaNavService.TabDef("stage", "무대", "sub", "media-subtabs", "무대", List.of()))));
        String html = mvc.perform(get("/media/official/{youtubeId}", reel.getYoutubeId()))
                .andExpect(status().isOk()).andExpect(model().attribute("tabNameKo", "무대"))
                .andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(html).select("a[href='/media/official?tab=stage']")).hasSize(1);
        assertThat(Jsoup.parse(html).select(".related-card").eachText()).singleElement().asString().contains("관련 무대");
        mvc.perform(get("/media/official/{youtubeId}/edit", reel.getYoutubeId()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/media/official?tab=stage&edit=" + reel.getYoutubeId()));
    }

    @Test
    void urlIsNeverSavedAsATitleAndEditCanExplicitlyReplaceIt() throws Exception {
        String id = "WK2zXhyFK3E";
        String url = "https://www.youtube.com/watch?v=" + id + "&feature=youtu.be";
        when(media.makeYoutubeInfo(id)).thenReturn(java.util.Map.of("title", "", "ok", false));
        mvc.perform(post("/media/official/new").param("youtubeId", url).param("title", url)
                        .param("duration", "4:00").param("views", "12").param("publishedOn", "2026-12-01")
                        .param("tab", "behind").header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isBadRequest()).andExpect(content().string(containsString("제목을 직접 입력하세요")));
        verify(media, never()).registerMedia(any(), any(), any());
        when(media.makeYoutubeInfo(id)).thenReturn(java.util.Map.of("title", "새 제목", "ok", true));
        mvc.perform(post("/media/official/new").param("youtubeId", url).param("title", url)
                        .param("tab", "behind").header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/media/official/new").param("youtubeId", id).param("title", "경로 주입")
                        .param("tab", "behind").param("videoUrl", "/uploads/videos/evil.mp4")
                        .param("coverUrl", "/uploads/images/evil.jpg").param("providerPostId", "injected")
                        .param("sourceUrl", "https://evil.test/x")
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isNoContent());
        var forms = org.mockito.ArgumentCaptor.forClass(MediaDto.class);
        verify(media, org.mockito.Mockito.times(2)).registerMedia(
                org.mockito.ArgumentMatchers.eq("behind"), forms.capture(), org.mockito.ArgumentMatchers.eq(""));
        assertThat(forms.getAllValues().get(0).getYoutubeId()).isEqualTo(id);
        assertThat(forms.getAllValues().get(0).getTitle()).isEqualTo("새 제목");
        MediaDto injected = forms.getAllValues().get(1);
        assertThat(injected.getYoutubeId()).isEqualTo(id);
        assertThat(injected.getVideoUrl()).isNull();
        assertThat(injected.getCoverUrl()).isNull();
        assertThat(injected.getProviderPostId()).isNull();
        assertThat(injected.getSourceUrl()).isNull();
        when(media.updateDetails(id, null, null, "", "behind", null, "새 제목")).thenReturn(true);
        mvc.perform(post("/media/official/" + id + "/edit").param("title", url).param("tab", "behind")
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isNoContent());
        verify(media).updateDetails(id, null, null, "", "behind", null, "새 제목");
    }

    @Test
    void ajaxSavesReturnNoNavigationAndTraditionalAddReturnsToTheOriginalPage() throws Exception {
        String youtubeId = "HwTZTz9j2e0";
        String returnTo = "/media/official?tab=signal&page=2&sort=oldest&cols=5";
        when(media.updateDetails(youtubeId, null, null, "", "external", null)).thenReturn(true);
        mvc.perform(post("/media/official/" + youtubeId + "/edit").param("tab", "external")
                        .param("returnTo", returnTo).header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/media/official/new").param("youtubeId", youtubeId).param("tab", "external")
                        .param("title", "테스트 영상").param("returnTo", returnTo)
                        .header("X-Requested-With", "XMLHttpRequest"))
                .andExpect(status().isNoContent());
        mvc.perform(post("/media/official/new").param("youtubeId", youtubeId).param("tab", "external")
                        .param("title", "테스트 영상").param("returnTo", returnTo))
                .andExpect(redirectedUrl(returnTo));
    }

    @Test
    void updatingMediaKeepsTheOriginalTabAndFilters() throws Exception {
        String returnTo = "/media/official?tab=all&page=2&sort=oldest&members=%EC%9C%A4%EC%84%9C%EC%97%B0";
        mvc.perform(post("/media/official/HwTZTz9j2e0/edit")
                        .param("tab", "behind").param("returnTo", returnTo)
                        .param("description", "설명").param("publishedOn", "2026-11-23").param("artistNames", "윤서연"))
                .andExpect(redirectedUrl(returnTo));
        verify(media).updateDetails("HwTZTz9j2e0", "설명", "2026-11-23", "윤서연", "behind", null);

        mvc.perform(post("/media/official/HwTZTz9j2e0/edit")
                        .param("tab", "behind").param("returnTo", "//example.com/media"))
                .andExpect(redirectedUrl("/media/official?tab=behind"));
    }

    @Test
    void memberFilterKeepsEveryVideoThatStoresTheSelectedMember() throws Exception {
        List<String> lineup = MemberPortraitOptions.koreanOrder();
        MediaDto full = video(1, "contents", "단체 무대", "3:20", "2026-11-02");
        full.setArtistNames(String.join(",", lineup));
        MediaDto duo = video(2, "contents", "두 명 영상", "3:30", "2026-11-01");
        duo.setArtistNames("윤서연,정혜린");
        when(media.allByTab("contents")).thenReturn(List.of(full, duo));

        for (int memberCount : List.of(0, 2, 23, 24)) {
            var request = get("/media/official").queryParam("tab", "contents");
            if (memberCount > 0) {
                request.queryParam("members", lineup.subList(0, memberCount).toArray(String[]::new));
            }
            var html = mvc.perform(request).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            var page = Jsoup.parse(html);
            assertThat(page.select(".media-card__title").eachText()).contains("두 명 영상", "단체 무대");
            assertThat(page.select(".media-card__members")).isEmpty();
        }
    }

    @Test
    void memberFilterUsesOnlyStoredCast() throws Exception {
        MediaDto seoyeon = video(1, "fancam", "윤서연 직캠", "3:10", "2026-11-02");
        seoyeon.setArtistNames("윤서연");
        seoyeon.setDescription("#김채연");
        MediaDto empty = video(2, "fancam", "출연 없는 영상", "3:20", "2026-11-01");
        empty.setArtistNames("");
        when(media.allByTab("fancam")).thenReturn(List.of(seoyeon, empty));
        when(groupCast.membersMentioned(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of("김채연"));

        String hers = mvc.perform(get("/media/official").param("tab", "fancam").param("members", "윤서연"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(hers).select(".media-card__title").eachText()).containsExactly("윤서연 직캠");

        String other = mvc.perform(get("/media/official").param("tab", "fancam").param("members", "김채연"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(other).select(".media-card__title")).isEmpty();
    }

    @Test
    void homeShowsFiveNewestShortsBeforeLongFormAndHidesEmptySection() throws Exception {
        var rows = new java.util.ArrayList<MediaDto>();
        for (int i = 1; i <= 6; i++) {
            rows.add(video(80 + i, "shorts", "쇼츠 " + i, "0:20", "2026-12-0" + i));
        }
        rows.add(video(90, "mv", "롱폼", "4:00", "2026-12-07"));
        when(media.listAll()).thenReturn(rows);
        String home = mvc.perform(get("/media/official")).andReturn().getResponse().getContentAsString();
        var page = Jsoup.parse(home);
        assertThat(page.select(".media-shorts.is-preview .media-short__caption strong").eachText())
                .containsExactly("쇼츠 6", "쇼츠 5", "쇼츠 4", "쇼츠 3", "쇼츠 2");
        assertThat(home.indexOf("class=\"media-shorts is-preview")).isLessThan(home.indexOf("class=\"media-archive\""));

        for (int count = 0; count < 5; count++) {
            when(media.listAll()).thenReturn(List.copyOf(rows.subList(0, count)));
            var fewer = Jsoup.parse(mvc.perform(get("/media/official"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            assertThat(fewer.select("section.media-shorts")).hasSize(count == 0 ? 0 : 1);
            assertThat(fewer.select(".media-shorts.is-preview .media-short__caption strong").eachText())
                    .containsExactlyElementsOf(IntStream.iterate(count, i -> i - 1).limit(count)
                            .mapToObj(i -> "쇼츠 " + i).toList());
        }
    }

    @Test
    void homeKeepsLatestShortsForEveryArchiveSort() throws Exception {
        List<MediaDto> shorts = previewShortsFixture();
        MediaDto first = video(100, "mv", "Archive A", "4:00", "2026-12-03");
        MediaDto second = video(101, "mv", "Archive B", "5:00", "2026-12-01");
        MediaDto third = video(102, "mv", "Archive C", "3:00", "2026-12-02");
        first.setViews(30L);
        second.setViews(20L);
        List<MediaDto> archive = List.of(first, second, third);
        List<MediaDto> combined = new ArrayList<>(shorts);
        combined.addAll(archive);
        when(media.listAll()).thenReturn(List.copyOf(combined));
        Map<String, List<String>> archiveOrders = Map.of(
                "", List.of("Archive A", "Archive C", "Archive B"),
                "latest", List.of("Archive A", "Archive C", "Archive B"),
                "views", List.of("Archive A", "Archive B", "Archive C"),
                "oldest", List.of("Archive B", "Archive C", "Archive A"),
                "viewsAsc", List.of("Archive C", "Archive B", "Archive A"),
                "short", List.of("Archive C", "Archive A", "Archive B"),
                "long", List.of("Archive B", "Archive A", "Archive C"),
                "registered", List.of("Archive C", "Archive B", "Archive A"),
                "not-a-sort", List.of("Archive A", "Archive C", "Archive B"));
        for (var sort : archiveOrders.entrySet()) {
            var request = get("/media/official");
            if (!sort.getKey().isEmpty()) request.param("sort", sort.getKey());
            var result = mvc.perform(request).andExpect(status().isOk()).andReturn();
            var page = Jsoup.parse(result.getResponse().getContentAsString());
            assertThat(page.select(".media-archive .media-card__title").eachText())
                    .as("archive sort: %s", sort.getKey()).containsExactlyElementsOf(sort.getValue());
            var previewIds = page.select(".media-shorts.is-preview .media-short__open").eachAttr("data-ytid");
            assertThat(previewIds).as("preview sort: %s", sort.getKey())
                    .containsExactlyElementsOf(List.of(8, 9, 10, 7, 6).stream()
                            .map(i -> shorts.get(i - 1).getYoutubeId()).toList());
            assertThat(page.select(".media-shorts.is-preview .media-short__meta").eachText())
                    .allMatch(text -> text.contains("조회수"));
            var catalog = objectMapper.readTree(page.getElementById("mediaCatalog").data());
            assertThat(catalog).map(item -> item.path("youtubeId").asText()).startsWith(previewIds.toArray(String[]::new))
                    .hasSize(8);
        }

        when(media.allByTab("shorts")).thenReturn(shorts);
        var shortsPage = Jsoup.parse(mvc.perform(get("/media/official").param("tab", "shorts").param("sort", "views"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(shortsPage.select(".media-shorts.is-preview")).isEmpty();
        assertThat(shortsPage.select(".media-shorts .media-short__open").eachAttr("data-ytid"))
                .containsExactlyElementsOf(List.of(1, 2, 3, 4, 5, 6, 7, 10, 9, 8).stream()
                        .map(i -> shorts.get(i - 1).getYoutubeId()).toList());

        when(media.allByTab("mv")).thenReturn(archive);
        var mvPage = Jsoup.parse(mvc.perform(get("/media/official").param("tab", "mv").param("sort", "oldest"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(mvPage.select(".media-shorts")).isEmpty();
        assertThat(mvPage.select(".media-archive .media-card__title").eachText())
                .containsExactlyElementsOf(archiveOrders.get("oldest"));
    }

    @Test
    void homeTakesLatestShortsFromFilteredResultsWithoutChangingCachedLists() throws Exception {
        List<MediaDto> shorts = previewShortsFixture();
        when(media.listAll()).thenReturn(shorts);
        for (boolean filtered : List.of(false, true, false)) {
            var request = get("/media/official").param("sort", "views");
            if (filtered) request.param("members", "윤서연").param("q", "Match").param("to", "2026-12-09");
            var page = Jsoup.parse(mvc.perform(request)
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            List<Integer> expected = filtered ? List.of(7, 6, 5, 4, 3) : List.of(8, 9, 10, 7, 6);
            assertThat(page.select(".media-shorts.is-preview .media-short__open").eachAttr("data-ytid"))
                    .containsExactlyElementsOf(expected.stream().map(i -> shorts.get(i - 1).getYoutubeId()).toList());
        }

        var ranged = Jsoup.parse(mvc.perform(get("/media/official").param("sort", "views")
                        .param("members", "윤서연").param("q", "Match")
                        .param("from", "2026-12-03").param("to", "2026-12-09")
                        .param("shortsCategory", "challenge"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(ranged.select(".media-shorts.is-preview .media-short__open").eachAttr("data-ytid"))
                .containsExactlyElementsOf(List.of(7, 6, 5, 4, 3).stream()
                        .map(i -> shorts.get(i - 1).getYoutubeId()).toList());
    }

    @Test
    void homePreviewBreaksPublishedDateTiesByIdAndIgnoresBadDates() throws Exception {
        List<MediaDto> tied = IntStream.rangeClosed(1, 7).mapToObj(i -> {
            MediaDto item = video(i, "shorts", "동률 " + i, "0:20", "2026-12-05");
            item.setViews(10L * i);
            return item;
        }).toList();
        when(media.listAll()).thenReturn(tied);
        var tiedPage = Jsoup.parse(mvc.perform(get("/media/official").param("sort", "views"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(tiedPage.select(".media-shorts.is-preview .media-short__open").eachAttr("data-ytid"))
                .containsExactlyElementsOf(List.of(7, 6, 5, 4, 3).stream()
                        .map(i -> tied.get(i - 1).getYoutubeId()).toList());

        MediaDto dated = video(21, "shorts", "날짜 있음", "0:20", "2026-12-10");
        MediaDto missing = video(22, "shorts", "날짜 없음", "0:20", null);
        MediaDto broken = video(23, "shorts", "날짜 이상", "0:20", "not-a-date");
        MediaDto older = video(24, "shorts", "이전 날짜", "0:20", "2026-12-01");
        MediaDto blank = video(25, "shorts", "날짜 공백", "0:20", " ");
        MediaDto extra = video(26, "shorts", "가장 최근", "0:20", "2026-12-11");
        when(media.listAll()).thenReturn(List.of(dated, missing, broken, older, blank, extra));
        var datedPage = Jsoup.parse(mvc.perform(get("/media/official").param("sort", "oldest"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(datedPage.select(".media-shorts.is-preview .media-short__caption strong").eachText())
                .containsExactly("가장 최근", "날짜 있음", "이전 날짜", "날짜 공백", "날짜 이상");
    }

    @Test
    void homePreviewStaysStableAcrossConsecutiveSortChanges() throws Exception {
        List<MediaDto> shorts = previewShortsFixture();
        when(media.listAll()).thenReturn(shorts);
        List<String> latest = List.of(8, 9, 10, 7, 6).stream()
                .map(i -> shorts.get(i - 1).getYoutubeId()).toList();
        for (String sort : List.of("views", "latest", "oldest", "views")) {
            var page = Jsoup.parse(mvc.perform(get("/media/official").param("sort", sort)
                            .header("X-Requested-With", "XMLHttpRequest").param("partial", "1"))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
            assertThat(page.select(".media-shorts.is-preview .media-short__open").eachAttr("data-ytid"))
                    .as("partial preview after sort %s", sort)
                    .containsExactlyElementsOf(latest);
        }
    }

    private static List<MediaDto> previewShortsFixture() {
        return IntStream.rangeClosed(1, 10).mapToObj(i -> {
            int day = switch (i) {
                case 4 -> 3;
                case 8 -> 10;
                case 10 -> 8;
                default -> i;
            };
            MediaDto item = video(i, "shorts", (i == 9 ? "Skip " : "Match ") + i,
                    "0:20", String.format("2026-12-%02d", day));
            item.setViews(100L - 2 * day - (i == 4 ? 1 : 0));
            item.setArtistNames(i == 10 ? "이지우" : "윤서연");
            return item;
        }).toList();
    }

    @Test
    void homePreviewIncludesRecentSocialShortsAndExcludesOlderOnes() throws Exception {
        MediaDto olderYoutube = video(81, "shorts", "유튜브 쇼츠 오래됨", "0:20", "2026-12-01");
        MediaDto newerYoutube = video(82, "shorts", "유튜브 쇼츠 최근", "0:20", "2026-12-03");
        MediaDto midYoutube = video(83, "shorts", "유튜브 쇼츠 중간", "0:20", "2026-12-02");
        MediaDto olderReel = video(84, "shorts", "예전 인스타 릴스", "0:20", "2026-11-30");
        olderReel.setProvider(com.example.triplesweb.media.MediaProvider.INSTAGRAM);
        olderReel.setProviderPostId("reel84");
        MediaDto reel = video(85, "shorts", "인스타 릴스", "0:20", "2026-12-06");
        MediaDto tiktok = video(86, "shorts", "틱톡 영상", "0:20", "2026-12-04");
        reel.setProvider(com.example.triplesweb.media.MediaProvider.INSTAGRAM);
        reel.setProviderPostId("reel85");
        tiktok.setProvider(com.example.triplesweb.media.MediaProvider.TIKTOK);
        tiktok.setProviderPostId("tt86");
        MediaDto longForm = video(90, "mv", "롱폼", "4:00", "2026-12-07");
        when(media.listAll()).thenReturn(List.of(
                olderYoutube, newerYoutube, midYoutube, olderReel, reel, tiktok, longForm));

        var page = Jsoup.parse(mvc.perform(get("/media/official")).andReturn().getResponse().getContentAsString());
        assertThat(page.select(".media-shorts.is-preview .media-short__caption strong").eachText())
                .containsExactly("인스타 릴스", "틱톡 영상", "유튜브 쇼츠 최근", "유튜브 쇼츠 중간", "유튜브 쇼츠 오래됨");
    }

    @Test
    void shortsTabUsesStoredFormatAndShowsMetadata() throws Exception {
        MediaDto shortClip = video(20, "shorts",
                "트리플에스가 말아주는 폭풍 칼군무 퍼포먼스 #MCOUNTDOWN #엠카운트다운 #tripleS",
                "1:39", "2026-10-24");
        shortClip.setYoutubeId("95eQDCrx8jQ");
        shortClip.setArtistNames("코토네");
        MediaDto stage = video(21, "music", "tripleS - Baby Flower 260614 @ INKIGAYO",
                "0:44", "2026-06-14");
        stage.setYoutubeId("0RtEjnwfnPI");
        stage.setChannelId(com.example.triplesweb.media.MediaSubsection.INKIGAYO_CHANNEL);
        when(media.listAll()).thenReturn(List.of(shortClip, stage));
        when(media.allByTab("music")).thenReturn(List.of(stage, shortClip));
        when(media.allByTab("shorts")).thenReturn(List.of(shortClip, stage));

        String shorts = mvc.perform(get("/media/official").param("tab", "shorts"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document shortsPage = Jsoup.parse(shorts);
        assertThat(shortsPage.select(".media-short__actions [data-media-edit]")).hasSize(1);
        assertThat(shortsPage.select(".media-short__actions [data-media-edit]").attr("data-ytid"))
                .isEqualTo(shortClip.getYoutubeId());
        assertThat(shortsPage.select(".media-short__actions[data-admin-only] form[data-media-delete]"))
                .singleElement()
                .satisfies(form -> {
                    assertThat(form.attr("action")).isEqualTo("/media/official/" + shortClip.getYoutubeId() + "/delete");
                    assertThat(form.select("input[name=tab]").val()).isEqualTo("shorts");
                });
        String preview = mvc.perform(get("/media/official"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var previewPage = Jsoup.parse(preview);
        assertThat(previewPage.select(".media-shorts.is-preview form[data-media-delete]")).isEmpty();
        assertThat(previewPage.select(".media-shell .ar-section-title h2").eachText())
                .containsExactly("재생목록", "Shorts & 릴스", "유튜브 아카이브");
        assertThat(previewPage.select("#mediaFilterForm .media-filter-search .search-control input[name=q]")).hasSize(1);
        assertThat(previewPage.select("#mediaFilterForm .objekt-filter-bar > .objekt-filter > .objekt-filter-label").eachText())
                .containsExactly("정렬", "날짜", "멤버");
        assertThat(previewPage.select("#mediaFilterForm .objekt-filter-bar > .ar-member-filter + .media-filter-search")).hasSize(1);
        assertThat(previewPage.select("#mediaPickMini select, #mediaPickMini #mediaPickSearch").eachAttr("id"))
                .containsExactly("mediaPickTab", "mediaPickSub", "mediaPickSort", "mediaPickSearch");
        assertThat(previewPage.select("#ytModalMembers + #ytModalUnit, #ytModalAlbum").eachAttr("id"))
                .containsExactly("ytModalUnit");
        assertThat(previewPage.select("#mediaFilterForm details.media-search-disclosure[open]")).isEmpty();
        assertThat(previewPage.select("details.media-search-disclosure summary").text()).contains("영상 검색");
        assertThat(previewPage.select("#mediaFilterForm .media-filter-search .site-btn--reset")).hasSize(1);
        assertThat(previewPage.select("#ytModal .media-player-summary #ytModalDate[hidden]")).hasSize(1);
        assertThat(previewPage.select(".media-shorts__more a.site-btn").attr("href"))
                .startsWith("/media/official?tab=shorts");
        String layoutFixture = System.getenv("MEDIA_LAYOUT_FIXTURE_DIR");
        if (layoutFixture != null && !layoutFixture.isBlank()) {
            Path directory = Files.createDirectories(Path.of(layoutFixture));
            Files.writeString(directory.resolve("all.html"), preview);
            Files.writeString(directory.resolve("shorts.html"), shorts);
        }
        assertThat(shortsPage.select(".media-short__thumb .media-card__time").text()).isEqualTo("1:39");
        assertThat(shortsPage.select(".media-short__meta").text()).contains("조회수 10", "2026.10.24").doesNotContain("1:39");
        assertThat(shortsPage.select(".media-short__meta time").attr("datetime")).isEqualTo("2026-10-24");
        assertThat(shortsPage.select(".media-short__caption .media-card__members")).isEmpty();
        assertThat(shortsPage.select(".ar-reset[hidden]")).hasSize(1);
        String searched = mvc.perform(get("/media/official").param("tab", "shorts").param("q", "말아주는"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(searched).select(".ar-reset:not([hidden])")).hasSize(1);
        assertThat(Jsoup.parse(searched).select("details.media-search-disclosure[open] input[name=q]").val())
                .isEqualTo("말아주는");
        assertThat(shortsPage.select(".media-short__caption strong").eachText())
                .anyMatch(title -> title.contains("말아주는"));
        assertThat(shortsPage.select(".media-short__caption strong").eachText())
                .noneMatch(title -> title.contains("Baby Flower"));

        String music = mvc.perform(get("/media/official").param("tab", "music"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document musicPage = Jsoup.parse(music);
        assertThat(musicPage.select(".media-archive .media-card__title").eachText())
                .anyMatch(title -> title.contains("Baby Flower"))
                .noneMatch(title -> title.contains("말아주는"));
        assertThat(musicPage.select(".media-card__kind").eachText()).contains("음방 · 인가");
        assertThat(musicPage.select("#mediaSubtabMenu[hidden] .site-section-tab").eachText())
                .containsExactly("전체", "더쇼", "쇼챔", "엠카", "뮤뱅", "음중", "인가", "기타");
        assertThat(musicPage.select(".media-shorts")).isEmpty();
        verify(youtubeSync, atLeastOnce()).importFreshShorts();
    }

    @Test
    void unclassifiedMediaUsesTheOtherSubtab() throws Exception {
        MediaDto practice = video(30, "contents", "Dance Practice", "3:11", "2024-05-06");
        MediaDto teaser = video(31, "contents", "Andless Teaser", "1:00", "2024-05-07");
        MediaDto stage = video(32, "music", "무대 모음", "4:00", "2024-06-01");
        stage.setChannelId("UCother");
        when(media.allByTab("contents")).thenReturn(List.of(practice, teaser));
        when(media.allByTab("music")).thenReturn(List.of(stage));

        String contents = mvc.perform(get("/media/official").param("tab", "contents"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document contentsPage = Jsoup.parse(contents);
        assertThat(contentsPage.select("#mediaSubtabMenu[hidden] .site-section-tab").eachText())
                .containsExactly("전체", "티저", "클립", "라이브", "커버곡", "기타");
        assertThat(contentsPage.select(".media-card__kind").eachText()).contains("기타 컨텐츠 · 기타", "기타 컨텐츠 · 티저");

        String other = mvc.perform(get("/media/official").param("tab", "contents").param("sub", "other"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(other).select(".media-archive .media-card__title").eachText())
                .containsExactly("Dance Practice");

        String music = mvc.perform(get("/media/official").param("tab", "music").param("sub", "other"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document musicPage = Jsoup.parse(music);
        assertThat(musicPage.select(".media-archive .media-card__title").eachText()).containsExactly("무대 모음");
        assertThat(musicPage.select(".media-card__kind").eachText()).containsExactly("음방 · 기타");
    }

    @Test
    void signalEraSubtabsFilterByHausPeriod() throws Exception {
        MediaDto gapyeong = video(1, "signal", "SIGNAL 221130", "8:00", "2022-11-30");
        MediaDto debut = video(2, "signal", "SIGNAL 240520", "8:00", "2024-05-20");
        when(media.allByTab("signal")).thenReturn(List.of(gapyeong, debut));

        String html = mvc.perform(get("/media/official").param("tab", "signal").param("era", "gapyeong"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document document = Jsoup.parse(html);
        assertThat(document.select(".media-era-tabs .site-section-tab").eachText())
                .containsExactly("전체", "가평 HAUS", "도쿄 HAUS", "성수/여의도/남산", "모두 HAUS", "24명 데뷔 이후");
        assertThat(document.select(".media-tabs + #mediaSubtabMenu.media-era-tabs[hidden]")).hasSize(1);
        assertThat(document.select(".media-era-tabs a[aria-current=page]").text()).isEqualTo("가평 HAUS");
        assertThat(document.select("input[name=era]").attr("value")).isEqualTo("gapyeong");
        assertThat(document.select(".media-archive .media-card__title").eachText())
                .anyMatch(title -> title.contains("221130"))
                .noneMatch(title -> title.contains("240520"));
    }

    @Test
    void labelsEachSignalEraBesideTheTabName() throws Exception {
        MediaDto old = video(1, "signal", "SIGNAL 230630", "8:00", "");
        MediaDto recent = video(2, "signal", "SIGNAL 261124", "8:00", "2026-11-24");
        when(media.listAll()).thenReturn(List.of(old, recent));
        when(media.allByTab("signal")).thenReturn(List.of(old, recent));

        String signal = mvc.perform(get("/media/official").param("tab", "signal"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(signal).select(".media-card__kind").eachText())
                .containsExactlyInAnyOrder("SIGNAL · 성수/여의도/남산", "SIGNAL · 24명 데뷔 이후");

        String all = mvc.perform(get("/media/official")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(all).select(".media-card__kind").eachText())
                .containsExactlyInAnyOrder("SIGNAL · 성수/여의도/남산", "SIGNAL · 24명 데뷔 이후");
    }

    @Test
    void deletedSubsectionReturnsItsVideosToTheWholeTabWithoutALabel() throws Exception {
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, List.of(
                new MediaNavService.TabDef("external", "외부 콘텐츠", "sub", "media-subtabs", "외부 콘텐츠 분류",
                        List.of(new MediaNavService.SubDef("chaeyeon", "채연 유튜브"),
                                new MediaNavService.SubDef("trip", "수학여행"),
                                new MediaNavService.SubDef("guest", "게스트")))
        )));
        MediaDto hayeon = video(40, "external", "비하인드 EP.6", "9:19", "2024-05-06");
        hayeon.setChannelId(MediaSubsection.HAYEON_CHANNEL);
        MediaDto trip = video(41, "external", "강화도 수학여행", "27:14", "2024-05-07");
        trip.setSubsection("trip");
        MediaDto guest = video(42, "external", "게스트 영상", "4:00", "2024-05-08");
        guest.setSubsection("guest");
        when(media.allByTab("external")).thenReturn(List.of(hayeon, trip, guest));

        String html = mvc.perform(get("/media/official").param("tab", "external").param("sub", "hayeon"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document page = Jsoup.parse(html);
        assertThat(page.select(".media-card__kind").eachText())
                .containsExactlyInAnyOrder("외부 콘텐츠", "외부 콘텐츠 · 수학여행", "외부 콘텐츠 · 게스트");
        assertThat(page.select(".media-archive .media-card__title").eachText())
                .containsExactlyInAnyOrder("비하인드 EP.6", "강화도 수학여행", "게스트 영상");
        assertThat(page.select(".media-subtabs .site-section-tab").eachText())
                .containsExactly("전체", "채연 유튜브", "수학여행", "게스트");
        assertThat(page.select(".media-subtabs a[aria-current=page]").text()).isEqualTo("전체");
        assertThat(page.select("input[name=sub]")).isEmpty();

        String guestPage = mvc.perform(get("/media/official").param("tab", "external").param("sub", "guest"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(guestPage).select(".media-archive .media-card__title").eachText())
                .containsExactly("게스트 영상");
        String tripPage = mvc.perform(get("/media/official").param("tab", "external").param("sub", "trip"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document tripDocument = Jsoup.parse(tripPage);
        assertThat(tripDocument.select(".media-archive .media-card__title").eachText()).containsExactly("강화도 수학여행");
        assertThat(tripDocument.select(".media-card__kind").eachText()).containsExactly("외부 콘텐츠 · 수학여행");
    }

    @Test
    void aVideoWithSeveralSubsectionsAppearsInEach() throws Exception {
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, List.of(
                new MediaNavService.TabDef("external", "외부 콘텐츠", "sub", "media-subtabs", "외부 콘텐츠 분류",
                        List.of(new MediaNavService.SubDef("trip", "수학여행"),
                                new MediaNavService.SubDef("guest", "게스트")))
        )));
        MediaDto both = video(70, "external", "둘 다", "4:00", "2024-05-07");
        both.setSubsection("guest,trip");
        MediaDto guestOnly = video(71, "external", "게스트만", "4:00", "2024-05-08");
        guestOnly.setSubsection("guest");
        when(media.allByTab("external")).thenReturn(List.of(both, guestOnly));

        String guestPage = mvc.perform(get("/media/official").param("tab", "external").param("sub", "guest"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document guest = Jsoup.parse(guestPage);
        assertThat(guest.select(".media-archive .media-card__title").eachText())
                .containsExactlyInAnyOrder("둘 다", "게스트만");
        assertThat(guest.select(".media-card__kind").eachText())
                .containsExactlyInAnyOrder("외부 콘텐츠 · 게스트 · 수학여행", "외부 콘텐츠 · 게스트");

        String tripPage = mvc.perform(get("/media/official").param("tab", "external").param("sub", "trip"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(tripPage).select(".media-archive .media-card__title").eachText())
                .containsExactly("둘 다");
    }

    @Test
    void unmatchedVideosJoinTheMiscSubsection() throws Exception {
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, List.of(
                new MediaNavService.TabDef("external", "외부 콘텐츠", "sub", "media-subtabs", "외부 콘텐츠 분류",
                        List.of(new MediaNavService.SubDef("chaeyeon", "채연 유튜브"),
                                new MediaNavService.SubDef("misc", "기타"))),
                new MediaNavService.TabDef("music", "음방", "sub", "media-subtabs", "음방 방송",
                        List.of(new MediaNavService.SubDef("inkigayo", "인가"),
                                new MediaNavService.SubDef("other", "그 외")))
        )));
        MediaDto stray = video(50, "external", "이름 없는 방송", "3:00", "2024-05-06");
        stray.setChannelId("UCother");
        MediaDto kept = video(51, "external", "채연 일상", "4:00", "2024-05-07");
        kept.setChannelId(MediaSubsection.CHAEYEON_CHANNEL);
        MediaDto whole = video(52, "external", "전체로 둔 영상", "2:00", "2024-05-08");
        whole.setSubsection("");
        MediaDto stage = video(53, "music", "인가 무대", "3:30", "2024-06-01");
        stage.setChannelId(MediaSubsection.INKIGAYO_CHANNEL);
        MediaDto unknownStage = video(54, "music", "무대 모음", "4:00", "2024-06-02");
        unknownStage.setChannelId("UCother");
        when(media.allByTab("external")).thenReturn(List.of(stray, kept, whole));
        when(media.allByTab("music")).thenReturn(List.of(stage, unknownStage));

        String external = mvc.perform(get("/media/official").param("tab", "external"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document externalPage = Jsoup.parse(external);
        assertThat(externalPage.select(".media-card__kind").eachText())
                .containsExactlyInAnyOrder("외부 콘텐츠 · 기타", "외부 콘텐츠 · 채연 유튜브", "외부 콘텐츠");

        String misc = mvc.perform(get("/media/official").param("tab", "external").param("sub", "misc"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(misc).select(".media-archive .media-card__title").eachText())
                .containsExactly("이름 없는 방송");

        String music = mvc.perform(get("/media/official").param("tab", "music"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(music).select(".media-card__kind").eachText())
                .containsExactlyInAnyOrder("음방 · 인가", "음방 · 그 외");
    }

    @Test
    void wholeSubsectionDropsTheKindLabelAndStaysOutOfASubtab() throws Exception {
        MediaDto chosen = video(43, "external", "비하인드 EP.6", "9:19", "2024-05-06");
        chosen.setChannelId(MediaSubsection.HAYEON_CHANNEL);
        chosen.setSubsection("");
        MediaDto automatic = video(44, "external", "하연 일상", "4:00", "2024-05-07");
        automatic.setChannelId(MediaSubsection.HAYEON_CHANNEL);
        when(media.allByTab("external")).thenReturn(List.of(chosen, automatic));

        String html = mvc.perform(get("/media/official").param("tab", "external"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(html).select(".media-card__kind").eachText())
                .containsExactlyInAnyOrder("외부 콘텐츠", "외부 콘텐츠 · 하연 유튜브");

        String hayeon = mvc.perform(get("/media/official").param("tab", "external").param("sub", "hayeon"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(hayeon).select(".media-archive .media-card__title").eachText())
                .containsExactly("하연 일상");
    }

    @Test
    void unsetVideosFollowEveryTabRule() throws Exception {
        MediaDto season = video(60, "secret", "Secret Base Season 2 #3", "12:00", "2024-05-01");
        MediaDto solo = video(61, "fancam", "윤서연 직캠", "3:10", "2024-05-02");
        MediaDto badge = video(62, "external", "배지전쟁 1화", "5:00", "2024-05-03");
        badge.setChannelId("UCother");
        MediaDto live = video(63, "contents", "시그널 라이브", "18:00", "2024-05-04");
        MediaDto preview = video(64, "shorts", "Episode #SIGNAL", "0:20", "2024-05-05");
        MediaDto era = video(65, "signal", "SIGNAL", "8:00", "2022-11-01");
        MediaDto stage = video(66, "music", "무대", "3:30", "2024-05-06");
        stage.setChannelId(MediaSubsection.INKIGAYO_CHANNEL);
        when(media.allByTab("secret")).thenReturn(List.of(season));
        when(media.allByTab("fancam")).thenReturn(List.of(solo));
        when(media.allByTab("external")).thenReturn(List.of(badge));
        when(media.allByTab("contents")).thenReturn(List.of(live));
        when(media.allByTab("shorts")).thenReturn(List.of(preview));
        when(media.allByTab("signal")).thenReturn(List.of(era));
        when(media.allByTab("music")).thenReturn(List.of(stage));

        assertThat(kinds("secret", null)).containsExactly("시크릿베이스 · 시즌2");
        assertThat(titles("secret", "s2")).containsExactly("Secret Base Season 2 #3");
        assertThat(kinds("fancam", null)).containsExactly("직캠 · 개인");
        assertThat(titles("fancam", "solo")).containsExactly("윤서연 직캠");
        assertThat(kinds("external", null)).containsExactly("외부 콘텐츠 · 배지전쟁");
        assertThat(titles("external", "badge")).containsExactly("배지전쟁 1화");
        assertThat(kinds("contents", null)).containsExactly("기타 컨텐츠 · 라이브");
        assertThat(titles("contents", "live")).containsExactly("시그널 라이브");
        String shorts = page("shorts", null);
        assertThat(shorts).contains("\"subsection\":\"signal-preview\"", "\"subsectionLabel\":\"시그널 미리보기\"");
        assertThat(titles("shorts", "signal-preview")).containsExactly("Episode #SIGNAL");
        assertThat(kinds("signal", null)).containsExactly("SIGNAL · 가평 HAUS");
        assertThat(titles("signal", "gapyeong")).containsExactly("SIGNAL");
        assertThat(kinds("music", null)).containsExactly("음방 · 인가");
        assertThat(titles("music", "inkigayo")).containsExactly("무대");
    }

    private List<String> kinds(String tab, String ignored) throws Exception {
        return Jsoup.parse(page(tab, null)).select(".media-card__kind").eachText();
    }

    private List<String> titles(String tab, String sub) throws Exception {
        String html = page(tab, sub);
        org.jsoup.nodes.Document document = Jsoup.parse(html);
        if ("shorts".equals(tab)) return document.select(".media-short__caption strong").eachText();
        return document.select(".media-archive .media-card__title").eachText();
    }

    private String page(String tab, String sub) throws Exception {
        var request = get("/media/official").param("tab", tab);
        if (sub != null) {
            if ("signal".equals(tab)) request.param("era", sub);
            else if ("shorts".equals(tab)) request.param("shortsCategory", sub);
            else request.param("sub", sub);
        }
        return mvc.perform(request).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
    }

    @Test
    void secretSubtabsStartClosedAndAreControlledByTheActiveTab() throws Exception {
        String html = mvc.perform(get("/media/official").param("tab", "secret"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var page = Jsoup.parse(html);
        assertThat(page.select(".media-tabs a[href=/media/official?tab=secret][aria-controls=mediaSubtabMenu][aria-expanded=false]"))
                .hasSize(1);
        assertThat(page.select(".media-tabs .header-chevron")).isEmpty();
        assertThat(page.select(".media-tabs + #mediaSubtabMenu[hidden] .site-section-tab").eachText())
                .containsExactly("전체", "시즌1", "시즌2");
    }

    @Test
    void modalCatalogKeepsEveryMemberInNumberOrderWithoutAlbumData() throws Exception {
        var clip = video(4, "mv", "All members", "3:11", "2024-05-06");
        var roster = MemberPortraitOptions.koreanOrder();
        var cast = new ArrayList<>(roster);
        Collections.reverse(cast);
        cast.add("S1");
        clip.setArtistNames(String.join(",", cast));
        when(media.allByTab("mv")).thenReturn(List.of(clip));

        String json = Jsoup.parse(page("mv", null)).selectFirst("#mediaCatalog").data();
        var row = objectMapper.readTree(json).get(0);
        List<String> names = new ArrayList<>();
        row.get("memberBadges").forEach(badge -> names.add(badge.get("name").asText()));

        assertThat(names).containsExactlyElementsOf(roster);
        assertThat(row.has("albumId")).isFalse();
        verifyNoInteractions(albumRepository);
    }

    @Test
    void addsChemistryMembersFromTheTitleWithoutSavingThem() throws Exception {
        MediaDto clip = video(9, "signal", "대구즈의 막창 먹방 | SIGNAL 261014", "7:06", "2026-10-14");
        Artist kotone = new Artist();
        kotone.setArtistId(10L);
        kotone.setName("코토네");
        Artist yeonji = new Artist();
        yeonji.setArtistId(12L);
        yeonji.setName("곽연지");
        when(artistRepository.findAll()).thenReturn(List.of(kotone, yeonji));
        when(media.findOne(MediaTab.SIGNAL, clip.getYoutubeId())).thenReturn(Optional.of(clip));
        when(media.allByTab("signal")).thenReturn(List.of(clip));
        when(groupCast.membersMentioned(org.mockito.ArgumentMatchers.eq(clip.getTitle()), org.mockito.ArgumentMatchers.any()))
                .thenReturn(List.of("코토네", "곽연지"));

        String html = mvc.perform(get("/media/official").param("tab", "signal").param("members", "곽연지"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(html).select(".media-card__title")).isEmpty();
        assertThat(html).doesNotContain("\"name\":\"코토네\"", "\"name\":\"곽연지\"");
        assertThat(clip.getArtistNames()).isNull();

        mvc.perform(get("/api/media/official/youtube-members").param("youtubeId", clip.getYoutubeId()).param("tab", "signal"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("코토네"))
                .andExpect(jsonPath("$[0].inferred").value(true))
                .andExpect(jsonPath("$[1].name").value("곽연지"))
                .andExpect(jsonPath("$[1].inferred").value(true));
        assertThat(clip.getArtistNames()).isNull();
    }

    @Test
    void expandsHiddenParentUnitForMemberBadgesAndFiltering() throws Exception {
        MediaDto clip = video(9, "signal", "msnz 연습 현장 | SIGNAL 261014", "7:06", "2026-10-14");
        MediaDto unrelated = video(8, "signal", "연습 현장 | SIGNAL 261014", "7:06", "2026-10-14");
        Artist seoyeon = new Artist();
        seoyeon.setArtistId(1L);
        seoyeon.setName("윤서연");
        Unit parent = new Unit();
        parent.setUnitName("msnz");
        parent.setVisible(false);
        parent.setUnitMembers(List.of(new UnitMember(null, seoyeon, parent)));
        UnitRepository units = mock(UnitRepository.class);
        when(units.findAllForUnitPage()).thenReturn(List.of(parent));
        MediaGroupCast realCast = new MediaGroupCast(chemistryService, chemistryGroupService, units);
        when(groupCast.membersMentioned(org.mockito.ArgumentMatchers.anyString(),
                org.mockito.ArgumentMatchers.nullable(String.class)))
                .thenAnswer(call -> realCast.membersMentioned(call.getArgument(0), call.getArgument(1)));
        when(artistRepository.findAll()).thenReturn(List.of(seoyeon));
        when(media.allByTab("signal")).thenReturn(List.of(unrelated, clip));
        when(media.findOne(MediaTab.SIGNAL, clip.getYoutubeId())).thenReturn(Optional.of(clip));

        String html = mvc.perform(get("/media/official").param("tab", "signal").param("members", "윤서연"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(html).select(".media-card__title")).isEmpty();
        assertThat(html).doesNotContain("\"name\":\"윤서연\"");
        assertThat(clip.getArtistNames()).isNull();
        mvc.perform(get("/api/media/official/youtube-members").param("youtubeId", clip.getYoutubeId())
                        .param("tab", "signal"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].name").value("윤서연"))
                .andExpect(jsonPath("$[0].inferred").value(true));
        verify(units).findAllForUnitPage();
        assertThat(clip.getArtistNames()).isNull();
    }

    @Test
    void addsHashtagBadgesWithoutDuplicatingAliasesOrChangingSavedCast() throws Exception {
        MediaDto video = video(1, "external", "Episode", "8:00", "2026-11-24");
        video.setArtistNames("SeoYeon");
        Artist seoyeon = new Artist();
        seoyeon.setArtistId(1L);
        seoyeon.setName("윤서연");
        seoyeon.setEngName("SeoYeon");
        Artist hayeon = new Artist();
        hayeon.setArtistId(19L);
        hayeon.setName("정하연");
        when(artistRepository.findAll()).thenReturn(List.of(seoyeon, hayeon));
        when(media.findOne(MediaTab.EXTERNAL, video.getYoutubeId())).thenReturn(Optional.of(video));
        when(youtubeCast.findMembers(video.getYoutubeId())).thenReturn(List.of("윤서연", "정하연"));

        mvc.perform(get("/api/media/official/youtube-members")
                        .param("youtubeId", video.getYoutubeId()).param("tab", "external"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].artistId").value(1))
                .andExpect(jsonPath("$[0].inferred").value(false))
                .andExpect(jsonPath("$[1].name").value("정하연"))
                .andExpect(jsonPath("$[1].inferred").value(true))
                .andExpect(jsonPath("$[1].artistId").value(19));
        assertThat(video.getArtistNames()).isEqualTo("SeoYeon");
    }

    @Test
    void marksLiveDescriptionHashtagAsInferredWhenSavedCastIsEmpty() throws Exception {
        MediaDto video = video(1, "shorts", "kiss my soul", "0:19", "2026-11-24");
        when(media.findOne(MediaTab.SHORTS, video.getYoutubeId())).thenReturn(Optional.of(video));
        when(youtubeCast.description(video.getYoutubeId())).thenReturn("#YuBin #유빈");

        mvc.perform(get("/api/media/official/youtube-members")
                        .param("youtubeId", video.getYoutubeId()).param("tab", "shorts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("공유빈"))
                .andExpect(jsonPath("$[0].inferred").value(true));
        assertThat(video.getArtistNames()).isNull();
    }

    @Test
    void treatsSavedAliasAsStoredWhenAnotherMemberIsInferred() throws Exception {
        MediaDto video = video(1, "shorts", "kiss my soul", "0:19", "2026-11-24");
        video.setArtistNames("유빈");
        when(media.findOne(MediaTab.SHORTS, video.getYoutubeId())).thenReturn(Optional.of(video));
        when(youtubeCast.description(video.getYoutubeId())).thenReturn("#YuBin #유빈 #Hayeon");
        when(youtubeCast.findMembers(video.getYoutubeId())).thenReturn(List.of("공유빈", "정하연"));

        mvc.perform(get("/api/media/official/youtube-members")
                        .param("youtubeId", video.getYoutubeId()).param("tab", "shorts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].name").value("공유빈"))
                .andExpect(jsonPath("$[0].inferred").value(false))
                .andExpect(jsonPath("$[1].name").value("정하연"))
                .andExpect(jsonPath("$[1].inferred").value(true));
        assertThat(video.getArtistNames()).isEqualTo("유빈");
    }

    @Test
    void returnsNoBadgesWhenLiveCastMatchesSavedCast() throws Exception {
        MediaDto video = video(1, "shorts", "kiss my soul", "0:19", "2026-11-24");
        video.setArtistNames("공유빈");
        when(media.findOne(MediaTab.SHORTS, video.getYoutubeId())).thenReturn(Optional.of(video));
        when(youtubeCast.description(video.getYoutubeId())).thenReturn("#YuBin #유빈");
        when(youtubeCast.findMembers(video.getYoutubeId())).thenReturn(List.of("공유빈"));

        mvc.perform(get("/api/media/official/youtube-members")
                        .param("youtubeId", video.getYoutubeId()).param("tab", "shorts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test
    void skipsYoutubeForUnknownVideosAndCompleteLineups() throws Exception {
        MediaDto video = video(1, "contents", "Group video", "8:00", "2026-11-24");
        video.setArtistNames(String.join(",", MemberPortraitOptions.koreanOrder()));
        when(media.findOne(MediaTab.CONTENTS, video.getYoutubeId())).thenReturn(Optional.of(video));

        for (String id : List.of(video.getYoutubeId(), "abcdefghijk")) {
            mvc.perform(get("/api/media/official/youtube-members").param("youtubeId", id).param("tab", "contents"))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        }
        verifyNoInteractions(youtubeCast);
    }

    @Test
    void signalFiltersKeepTheSelectedTabAndHausPeriod() throws Exception {
        MediaDto earlier = video(1, "signal", "코토네 SIGNAL 221130", "8:00", "2022-11-30");
        MediaDto oldest = video(2, "signal", "코토네 SIGNAL 230720", "8:00", "2023-07-20");
        MediaDto newer = video(3, "signal", "코토네 SIGNAL 240420", "8:00", "2024-04-20");
        MediaDto otherTab = video(4, "contents", "코토네 SIGNAL 230730", "8:00", "2023-07-30");
        oldest.setArtistNames("코토네");
        newer.setArtistNames("코토네");
        earlier.setArtistNames("코토네");
        otherTab.setArtistNames("코토네");
        when(media.allByTab("signal")).thenReturn(List.of(newer, otherTab, earlier, oldest));

        String html = mvc.perform(get("/media/official").param("tab", "signal").param("era", "allHaus")
                        .param("sort", "oldest").param("q", "코토네").param("members", "코토네")
                        .param("from", "2022-01-01").param("to", "2024-12-31").param("kind", "shorts"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        var document = Jsoup.parse(html);
        assertThat(document.select(".media-archive .media-card__title").eachText())
                .containsExactly(oldest.getTitle(), newer.getTitle());
        assertThat(document.select("#mediaFilterForm input[name=tab]").val()).isEqualTo("signal");
        assertThat(document.select("#mediaFilterForm input[name=era]").val()).isEqualTo("allHaus");
        assertThat(document.select(".ar-reset").attr("href")).isEqualTo("/media/official?tab=signal");
        assertThat(document.select("#mediaFilterForm input[name=kind], .media-shorts")).isEmpty();
        assertThat(document.getElementById("mediaCatalog").data()).contains("\"signalEra\":\"allHaus\"");
    }

    @Test
    void shortsSubtabsKeepTheirCategoryAcrossSearchAndPagination() throws Exception {
        List<MediaDto> matches = new ArrayList<>();
        for (int i = 0; i < 26; i++) {
            MediaDto video = video(i, "shorts", "Episode collaboration " + i, "0:29", "2026-11-24");
            video.setChannelId("UChhKBlh_wvspTh5n4mL0b5g");
            matches.add(video);
        }
        matches.add(video(40, "shorts", "Episode #SIGNAL_261124", "0:39", "2026-11-24"));
        matches.add(video(41, "shorts", "Episode regular challenge", "0:30", "2026-11-24"));
        matches.add(video(42, "contents", "Episode long-form", "2:00", "2026-11-24"));
        when(media.allByTab("shorts")).thenReturn(matches);

        String html = mvc.perform(get("/media/official").param("tab", "shorts").param("shortsCategory", "collaboration")
                        .param("sort", "oldest").param("q", "Episode").param("page", "2"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        var document = Jsoup.parse(html);
        assertThat(document.select(".media-shorts-tabs .site-section-tab").eachText())
                .containsExactly("전체", "챌린지 품앗이", "챌린지", "시그널 미리보기");
        assertThat(document.select(".media-shorts-tabs [aria-current=page]").text())
                .isEqualTo("챌린지 품앗이");
        assertThat(document.select(".media-short__caption strong").eachText())
                .containsExactly("Episode collaboration 24", "Episode collaboration 25");
        assertThat(document.select("#mediaFilterForm input[name=shortsCategory], .ar-page-jump input[name=shortsCategory]"))
                .hasSize(2).allMatch(input -> "collaboration".equals(input.val()));
        assertThat(document.select(".ar-pager-num").eachAttr("href"))
                .allSatisfy(href -> assertThat(href).contains("shortsCategory=collaboration", "q=Episode"));
        assertThat(document.select(".ar-reset").attr("href")).isEqualTo("/media/official?tab=shorts");

        for (String[] scope : List.of(
                new String[]{"signal-preview", "Episode #SIGNAL_261124"},
                new String[]{"challenge", "Episode regular challenge"})) {
            String filtered = mvc.perform(get("/media/official").param("tab", "shorts").param("shortsCategory", scope[0]))
                    .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
            assertThat(Jsoup.parse(filtered).select(".media-short__caption strong").eachText()).containsExactly(scope[1]);
        }
    }

    @Test
    void pinnedShortsCategoryOverridesTheTitleGuess() throws Exception {
        MediaDto pinned = video(1, "shorts", "Episode regular challenge", "0:20", "2026-11-24");
        pinned.setSubsection("signal-preview");
        MediaDto guessed = video(2, "shorts", "Episode #SIGNAL_261124", "0:20", "2026-11-24");
        when(media.allByTab("shorts")).thenReturn(List.of(pinned, guessed));

        String preview = mvc.perform(get("/media/official").param("tab", "shorts").param("shortsCategory", "signal-preview"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(preview).select(".media-short__caption strong").eachText())
                .containsExactlyInAnyOrder("Episode regular challenge", "Episode #SIGNAL_261124");

        String challenge = mvc.perform(get("/media/official").param("tab", "shorts").param("shortsCategory", "challenge"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(Jsoup.parse(challenge).select(".media-short__caption strong")).isEmpty();
        assertThat(preview).contains("\"subsection\":\"signal-preview\"", "\"subsectionLabel\":\"시그널 미리보기\"");
    }

    @Test
    void shortsKindKeepsOnlyShortVideos() throws Exception {
        String html = mvc.perform(get("/media/official").param("kind", "shorts"))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("YouTube Shorts"))))
                .andExpect(content().string(not(containsString("짧게 만나는"))))
                .andExpect(content().string(not(containsString("페이지 1 / 2"))))
                .andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document document = Jsoup.parse(html);
        assertThat(document.select("section.media-archive")).isEmpty();
        assertThat(document.select(".media-short")).hasSize(5);
    }

    @Test
    void initialStageStaysCollapsedWithoutSeededVideo() throws Exception {
        when(media.listAll()).thenReturn(List.of(
                video(1, "mv", "ANDLESS Official MV", "3:40", "2026-11-01"),
                video(2, "mv", "Other Official MV", "3:20", "2026-11-02"),
                video(3, "contents", "ANDLESS behind", "4:00", "2026-11-03"),
                video(4, "contents", "ANDLESS teaser", "0:40", "2026-11-04"),
                video(6, "shorts", "ANDLESS official short", "0:35", "2026-11-04"),
                video(5, "mv", "andless live clip", "2:10", "2026-10-01")));

        String html = mvc.perform(get("/media/official"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document document = Jsoup.parse(html);
        assertThat(document.select("section.media-feature")).isNotEmpty();
        assertThat(document.select("section.media-feature[hidden]")).isEmpty();
        assertThat(document.select(".media-feature.is-collapsed")).isNotEmpty();
        assertThat(document.select(".media-feature__hero.is-empty")).isNotEmpty();
        assertThat(document.select(".media-feature__still[data-no-placeholder]")).isNotEmpty();
        assertThat(document.select("#mediaPlaylist")).isNotEmpty();
        assertThat(document.select(".media-suggest.is-collapsed")).isNotEmpty();
        assertThat(document.select(".media-playlist__item")).isEmpty();
        assertThat(document.select(".media-feature__hero").attr("data-ytid")).isEmpty();
        assertThat(document.select(".media-suggest__card")).isEmpty();
        assertThat(document.select(".media-card__views")).isNotEmpty();
        assertThat(document.select(".media-archive .media-card__title").eachText())
                .contains("ANDLESS teaser").doesNotContain("ANDLESS official short");
        assertThat(document.select(".media-short")).hasSize(1);
    }

    @Test
    void pickCatalogJsonOmitsShortsAndLoadsOnDemand() throws Exception {
        String json = mvc.perform(get("/api/media/official/pick-catalog"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        mvc.perform(get("/media/pick-catalog.json"))
                .andExpect(status().isOk()).andExpect(content().json(json, true));
        org.assertj.core.api.Assertions.assertThat(json).contains("영상 5");
        org.assertj.core.api.Assertions.assertThat(json).doesNotContain("영상 0");
        org.assertj.core.api.Assertions.assertThat(json).doesNotContain("\"description\"");
        org.assertj.core.api.Assertions.assertThat(json).doesNotContain("hasPortrait");
    }

    @Test
    void partialResultsSkipThePageChrome() throws Exception {
        for (var request : List.of(
                get("/media/official").param("partial", "1"),
                get("/media/official").param("partial", "1")
                        .header("Sec-Fetch-Dest", "empty")
                        .header("Sec-Fetch-Mode", "cors"))) {
            String html = mvc.perform(request)
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            assertThat(html).contains("media-shell").contains("id=\"mediaCatalog\"");
            assertThat(html).doesNotContain("id=\"top-header\"").doesNotContain("media-page.js");
        }
    }

    @Test
    void partialParameterStillRendersTheFullPageForADocumentVisit() throws Exception {
        String html = mvc.perform(get("/media/official").param("partial", "1")
                        .header("Sec-Fetch-Dest", "document")
                        .header("Sec-Fetch-Mode", "navigate"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(html).contains("id=\"top-header\"").contains("media-page.js").contains("id=\"mediaCatalog\"");
    }

    @Test
    void mediaCardsHideMemberBadgesButKeepThemForThePlayer() throws Exception {
        Artist kotone = new Artist();
        kotone.setArtistId(11L);
        kotone.setName("코토네");
        kotone.setEngName("Kotone");
        kotone.setColor("#ffde00");
        kotone.setProfileImage("/portrait-kotone.png");
        when(artistRepository.findAll()).thenReturn(List.of(kotone));
        MediaDto video = video(10, "mv", "코토네 영상", "3:11", "2024-05-06");
        video.setArtistNames("코토네");
        when(media.listAll()).thenReturn(List.of(video));

        String html = mvc.perform(get("/media/official"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document document = Jsoup.parse(html);
        assertThat(document.select(".media-card__members")).isEmpty();
        String catalog = document.select("#mediaCatalog").html();
        assertThat(catalog).contains("\"hasSymbol\":true");
        assertThat(catalog).contains("/images/archive/member-logos/11.png");
        assertThat(catalog).contains("/portrait-kotone.png");
    }

    @Test
    void newMediaFormRedirectsToAddModal() throws Exception {
        mvc.perform(get("/media/official/new").param("tab", "signal"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/media/official?tab=signal&add=1"));
    }

    @Test
    void pageJumpKeepsFiltersAndUsesOneBasedPage() throws Exception {
        mvc.perform(get("/media/official").param("tab", "signal").param("go", "2").param("q", "코토네"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/media/official?tab=signal&q=%EC%BD%94%ED%86%A0%EB%84%A4&page=2"));
    }

    @Test
    void sameTabCanFilterSeveralSubsectionsAndAllOfThemReturnsToTheWholeTab() throws Exception {
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, List.of(
                new MediaNavService.TabDef("external", "외부 콘텐츠", "sub", "media-subtabs", "외부 콘텐츠 분류",
                        List.of(new MediaNavService.SubDef("trip", "수학여행"),
                                new MediaNavService.SubDef("guest", "게스트"),
                                new MediaNavService.SubDef("live", "라이브")))
        )));
        MediaDto trip = video(70, "external", "강화도 수학여행", "27:14", "2024-05-07");
        trip.setSubsection("trip");
        MediaDto guest = video(71, "external", "게스트 영상", "4:00", "2024-05-08");
        guest.setSubsection("guest");
        MediaDto live = video(72, "external", "라이브 영상", "5:00", "2024-05-09");
        live.setSubsection("live");
        MediaDto whole = video(73, "external", "전체로 둔 영상", "2:00", "2024-05-10");
        whole.setSubsection("");
        when(media.allByTab("external")).thenReturn(List.of(trip, guest, live, whole));

        String two = mvc.perform(get("/media/official").param("tab", "external")
                        .param("sub", "trip").param("sub", "guest"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document filtered = Jsoup.parse(two);
        assertThat(filtered.select(".media-archive .media-card__title").eachText())
                .containsExactlyInAnyOrder("강화도 수학여행", "게스트 영상");
        assertThat(filtered.select(".media-subtabs a[aria-pressed=true]").eachText())
                .containsExactlyInAnyOrder("수학여행", "게스트");
        assertThat(filtered.select(".media-subtabs a[aria-current=page]")).isEmpty();
        assertThat(filtered.select("input[name=sub]").eachAttr("value")).containsExactlyInAnyOrder("trip", "guest");

        String all = mvc.perform(get("/media/official").param("tab", "external")
                        .param("sub", "trip").param("sub", "guest").param("sub", "live"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.jsoup.nodes.Document wholePage = Jsoup.parse(all);
        assertThat(wholePage.select(".media-archive .media-card__title").eachText())
                .containsExactlyInAnyOrder("강화도 수학여행", "게스트 영상", "라이브 영상", "전체로 둔 영상");
        assertThat(wholePage.select(".media-subtabs a[aria-current=page]").text()).isEqualTo("전체");
        assertThat(wholePage.select("input[name=sub]")).isEmpty();
    }

    private static MediaDto video(int index, String duration) {
        return video(index, "contents", "영상 " + index, duration, "2024-05-06");
    }

    private static MediaDto video(int index, String tab, String title, String duration, String publishedOn) {
        return MediaDto.builder()
                .id((long) index + 1)
                .tab(tab)
                .youtubeId(String.format("%011d", index))
                .title(title)
                .duration(duration)
                .views(10L)
                .viewCountFmt("10")
                .publishedOn(publishedOn)
                .build();
    }
}
