package com.example.triplesweb.controller;

import com.example.triplesweb.config.MustacheConfig;
import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.service.MediaService;
import com.example.triplesweb.service.HomeVideoSection;
import com.example.triplesweb.service.MediaNavService;
import com.example.triplesweb.service.MediaShortsPolicy;
import com.example.triplesweb.dto.HomeAlbumHero;
import com.example.triplesweb.entity.Album;
import com.example.triplesweb.entity.Archive;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.entity.SavedMeta;
import com.example.triplesweb.entity.Schedule;
import com.example.triplesweb.repository.ScheduleRepository;
import com.example.triplesweb.service.AlbumService;
import com.example.triplesweb.service.ArchiveService;
import com.example.triplesweb.service.ArtistSnapshotService;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageImpl;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.time.LocalDate;
import java.util.List;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(MainController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({MustacheConfig.class, com.example.triplesweb.config.ClockConfig.class, com.example.triplesweb.service.SiteCalendarService.class,
        HomeVideoSection.class, MediaShortsPolicy.class})
class MainControllerTest {
    @Autowired MockMvc mvc;
    @Autowired MainController controller;
    @MockitoBean ScheduleRepository schedules;
    @MockitoBean com.example.triplesweb.repository.ArtistRepository artistRepository;
    @MockitoBean com.example.triplesweb.service.CalendarDecorationService decorations;
    @MockitoBean java.time.Clock clock;
    @MockitoBean ArchiveService archives;
    @MockitoBean AlbumService albumService;
    @MockitoBean ArtistSnapshotService artists;
    @MockitoBean MediaService media;
    @MockitoBean MediaNavService mediaNav;
    @MockitoBean YoutubeDataApiClient youtube;

    @ParameterizedTest
    @CsvSource({"2026-12-31T14:59:59Z,2026-12-31", "2026-12-31T15:00:00Z,2027-01-01"})
    void homeRendersResponsiveAlbumAndSplitArchivesWithAboutLink(String instant, LocalDate today) throws Exception {
        LocalDate first = today.withDayOfMonth(1);
        when(clock.withZone(any())).thenReturn(java.time.Clock.fixed(
                java.time.Instant.parse(instant), java.time.ZoneId.of("Asia/Seoul")));
        Schedule monthly = new Schedule("달력 일정", first, today);
        when(schedules.findOverlapping(first, today.plusYears(1).plusDays(1), null)).thenReturn(List.of(monthly));
        var artist = new com.example.triplesweb.entity.Artist();
        artist.setArtistId(10L);
        artist.setName("서다현");
        artist.setBirthDate("2003-01-08");
        when(artists.findAll()).thenReturn(List.of(artist));
        Archive localPhoto = new Archive("최근 사진", SavedMeta.builder().url("/uploads/images/archive/photo.jpg").build());
        Archive remotePhoto = new Archive("외부 사진", SavedMeta.builder().url("https://example.com/photo.jpg").build());
        when(archives.pageByType(eq(MediaType.IMAGE), eq(0), eq(4), isNull()))
                .thenReturn(new PageImpl<>(List.of(localPhoto, remotePhoto)));
        when(archives.pageByType(eq(MediaType.VIDEO), eq(0), eq(4), isNull())).thenReturn(new PageImpl<>(List.of()));
        Album album = new Album();
        album.setAlbumId(14L);
        album.setAlbumName("LOVE&POP pt.2");
        album.setAlbumImage("/uploads/images/album/cover.jpg");
        album.setAlbumInfo("끝나지 않을 영원한 트리플에스의 스토리");
        when(albumService.findLatestHomeHero()).thenReturn(HomeAlbumHero.from(album));
        var videos = List.of(MediaDto.builder()
                .youtubeId("eznv4iznl_w").title("tripleS(트리플에스) Aura ‘Dream Drip’ Official MV")
                .channelId("UCJnL-TBcsYrF2SLs7tmiC8Q").tab("mv").publishedOn(today.toString()).duration("4:16").build());
        when(media.listAll()).thenReturn(videos);
        when(media.listAllWithoutWaiting()).thenReturn(videos);
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, MediaNavService.defaults()));

        clearInvocations(schedules);
        controller.refreshHomeSnapshot();
        verifyNoInteractions(media, mediaNav);
        verify(schedules).findOverlapping(first, today.plusYears(1).plusDays(1), null);
        clearInvocations(schedules, archives, albumService, artists);
        mvc.perform(get("/").header("User-Agent", "triplesweb-startup-warmup")).andExpect(status().isOk())
                .andExpect(content().string(containsString("id=\"home-official-media\"")))
                .andExpect(content().string(containsString("eznv4iznl_w")))
                .andExpect(content().string(not(containsString("공지사항"))))
                .andExpect(content().string(containsString("스케줄")))
                .andExpect(content().string(containsString("다가오는 일정")))
                .andExpect(content().string(containsString("data-initial-month=\"" + java.time.YearMonth.from(today) + "\"")))
                .andExpect(content().string(containsString("<br>오늘")))
                .andExpect(content().string(containsString("서다현 생일")))
                .andExpect(content().string(containsString(today.getYear() == 2026 ? "D-8" : "D-7")))
                .andExpect(content().string(containsString("달력 일정")))
                .andExpect(content().string(containsString("\"start\":\"" + first + "\"")))
                .andExpect(content().string(containsString("\"title\":\"달력 일정\"")))
                .andExpect(content().string(not(containsString("\"rawEnd\""))))
                .andExpect(content().string(containsString("/about/albums/14")))
                .andExpect(content().string(containsString("LOVE&amp;POP pt.2")))
                .andExpect(content().string(containsString("앨범 자세히 보기")))
                .andExpect(content().string(containsString("컴백")))
                .andExpect(content().string(containsString("/uploads/images/album/cover.jpg")))
                .andExpect(content().string(containsString("/uploads/images/album/cover.jpg?w=720 720w")))
                .andExpect(content().string(containsString("class=\"main-hero-image\" alt=\"\" loading=\"eager\" fetchpriority=\"high\"")))
                .andExpect(content().string(containsString("아카이브")))
                .andExpect(content().string(containsString("src=\"/uploads/images/archive/photo.jpg?w&#x3D;480\"")))
                .andExpect(content().string(not(containsString("src=\"/uploads/images/archive/photo.jpg\""))))
                .andExpect(content().string(containsString("src=\"https://example.com/photo.jpg\"")))
                .andExpect(content().string(containsString("/media/archive?type=video")))
                .andExpect(content().string(containsString("text-2xl font-bold text-on-surface\">Who is tripleS?</h2>")))
                .andExpect(content().string(containsString("href=\"/about/members\"")))
                .andExpect(content().string(not(containsString("href=\"/artist\""))))
                .andExpect(content().string(containsString("header-objekt-jump")));
        verifyNoInteractions(schedules, archives, albumService, artists);
    }

    @org.junit.jupiter.api.Test
    void homeScheduleJsonEscapesScriptBreakers() throws Exception {
        LocalDate today = LocalDate.of(2026, 12, 23);
        when(clock.withZone(any())).thenReturn(java.time.Clock.fixed(
                java.time.Instant.parse("2026-12-23T03:00:00Z"), java.time.ZoneId.of("Asia/Seoul")));
        Schedule monthly = new Schedule("</script><script>window.homeInjected=true</script>", today, today);
        when(schedules.findOverlapping(any(), any(), isNull())).thenReturn(List.of(monthly));
        when(artists.findAll()).thenReturn(List.of());
        when(archives.pageByType(eq(MediaType.IMAGE), eq(0), eq(4), isNull()))
                .thenReturn(new PageImpl<>(List.of()));
        when(archives.pageByType(eq(MediaType.VIDEO), eq(0), eq(4), isNull())).thenReturn(new PageImpl<>(List.of()));
        Album album = new Album();
        album.setAlbumId(14L);
        album.setAlbumName("LOVE&POP pt.2");
        album.setAlbumImage("/uploads/images/album/cover.jpg");
        when(albumService.findLatestHomeHero()).thenReturn(HomeAlbumHero.from(album));
        String html = mvc.perform(get("/")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);
        org.assertj.core.api.Assertions.assertThat(html).doesNotContain("</script><script>window.homeInjected=true");
        org.assertj.core.api.Assertions.assertThat(html).contains("\\u003c/script>");
    }
}
