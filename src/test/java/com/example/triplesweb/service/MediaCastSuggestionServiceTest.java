package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.entity.MediaRemoval;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaSubsection;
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

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {"app.scheduling.enabled=false", "chemistry.admin.password=test-only",
        "spring.datasource.url=jdbc:h2:mem:cast_review;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
@AutoConfigureMockMvc
@ActiveProfiles("test")
class MediaCastSuggestionServiceTest {
    private static final String API = "/api/media/official/cast-suggestions";
    @Autowired MediaCastSuggestionService service;
    @Autowired MediaRepository media;
    @Autowired MediaRemovalRepository removals;
    @Autowired ArtistRepository artists;
    @Autowired MediaCatalogCache cache;
    @Autowired MockMvc mvc;
    @MockitoBean YoutubeDataApiClient youtube;

    private Media video(String id, String title) {
        return Media.builder().youtubeId(id).mediaTitle(title).mediaDur("3:15").tab("external")
                .subsection("guest").description("").channelId("original").viewCount(583L).sortOrder(27L)
                .adminClassified(true).curatedTab(true).publishedOn(LocalDate.of(2025, 2, 3)).build();
    }

    @Test
    void recognizesTitlesAliasesHashtagsGroupsLabelsAndChannels() {
        List<Artist> roster = artists.findAll();
        Media row = video("examples001", "김나경과 린의 하루");
        row.setDescription("HaYeon #서아");
        var direct = service.suggest(row, "", "", roster);
        assertThat(direct.names()).containsExactlyInAnyOrder("김나경", "린", "정하연", "서아");
        assertThat(direct.confidence()).isEqualTo("high");
        assertThat(direct.reasons()).anyMatch(s -> s.contains("제목")).anyMatch(s -> s.contains("설명"));
        row.setDescription("");
        row.setMediaTitle("채연이의 하루");
        assertThat(service.suggest(row, "", "", roster).names()).containsExactly("김채연");
        row.setMediaTitle("오늘");
        assertThat(service.suggest(row, "13년 차 신인 김채연", "마법소녀 정하연", roster).names())
                .containsExactly("김채연", "정하연");
        row.setChannelId(MediaSubsection.HAYEON_CHANNEL);
        assertThat(service.suggest(row, "", "", roster).names()).containsExactly("정하연");
        row.setChannelId(MediaSubsection.CHAEYEON_CHANNEL);
        assertThat(service.suggest(row, "", "", roster).names()).containsExactly("김채연");
        row.setChannelId(null);
        row.setMediaTitle("#AAA");
        var aaa = service.suggest(row, "", "", roster);
        assertThat(aaa.names()).containsExactlyInAnyOrder("정혜린", "김유연", "김나경", "공유빈");
        assertThat(aaa.confidence()).isEqualTo("high");
        assertThat(aaa.reasons()).anyMatch(s -> s.startsWith("유닛:"));
        row.setMediaTitle("tripleS");
        row.setPublishedOn(LocalDate.of(2022, 5, 17));
        var group = service.suggest(row, "", "", roster);
        assertThat(group.names()).containsExactly("윤서연", "정혜린");
        assertThat(group.confidence()).isEqualTo("low");
        row.setMediaTitle("김나경 #tripleS");
        assertThat(service.suggest(row, "", "", roster).names()).containsExactly("김나경");
        row.setPublishedOn(LocalDate.of(2025, 2, 3));
        row.setMediaTitle("LOVElution 서연 X 혜린 케미 모음");
        var named = service.suggest(row, "", "", roster);
        assertThat(named.names()).containsExactlyInAnyOrder("윤서연", "정혜린");
        assertThat(named.confidence()).isEqualTo("high");
        assertThat(named.reasons()).noneMatch(s -> s.startsWith("유닛:") || s.startsWith("케미:"));
        row.setMediaTitle("혜린이의 'Hip' The Floor #VisionaryVision");
        assertThat(service.suggest(row, "", "", roster).names()).containsExactly("정혜린");
        row.setMediaTitle("#유연 #지우 러브리챌린지 #EVOLution");
        assertThat(service.suggest(row, "", "", roster).names()).containsExactlyInAnyOrder("김유연", "이지우");
        row.setMediaTitle("#다현 무빙포카 LOVElution");
        assertThat(service.suggest(row, "", "", roster).names()).containsExactly("서다현");
        row.setMediaTitle("tripleS LOVElution Interview");
        var unit = service.suggest(row, "", "", roster);
        assertThat(unit.names()).containsExactlyInAnyOrder(
                "윤서연", "정혜린", "공유빈", "카에데", "서다현", "니엔", "박소현", "신위");
        assertThat(unit.confidence()).isEqualTo("high");
        row.setMediaTitle("[안방1열 풀캠4K] 트리플에스 미소녀즈 'Christmas Alone' (tripleS msnz FullCam)");
        row.setPublishedOn(LocalDate.of(2025, 11, 30));
        var msnz = service.suggest(row, "", "", roster);
        assertThat(msnz.reasons()).noneMatch(s -> s.startsWith("유닛:"));
        assertThat(msnz.names()).hasSize(24);
        assertThat(msnz.confidence()).isNotEqualTo("high");
        row.setChannelId(MediaSubsection.NASEOJIYU_CHANNEL);
        row.setMediaTitle("오늘");
        var naseo = service.suggest(row, "", "", roster);
        assertThat(naseo.names()).containsExactlyInAnyOrder("김나경", "윤서연", "이지우", "공유빈");
        assertThat(naseo.confidence()).isEqualTo("medium");
        row.setChannelId(null);
        row.setMediaTitle("LOVElution EVOLution");
        row.setPublishedOn(LocalDate.of(2025, 2, 3));
        assertThat(service.suggest(row, "", "", roster).confidence()).isNotEqualTo("high");
        row.setMediaTitle("LOVElution");
        row.setPublishedOn(null);
        assertThat(service.suggest(row, "", "", roster).confidence()).isNotEqualTo("high");
    }

    private Cookie login() throws Exception {
        return mvc.perform(post("/api/about/members/admin/login").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"test-only\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getCookie("JSESSIONID");
    }

    @Test
    void requiresAdminAndCsrf() throws Exception {
        Cookie admin = login();
        String body = "[{\"youtubeId\":\"denied00001\",\"names\":[\"김나경\"]}]";
        for (String endpoint : List.of("/list", "/ids", "/video?youtubeId=denied00001")) {
            mvc.perform(get(API + endpoint)).andExpect(status().isForbidden());
        }
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(body).with(csrf()))
                .andExpect(status().isForbidden());
        mvc.perform(post(API).contentType(MediaType.APPLICATION_JSON).content(body)
                        .cookie(admin)).andExpect(status().isForbidden());
        mvc.perform(post(API + "/youtube").with(csrf()).contentType(MediaType.APPLICATION_JSON).content("[]")).andExpect(status().isForbidden());
        mvc.perform(post(API + "/youtube").cookie(admin))
                .andExpect(status().isForbidden());
        String tooMany = "[" + String.join(",", java.util.Collections.nCopies(201,
                "{\"youtubeId\":\"denied00001\",\"names\":[\"김나경\"],\"before\":[]}")) + "]";
        mvc.perform(post(API).cookie(admin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(tooMany))
                .andExpect(status().isBadRequest());
        for (String invalid : List.of("[]", body, "[{\"youtubeId\":\" \",\"before\":[]}]")) {
            mvc.perform(post(API).cookie(admin).with(csrf())
                            .contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void reviewsWithoutWritingThenReplacesOnlyCastWhenTheBaselineMatches() throws Exception {
        Cookie admin = login();
        Media empty = media.save(video("manual00001", "김나경"));
        Media edited = media.save(video("manual00002", "윤서연"));
        media.save(video("manual00003", "김채연"));
        Media unmatched = video("manual00004", "공개");
        unmatched.setDescription("원래 영상 설명");
        media.save(unmatched);
        Media withCast = video("manual00005", "교체 대상");
        withCast.setArtists(Set.of(artists.findByName("김채연").orElseThrow()));
        media.save(withCast);
        removals.save(new MediaRemoval("manual00003"));
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.castSnippets(any())).thenReturn(Map.of("manual00004", "#이지우"));
        cache.evict();
        String revision = cache.revision();
        mvc.perform(get(API + "/list").cookie(admin).param("q", " MANUAL ").param("size", "2")
                        .param("page", "999").param("sort", "registered"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.total").value(4)).andExpect(jsonPath("$.totalPages").value(2))
                .andExpect(jsonPath("$.page").value(2))
                .andExpect(jsonPath("$.items[1].youtubeId").value("manual00001"))
                .andExpect(jsonPath("$.items[1].state").value("suggested"));
        mvc.perform(get(API + "/ids").cookie(admin).param("q", "manual")
                        .param("tab", "external").param("sub", "guest").param("state", "suggested")
                        .param("confidence", "high").param("from", "2025-02-04").param("to", "2025-02-02"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].confidence").value("high"));
        mvc.perform(get(API + "/list").cookie(admin).param("q", "manual")
                        .param("page", "wrong").param("state", "wrong").param("size", "wrong")
                        .param("from", "bad").param("sort", "wrong"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pageSize").value(20))
                .andExpect(jsonPath("$.page").value(1))
                .andExpect(jsonPath("$.items[0].state").value("saved"))
                .andExpect(jsonPath("$.items[1].state").value("unmatched"));
        mvc.perform(get(API + "/ids").cookie(admin).param("q", "김나경").param("state", "suggested"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.youtubeId == 'manual00001')]").isNotEmpty());
        mvc.perform(get(API + "/video").cookie(admin).param("youtubeId", "manual00004"))
                .andExpect(status().isOk()).andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(jsonPath("$.description").value("원래 영상 설명"))
                .andExpect(jsonPath("$.linkedDescription").exists());
        mvc.perform(get(API + "/video").cookie(admin).param("youtubeId", "manual00003"))
                .andExpect(status().isNotFound()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(API + "/video").cookie(admin).param("youtubeId", "missing00001"))
                .andExpect(status().isNotFound()).andExpect(header().string("Cache-Control", "no-store"));
        mvc.perform(get(API + "/ids").cookie(admin).param("q", "manual").param("confidence", "high"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.state == 'saved' || @.state == 'unmatched')]").isEmpty())
                .andExpect(jsonPath("$[?(@.confidence == 'high')]").isNotEmpty());
        mvc.perform(get(API + "/list").cookie(admin).param("q", "manual").param("size", "80").param("page", "0"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.pageSize").value(50))
                .andExpect(jsonPath("$.page").value(1));
        mvc.perform(post(API + "/youtube").cookie(admin).with(csrf()).contentType(MediaType.APPLICATION_JSON)
                        .content("[" + String.join(",", java.util.Collections.nCopies(21, "\"manual00004\"")) + "]"))
                .andExpect(status().isBadRequest());
        verify(youtube, never()).castSnippets(any());
        mvc.perform(post(API + "/youtube").cookie(admin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("[\"manual00004\"]"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.manual00004.names[0]").value("이지우"));
        assertThat(cache.revision()).isEqualTo(revision);
        assertThat(read("manual00001").getArtists()).isEmpty();
        assertThat(read("manual00004").getArtists()).isEmpty();
        assertThat(read("manual00004").getDescription()).isEqualTo("원래 영상 설명");

        edited.setArtists(Set.of(artists.findByName("카에데").orElseThrow()));
        media.save(edited);
        mvc.perform(post(API).cookie(admin).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content("""
                        [{"youtubeId":"manual00001","names":[" 김나경 ","잘못된 이름","김나경"],"before":[]},
                         {"youtubeId":"manual00002","names":["윤서연"],"before":[]},
                         {"youtubeId":"manual00003","names":["김채연"],"before":[]},
                         {"youtubeId":"manual00004","names":["가짜"],"before":[]},
                         {"youtubeId":"manual00001","names":["김유연"],"before":[]},
                         {"youtubeId":"manual00005","names":["김유연"],"before":[" 김채연 "]},
                         {"youtubeId":"manual00005","names":["김유연"],"before":["김유연"]},
                         {"youtubeId":"manual00005","names":[],"before":["김유연"]},
                         {"youtubeId":"unknown0001","names":["김유연"],"before":[]}]
                        """)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].applied").value(true))
                .andExpect(jsonPath("$[1].applied").value(false))
                .andExpect(jsonPath("$[2].applied").value(false))
                .andExpect(jsonPath("$[3].applied").value(false))
                .andExpect(jsonPath("$[4].reason").value("다른 곳에서 먼저 수정됨"))
                .andExpect(jsonPath("$[5].applied").value(true))
                .andExpect(jsonPath("$[6].reason").value("변경 없음"))
                .andExpect(jsonPath("$[7].reason").value("유효한 멤버 없음"))
                .andExpect(jsonPath("$[8].reason").value("영상을 찾을 수 없음"));
        var oversized = service.apply(List.of(new MediaCastSuggestionService.Selection("manual00005",
                java.util.Collections.nCopies(25, "김유연"), List.of("김유연"))));
        assertThat(oversized.get(0).reason()).contains("24명");
        assertThat(read("manual00005")).usingRecursiveComparison().ignoringFields("artists").isEqualTo(withCast);
        assertThat(read("manual00005").getArtistNames()).isEqualTo("김유연");
        mvc.perform(get(API + "/list").cookie(admin).param("q", "manual00001"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].state").value("saved"));
        assertThat(cache.revision()).isNotEqualTo(revision);
        Media stored = read("manual00001");
        assertThat(stored).usingRecursiveComparison().ignoringFields("artists").isEqualTo(empty);
        assertThat(stored.getMediaTitle()).isEqualTo(empty.getMediaTitle());
        assertThat(stored.getDescription()).isEqualTo(empty.getDescription());
        assertThat(stored.getTab()).isEqualTo(empty.getTab());
        assertThat(stored.getSubsection()).isEqualTo(empty.getSubsection());
        assertThat(stored.getViewCount()).isEqualTo(empty.getViewCount());
        assertThat(stored.getPublishedOn()).isEqualTo(empty.getPublishedOn());
        assertThat(stored.isAdminClassified()).isEqualTo(empty.isAdminClassified());
        assertThat(stored.getVersion()).isEqualTo(empty.getVersion());
        assertThat(stored.getArtistNames()).isEqualTo("김나경");
        assertThat(read("manual00002").getArtistNames()).isEqualTo("카에데");
        assertThat(read("manual00003").getArtists()).isEmpty();
        assertThat(read("manual00004").getArtists()).isEmpty();

        mvc.perform(post("/media/official/manual00004/edit").cookie(admin).with(csrf())
                        .header("X-Requested-With", "XMLHttpRequest").param("tab", "external")
                        .param("subsection", "guest").param("publishedOn", "2025-02-03")
                        .param("artistNames", "김유연"))
                .andExpect(status().isNoContent());
        assertThat(read("manual00004").getDescription()).isEqualTo("원래 영상 설명");
        assertThat(read("manual00004").getArtistNames()).isEqualTo("김유연");

        String fixture = System.getenv("MEDIA_CAST_FIXTURE_DIR");
        if (fixture != null && !fixture.isBlank()) {
            var html = mvc.perform(get("/media/official").cookie(admin)).andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsByteArray();
            Files.write(Files.createDirectories(Path.of(fixture)).resolve("cast-admin.html"), html);
        }
    }

    @Test
    void concurrentRequestsCannotCombineTwoCasts() {
        media.save(video("racing00001", "김나경"));
        var first = CompletableFuture.supplyAsync(() -> apply("김나경"));
        var second = CompletableFuture.supplyAsync(() -> apply("김채연"));
        assertThat(List.of(first.join(), second.join())).containsExactlyInAnyOrder(true, false);
        assertThat(read("racing00001").getArtists()).hasSize(1);
    }

    private boolean apply(String name) {
        return service.apply(List.of(new MediaCastSuggestionService.Selection("racing00001", List.of(name), List.of())))
                .get(0).applied();
    }

    private Media read(String id) {
        return media.findAllWithArtistsByTab("external").stream()
                .filter(m -> id.equals(m.getYoutubeId())).findFirst().orElseThrow();
    }
}
