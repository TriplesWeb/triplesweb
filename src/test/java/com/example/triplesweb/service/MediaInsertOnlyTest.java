package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.entity.MediaRemoval;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeOembedClient;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelAudience;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelVideo;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRemovalRepository;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.core.annotation.Order;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.when;

@SpringBootTest(properties = {"app.scheduling.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:insert_only;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1"})
@ActiveProfiles("test")
class MediaInsertOnlyTest {
    private static final String OFFICIAL = "UCJnL-TBcsYrF2SLs7tmiC8Q";
    private static final String MV = "PLZlIsCBsz6M2cLA3F93I-snMa0sjAjAeY";
    @Autowired MediaChannelSyncService sync;
    @Autowired MediaRepository media;
    @Autowired MediaService catalog;
    @Autowired MediaNavService nav;
    @MockitoBean YoutubeDataApiClient youtube;
    @MockitoBean YoutubeOembedClient oembed;

    @TestConfiguration
    static class BeforeReady {
        @Bean
        @Order(2)
        ApplicationRunner savedCatalog(MediaRepository media, ArtistRepository artists,
                                       MediaRemovalRepository removals, MediaNavService nav) {
            return args -> {
                nav.createSubsection("mv", "뮤비");
                nav.createSubsection("external", "시즌3");
                Artist original = artists.findByName("카에데").orElseThrow();
                media.save(Media.builder().youtubeId("existing001").tab("contents").subsection("other")
                        .mediaTitle("이전 제목 MV").description("저장된 설명").mediaDur("3:00")
                        .channelId("original").viewCount(777L).sortOrder(17L).publishedOn(LocalDate.of(2021, 7, 1))
                        .artists(Set.of(original)).build());
                media.save(Media.builder().youtubeId("existing002").tab("external").mediaTitle("https://youtu.be/existing002")
                        .channelId(OFFICIAL).description("빈 출연").mediaDur("").build());
                removals.save(new MediaRemoval("removed0001"));
            };
        }
    }

    @Test
    void readinessThenTwoImportsNeverChangeStoredRowsOrReaddRemovedOrRejectedVideos() {
        var social = media.save(Media.builder().youtubeId("ig:Abc").providerPostId("Abc")
                .provider(com.example.triplesweb.media.MediaProvider.INSTAGRAM)
                .sourceUrl("https://www.instagram.com/reel/Abc/")
                .tab("shorts").subsection("").mediaTitle("릴스").mediaDur("0:15").description("설명")
                .adminClassified(true).sortOrder(31L).publishedOn(LocalDate.of(2026, 12, 20)).build());
        assertOriginals();
        String badge = nav.createTab("배지 전쟁").key();
        nav.createSubsection(badge, "시즌4");
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist("triplescosmos", OFFICIAL)).thenReturn("playlist");
        when(youtube.listUploadedVideoIds("playlist", 3)).thenReturn(List.of(
                "existing001", "existing002", "Removed0001", "newVideo001", "badVideo001", "newVideo002",
                "newVideo003", "newVideo004", "newVideo005", "newVideo006", "newVideo007"));
        var recovered = new YoutubeOembedClient.OembedResponse();
        recovered.setTitle("비하인드 윤서연");
        when(oembed.fetch("newVideo006")).thenReturn(recovered);
        when(youtube.listUploadedVideoIds(MV, 0)).thenReturn(List.of("existing001", "newVideo001"));
        when(youtube.fetchChannelAudiences(anyCollection())).thenReturn(Map.of(OFFICIAL, new ChannelAudience(12000, "")));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                video("existing001", "덮어쓰기 금지"), video("existing002", "덮어쓰기 금지"),
                video("Removed0001", "삭제 이력"), video("badVideo001", "루머"),
                video("newVideo001", "윤서연의 안무 Teaser"), video("newVideo002", "Secret Base Season 3"),
                video("newVideo003", "배지전쟁4"), video("newVideo004", "배지전쟁 시즌5"), video("newVideo005", "배지전쟁5"),
                video("newVideo006", "https://youtu.be/newVideo006"), video("newVideo007", "")));
        assertThat(sync.syncLatest().inserted()).isEqualTo(6);
        var corrected = media.findAllWithArtistsByTab("behind").get(0);
        assertThat(corrected.getMediaTitle()).isEqualTo("비하인드 윤서연");
        assertThat(corrected.getArtists()).extracting(Artist::getName).contains("윤서연");
        assertThat(sync.syncLatest().inserted()).isZero();
        assertOriginals();
        assertThat(media.findByYoutubeIdIgnoreCase("ig:Abc").orElseThrow())
                .usingRecursiveComparison().ignoringFields("artists").isEqualTo(social);
        assertThat(media.findAllWithArtistsByTab("shorts")).filteredOn(Media::isSocial)
                .singleElement().satisfies(item -> assertThat(item.getArtists()).isEmpty());
        assertThat(media.findAllYoutubeIds()).containsExactlyInAnyOrder("existing001", "existing002", "newVideo001",
                "newVideo002", "newVideo003", "newVideo004", "newVideo005", "newVideo006");
        assertThat(nav.state().tabs().stream().filter(t -> t.key().equals(badge)).flatMap(t -> t.subsections().stream()))
                .extracting(MediaNavService.SubDef::label).containsExactly("시즌4", "시즌5");
        assertThat(media.findAllWithArtistsByTab(badge)).extracting(v -> label(badge, v.getSubsection()))
                .containsExactlyInAnyOrder("시즌4", "시즌5", "시즌5");
        var added = media.findAllWithArtistsByTab("mv").get(0);
        assertThat(added.getArtists()).extracting(Artist::getName)
                .containsExactlyInAnyOrder("윤서연", "정하연", "서아", "정혜린", "김유연", "김나경", "공유빈");
        assertThat(label("mv", added.getSubsection())).isEqualTo("뮤비");
        assertThat(catalog.listAll()).filteredOn(v -> "newVideo001".equals(v.getYoutubeId()))
                .extracting(v -> v.getTab()).containsExactly("mv");
        assertThat(label("secret", media.findAllWithArtistsByTab("secret").get(0).getSubsection())).isEqualTo("시즌3");
    }

    private String label(String tab, String key) {
        return nav.state().tabs().stream().filter(t -> t.key().equals(tab)).flatMap(t -> t.subsections().stream())
                .filter(s -> s.key().equals(key)).findFirst().orElseThrow().label();
    }

    private void assertOriginals() {
        var old = media.findAllWithArtistsByTab("contents").get(0);
        assertThat(old.getVersion()).isZero();
        assertThat(old.getTab()).isEqualTo("contents");
        assertThat(old.getSubsection()).isEqualTo("other");
        assertThat(old.getMediaTitle()).isEqualTo("이전 제목 MV");
        assertThat(old.getDescription()).isEqualTo("저장된 설명");
        assertThat(old.getMediaDur()).isEqualTo("3:00");
        assertThat(old.getViewCount()).isEqualTo(777L);
        assertThat(old.getPublishedOn()).isEqualTo(LocalDate.of(2021, 7, 1));
        assertThat(old.getChannelId()).isEqualTo("original");
        assertThat(old.getSortOrder()).isEqualTo(17L);
        assertThat(old.getArtists()).extracting(Artist::getName).containsExactly("카에데");
        var empty = media.findAllWithArtistsByTab("external").get(0);
        assertThat(empty.getVersion()).isZero();
        assertThat(empty.getTab()).isEqualTo("external");
        assertThat(empty.getMediaTitle()).isEqualTo("https://youtu.be/existing002");
        assertThat(empty.getArtists()).isEmpty();
        assertThat(empty.getSubsection()).isNull();
        assertThat(empty.getPublishedOn()).isNull();
    }

    private static ChannelVideo video(String id, String title) {
        return new ChannelVideo(id, title, "2026-12-11", "4:05", "PT4M5S", 100L,
                "none", OFFICIAL, "tripleS", "HaYeon #서아 #AAA");
    }
}
