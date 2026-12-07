package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MediaServiceReclassifyTest {
    @Test
    void shortsPlaylistBeatsMemberChannelAndTitleRules() {
        YoutubeDataApiClient youtube = mock(YoutubeDataApiClient.class);
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.listUploadFormatVideoIds(anyString(), anyBoolean(), anyInt())).thenReturn(List.of());
        when(youtube.listUploadFormatVideoIds(eq(MediaSubsection.CHAEYEON_CHANNEL), eq(true), eq(0)))
                .thenReturn(List.of("Gf0GALvv4k0", "musicshort1"));
        Media portrait = row("Gf0GALvv4k0", "external", "chaeyeon", MediaSubsection.CHAEYEON_CHANNEL, "안정 연하와 햇살 연상", "0:11");
        Media longForm = row("longform011", "external", "chaeyeon", MediaSubsection.CHAEYEON_CHANNEL, "짧은 롱폼 브이로그", "0:40");
        Media show = row("musicshort1", "music", "inkigayo", "UCKbs", "tripleS 인기가요", "0:58");
        MediaRepository repository = mock(MediaRepository.class);
        when(repository.findAll()).thenReturn(List.of(portrait, longForm, show));
        MediaService media = new MediaService(repository, null, null, youtube, null, mock(MediaCatalogCache.class));
        ReflectionTestUtils.setField(media, "officialChannelId", "UCJnL-TBcsYrF2SLs7tmiC8Q");

        assertThat(media.reclassifyStoredTabs()).isEqualTo(2);
        assertThat(portrait.getTab()).isEqualTo("shorts");
        assertThat(portrait.getSubsection()).isNull();
        assertThat(longForm.getTab()).isEqualTo("external");
        assertThat(longForm.getSubsection()).isEqualTo("chaeyeon");
        assertThat(show.getTab()).isEqualTo("shorts");
        assertThat(show.getSubsection()).isNull();
    }

    @Test
    void thumbnailShortsLeaveOtherTabsEvenWhenTheShortsPlaylistMissesThem() {
        YoutubeDataApiClient youtube = mock(YoutubeDataApiClient.class);
        when(youtube.shortsThumbnail(anyString())).thenReturn(false);
        when(youtube.shortsThumbnail("Gf0GALvv4k0")).thenReturn(true);
        when(youtube.shortsThumbnail("c00s9INkQ44")).thenReturn(true);
        Media portrait = row("Gf0GALvv4k0", "external", "chaeyeon", MediaSubsection.CHAEYEON_CHANNEL, "안정 연하와 햇살 연상", "0:11");
        Media sister = row("c00s9INkQ44", "external", "chaeyeon", MediaSubsection.CHAEYEON_CHANNEL, "누가 언니지", "0:16");
        Media longForm = row("longform011", "external", "chaeyeon", MediaSubsection.CHAEYEON_CHANNEL, "짧은 롱폼 브이로그", "0:40");
        Media feature = row("feature001", "contents", null, "UCofficial", "긴 영상", "12:00");
        MediaRepository repository = mock(MediaRepository.class);
        when(repository.findAll()).thenReturn(List.of(portrait, sister, longForm, feature));
        MediaCatalogCache cache = mock(MediaCatalogCache.class);
        MediaService media = new MediaService(repository, null, null, youtube, null, cache);

        assertThat(media.promoteThumbnailShorts()).isEqualTo(2);
        assertThat(portrait.getTab()).isEqualTo("shorts");
        assertThat(portrait.getSubsection()).isNull();
        assertThat(sister.getTab()).isEqualTo("shorts");
        assertThat(sister.getSubsection()).isNull();
        assertThat(longForm.getTab()).isEqualTo("external");
        assertThat(longForm.getSubsection()).isEqualTo("chaeyeon");
        assertThat(feature.getTab()).isEqualTo("contents");
        org.mockito.Mockito.verify(youtube, org.mockito.Mockito.never()).shortsThumbnail("feature001");
        org.mockito.Mockito.verify(cache).evict();
    }

    @Test
    void visibleMarginShortsLeaveTheArchiveList() {
        YoutubeDataApiClient youtube = mock(YoutubeDataApiClient.class);
        when(youtube.shortsThumbnail("Gf0GALvv4k0")).thenReturn(true);
        when(youtube.shortsThumbnail("c00s9INkQ44")).thenReturn(true);
        when(youtube.shortsThumbnail("longform011")).thenReturn(false);
        Media portrait = Media.builder().youtubeId("Gf0GALvv4k0").tab("external").subsection("chaeyeon").build();
        Media sister = Media.builder().youtubeId("c00s9INkQ44").tab("external").subsection("chaeyeon").build();
        MediaRepository repository = mock(MediaRepository.class);
        when(repository.findByYoutubeIdIgnoreCase("Gf0GALvv4k0")).thenReturn(Optional.of(portrait));
        when(repository.findByYoutubeIdIgnoreCase("c00s9INkQ44")).thenReturn(Optional.of(sister));
        MediaCatalogCache cache = mock(MediaCatalogCache.class);
        MediaService media = new MediaService(repository, null, null, youtube, null, cache);
        MediaDto first = card("Gf0GALvv4k0", "2026-12-07", "0:11");
        MediaDto second = card("c00s9INkQ44", "2026-12-06", "0:16");
        MediaDto wide = card("longform011", "2026-12-05", "0:40");

        assertThat(media.liftMarginShorts(List.of(wide, first, second))).isEqualTo(2);
        assertThat(first.getTab()).isEqualTo("shorts");
        assertThat(first.getSubsection()).isNull();
        assertThat(second.getTab()).isEqualTo("shorts");
        assertThat(portrait.getTab()).isEqualTo("shorts");
        assertThat(portrait.getSubsection()).isNull();
        assertThat(sister.getTab()).isEqualTo("shorts");
        assertThat(wide.getTab()).isEqualTo("external");
        assertThat(media.liftMarginShorts(List.of(wide, first, second))).isZero();
    }

    private static MediaDto card(String id, String publishedOn, String duration) {
        return MediaDto.builder()
                .youtubeId(id)
                .tab("external")
                .subsection("chaeyeon")
                .publishedOn(publishedOn)
                .duration(duration)
                .title(id)
                .build();
    }

    private static Media row(String id, String tab, String subsection, String channelId, String title, String duration) {
        Media media = Media.builder()
                .youtubeId(id)
                .tab(tab)
                .mediaTitle(title)
                .mediaDur(duration)
                .channelId(channelId)
                .build();
        media.setSubsection(subsection);
        return media;
    }
}
