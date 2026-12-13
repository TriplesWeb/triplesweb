package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediaEmptyCastBackfillTest {
    @Mock private JdbcTemplate jdbc;
    @Mock private MediaRepository mediaRepository;
    @Mock private ArtistRepository artistRepository;
    @Mock private YoutubeDataApiClient youtube;
    @Mock private MediaCatalogCache catalogCache;
    @Mock private PlatformTransactionManager transactionManager;
    private MediaEmptyCastBackfill backfill;

    @BeforeEach
    void setUp() {
        backfill = new MediaEmptyCastBackfill(
                jdbc, mediaRepository, artistRepository, youtube, catalogCache, transactionManager,
                "UCJnL-TBcsYrF2SLs7tmiC8Q");
    }

    @Test
    void skipsAfterTheFrozenListIsFinished() {
        when(jdbc.queryForObject(contains("finished"), eq(Object.class))).thenReturn(1);

        assertThat(backfill.fillOnce()).isZero();

        verify(jdbc, never()).queryForList(anyString(), eq(String.class));
        verify(mediaRepository, never()).findCastBackfillRows(any());
    }

    @Test
    void fillsOnlyTheFrozenRowsFromHashtagsNamesAndLiveDescriptions() {
        Artist dahyun = artist("서다현", "dahyun", "김다영");
        Artist yubin = artist("공유빈", "yubin", "공유빈");
        Artist kept = artist("김유연", "yooyeon", "김유연");
        Media fromRealName = row("realname01a", "연습", "\u200b김다영 인터뷰", false, Set.of());
        Media fromLiveTag = row("livetag0001", "쇼츠", "", false, Set.of());
        Media alreadyCast = row("already0001", "#김유연", "", false, Set.of(kept));
        Media adminCleared = row("adminclear1", "#공유빈", "", true, Set.of());
        Media untouched = row("newupload01", "#서다현", "", false, Set.of());
        when(jdbc.queryForObject(contains("finished"), eq(Object.class))).thenReturn(0);
        when(jdbc.queryForObject(contains("frozen"), eq(Object.class))).thenReturn(1);
        when(jdbc.queryForList(anyString(), eq(String.class)))
                .thenReturn(List.of("realname01a", "livetag0001", "already0001", "adminclear1"));
        when(artistRepository.findAll()).thenReturn(List.of(dahyun, yubin, kept));
        when(mediaRepository.findCastBackfillRows(any()))
                .thenReturn(List.of(fromRealName, fromLiveTag, alreadyCast, adminCleared));
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.fetchChannelVideos(List.of("livetag0001"))).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "livetag0001", "제목", "2026-12-01", "0:30", "PT30S", 0L, "none",
                        "UCchannelxxxx", "채널", "#yubin")));
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        assertThat(backfill.fillOnce()).isEqualTo(2);

        assertThat(fromRealName.getArtists()).containsExactly(dahyun);
        assertThat(fromRealName.getDescription()).isEqualTo("\u200b김다영 인터뷰");
        assertThat(fromLiveTag.getArtists()).containsExactly(yubin);
        assertThat(fromLiveTag.getDescription()).isEmpty();
        assertThat(alreadyCast.getArtists()).containsExactly(kept);
        assertThat(adminCleared.getArtists()).isEmpty();
        assertThat(untouched.getArtists()).isEmpty();
        verify(jdbc).update(contains("finished = true"));
        verify(catalogCache).evictAfterCommit();
    }

    private static Media row(String youtubeId, String title, String description, boolean admin, Set<Artist> artists) {
        Media media = Media.builder()
                .youtubeId(youtubeId)
                .tab("mv")
                .mediaTitle(title)
                .mediaDur("03:00")
                .description(description)
                .adminClassified(admin)
                .build();
        media.setArtists(new LinkedHashSet<>(artists));
        return media;
    }

    private static Artist artist(String name, String engName, String realName) {
        Artist artist = new Artist();
        artist.setName(name);
        artist.setEngName(engName);
        artist.setRealName(realName);
        return artist;
    }
}
