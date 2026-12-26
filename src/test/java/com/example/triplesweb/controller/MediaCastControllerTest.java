package com.example.triplesweb.controller;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.entity.MediaRemoval;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRemovalRepository;
import com.example.triplesweb.repository.MediaRepository;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.scheduling.enabled=false", "chemistry.admin.password=test-only",
        "spring.datasource.url=jdbc:h2:mem:cast_controller;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MediaCastControllerTest {
    private static final String API = "/api/media/official/cast-suggestions";
    @Autowired MockMvc mvc;
    @Autowired MediaRepository media;
    @Autowired MediaRemovalRepository removals;
    @Autowired ArtistRepository artists;
    @Autowired MediaCatalogCache cache;
    @MockitoBean YoutubeDataApiClient youtube;

    private Cookie login() throws Exception {
        return mvc.perform(post("/api/about/members/admin/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"test-only\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("JSESSIONID");
    }

    private Media video(String id, String title) {
        return Media.builder().youtubeId(id).mediaTitle(title).mediaDur("3:15").tab("external")
                .subsection("guest").description("원래 설명").channelId("original").viewCount(583L).sortOrder(27L)
                .adminClassified(true).curatedTab(true).publishedOn(LocalDate.of(2025, 2, 3)).build();
    }

    @Test
    void socialPostsAreExcludedFromCastListingAndYoutubeLookup() throws Exception {
        Cookie admin = login();
        media.save(Media.builder().youtubeId("tt:abcdef0123456789abcd").providerPostId("abcdef0123456789abcd")
                .provider(com.example.triplesweb.media.MediaProvider.TIKTOK)
                .sourceUrl("https://www.tiktok.com/@test/video/123")
                .videoUrl("/uploads/videos/media-social/2026-12-21/" + "a".repeat(32) + ".webm")
                .coverUrl("/uploads/images/media-social/2026-12-21/" + "b".repeat(32) + ".jpg")
                .tab("shorts").mediaTitle("socialcast 김나경").mediaDur("").adminClassified(true).build());
        cache.evict();
        mvc.perform(get(API + "/list").cookie(admin).param("q", "socialcast"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0));
        mvc.perform(post(API + "/youtube").cookie(admin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("[\"tt:abcdef0123456789abcd\"]"))
                .andExpect(status().isBadRequest());
        verify(youtube, never()).castSnippets(any());
    }

    @Test
    void rejectsGuestsAndWritesWithoutCsrf() throws Exception {
        Cookie admin = login();
        String body = "[{\"youtubeId\":\"denied00001\",\"names\":[\"김나경\"],\"before\":[]}]";
        for (String endpoint : List.of("/list", "/ids", "/video?youtubeId=denied00001")) {
            mvc.perform(get(API + endpoint)).andExpect(status().isForbidden());
        }
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(body).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post(API).cookie(admin).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(post(API + "/youtube").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isForbidden());
        mvc.perform(post(API + "/youtube").cookie(admin).contentType(MediaType.APPLICATION_JSON).content("[]"))
                .andExpect(status().isForbidden());
    }

    @Test
    void previewsCastOnlyForAnAdministrator() throws Exception {
        String url = "/api/media/official/cast-suggestions/preview";
        String body = """
                {"title":"S12 YeonJi 연지 | SecretBase season2","description":"tripleS / Aura / Pre-save",
                 "tab":"secret","editing":true}
                """;
        mvc.perform(post(url).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isForbidden());
        mvc.perform(post(url).cookie(login()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.names[0]").value("곽연지"))
                .andExpect(jsonPath("$.names.length()").value(1))
                .andExpect(jsonPath("$.confidence").value("high"));
        mvc.perform(post("/api/media/official/youtube-members").cookie(login()).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isNotFound());
    }

    @Test
    void listsFiltersAndLooksUpWithoutWritingCast() throws Exception {
        Cookie admin = login();
        Media suggested = media.save(video("ctrlcast001", "ctrlcast 김나경"));
        Media unmatched = media.save(video("ctrlcast002", "ctrlcast 공개"));
        Media saved = video("ctrlcast003", "ctrlcast 저장");
        saved.setArtists(Set.of(artists.findByName("김채연").orElseThrow()));
        media.save(saved);
        Media review = video("ctrlcast006", "ctrlcast 김유연");
        review.setArtists(Set.of(artists.findByName("김채연").orElseThrow()));
        media.save(review);
        Media lowOnly = video("ctrlcast007", "ctrlcast 산책");
        lowOnly.setDescription("곽연지와 함께 산책했어요.");
        lowOnly.setArtists(Set.of(artists.findByName("김채연").orElseThrow()));
        media.save(lowOnly);
        removals.save(new MediaRemoval("ctrlcast004"));
        media.save(video("ctrlcast004", "ctrlcast 삭제"));
        cache.evict();

        mvc.perform(get(API + "/list").cookie(admin).param("q", " CTRLCAST ").param("size", "80").param("page", "0")
                        .param("state", "wrong").param("sort", "wrong").param("from", "bad"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.pageSize").value(50)).andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.total").value(5))
                .andExpect(jsonPath("$.subsections").isEmpty())
                .andExpect(jsonPath("$.items[?(@.youtubeId == 'ctrlcast001' && @.state == 'suggested' && @.confidence == 'high')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.youtubeId == 'ctrlcast002' && @.state == 'unmatched' && @.confidence == '')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.youtubeId == 'ctrlcast003' && @.state == 'saved' && @.confidence == '')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.youtubeId == 'ctrlcast006' && @.state == 'review' && @.confidence == 'high')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.youtubeId == 'ctrlcast007' && @.state == 'saved' && @.confidence == '')]").isNotEmpty())
                .andExpect(jsonPath("$.items[?(@.youtubeId == 'ctrlcast004')]").isEmpty());
        mvc.perform(get(API + "/list").cookie(admin).param("q", "ctrlcast")
                        .param("state", "review").param("confidence", "medium")
                        .param("tab", "external").param("from", "2025-02-03"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.total").value(0))
                .andExpect(jsonPath("$.modeCounts.all").value(5))
                .andExpect(jsonPath("$.modeCounts.saved").value(2))
                .andExpect(jsonPath("$.modeCounts.review").value(1))
                .andExpect(jsonPath("$.modeCounts.suggested").value(1))
                .andExpect(jsonPath("$.modeCounts.unmatched").value(1))
                .andExpect(jsonPath("$.tabs.external").value(1))
                .andExpect(jsonPath("$.subsections.guest").value(1));
        mvc.perform(get(API + "/ids").cookie(admin).param("q", "ctrlcast").param("confidence", "high"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[?(@.youtubeId == 'ctrlcast001' && @.state == 'suggested')]").isNotEmpty())
                .andExpect(jsonPath("$[?(@.youtubeId == 'ctrlcast006' && @.state == 'review')]").isNotEmpty());
        Media multi = video("ctrlcast005", "ctrlcast 복수 속탭");
        multi.setSubsection("guest,hayeon");
        media.save(multi);
        cache.evict();
        mvc.perform(get(API + "/ids").cookie(admin).param("q", "ctrlcast").param("tab", "external").param("sub", "guest"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.youtubeId == 'ctrlcast005')]").isEmpty())
                .andExpect(jsonPath("$[?(@.youtubeId == 'ctrlcast001')]").isNotEmpty());
        mvc.perform(get(API + "/ids").cookie(admin).param("q", "ctrlcast005").param("tab", "external").param("sub", "guest,hayeon"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].youtubeId").value("ctrlcast005"));
        mvc.perform(get(API + "/video").cookie(admin).param("youtubeId", "ctrlcast002"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.description").value("원래 설명"))
                .andExpect(jsonPath("$.title").value("ctrlcast 공개"))
                .andExpect(jsonPath("$.linkedDescription").exists());
        mvc.perform(get(API + "/video").cookie(admin).param("youtubeId", "ctrlcast004"))
                .andExpect(status().isNotFound()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(API + "/video").cookie(admin).param("youtubeId", "missing00001"))
                .andExpect(status().isNotFound()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(post(API + "/youtube").cookie(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("[" + String.join(",", Collections.nCopies(21, "\"ctrlcast002\"")) + "]"))
                .andExpect(status().isBadRequest());
        verify(youtube, never()).castSnippets(any());
        assertThat(media.findAllWithArtists().stream()
                .filter(item -> "ctrlcast001".equals(item.getYoutubeId())).findFirst().orElseThrow()
                .getArtists()).isEmpty();
        assertThat(media.findByYoutubeIdIgnoreCase("ctrlcast002").orElseThrow().getDescription()).isEqualTo("원래 설명");
        assertThat(suggested.getMediaTitle()).isEqualTo("ctrlcast 김나경");
        assertThat(unmatched.getViewCount()).isEqualTo(583L);
    }

    @Test
    void rejectsInvalidApplyBodies() throws Exception {
        Cookie admin = login();
        String tooMany = "[" + String.join(",", Collections.nCopies(201,
                "{\"youtubeId\":\"denied00001\",\"names\":[\"김나경\"],\"before\":[]}")) + "]";
        mvc.perform(post(API).cookie(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(tooMany))
                .andExpect(status().isBadRequest());
        for (String invalid : List.of("[]",
                "[{\"youtubeId\":\"denied00001\",\"names\":[\"김나경\"]}]",
                "[{\"youtubeId\":\" \",\"names\":[\"김나경\"],\"before\":[]}]")) {
            mvc.perform(post(API).cookie(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void applyReplacesOnlyCastWhenBaselineMatches() throws Exception {
        Cookie admin = login();
        Media row = media.save(video("ctrlcast010", "ctrlcast 교체"));
        cache.evict();
        mvc.perform(get(API + "/list").cookie(admin).param("q", "ctrlcast010"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].state").value("unmatched"));
        String revision = cache.revision();
        mvc.perform(post(API).cookie(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        [{"youtubeId":"ctrlcast010","names":[" 김나경 ","가짜"],"before":[]}]
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].applied").value(true));
        Media stored = media.findAllWithArtists().stream()
                .filter(item -> "ctrlcast010".equals(item.getYoutubeId())).findFirst().orElseThrow();
        assertThat(stored.getArtistNames()).isEqualTo("김나경");
        assertThat(stored.getMediaTitle()).isEqualTo(row.getMediaTitle());
        assertThat(stored.getDescription()).isEqualTo(row.getDescription());
        assertThat(stored.getTab()).isEqualTo(row.getTab());
        assertThat(stored.getSubsection()).isEqualTo(row.getSubsection());
        assertThat(stored.getViewCount()).isEqualTo(row.getViewCount());
        assertThat(stored.getPublishedOn()).isEqualTo(row.getPublishedOn());
        assertThat(stored.isAdminClassified()).isEqualTo(row.isAdminClassified());
        assertThat(stored.getVersion()).isEqualTo(row.getVersion());
        assertThat(cache.revision()).isNotEqualTo(revision);
        mvc.perform(get(API + "/list").cookie(admin).param("q", "ctrlcast010"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].youtubeId").value("ctrlcast010"))
                .andExpect(jsonPath("$.items[0].state").value("saved"))
                .andExpect(jsonPath("$.items[0].before[0]").value("김나경"));
        mvc.perform(post(API).cookie(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON).content("""
                        [{"youtubeId":"ctrlcast010","names":["김채연"],"before":[]}]
                        """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].applied").value(false))
                .andExpect(jsonPath("$[0].reason").value("다른 곳에서 먼저 수정됨"));
        assertThat(media.findAllWithArtists().stream()
                .filter(item -> "ctrlcast010".equals(item.getYoutubeId())).findFirst().orElseThrow()
                .getArtistNames()).isEqualTo("김나경");
    }
}
