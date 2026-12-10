package com.example.triplesweb.service;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.any;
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
                .thenReturn(List.of("Gf0GALvv4k0", "musicshort1", "adminshort1"));
        Media portrait = row("Gf0GALvv4k0", "external", "chaeyeon", MediaSubsection.CHAEYEON_CHANNEL, "안정 연하와 햇살 연상", "0:11");
        Media longForm = row("longform011", "external", "chaeyeon", MediaSubsection.CHAEYEON_CHANNEL, "짧은 롱폼 브이로그", "0:40");
        Media show = row("musicshort1", "music", "inkigayo", "UCKbs", "tripleS 인기가요", "0:58");
        Media pinned = row("adminshort1", "external", "chaeyeon", MediaSubsection.CHAEYEON_CHANNEL, "외부 콘텐츠", "0:45");
        pinned.setAdminClassified(true);
        MediaRepository repository = mock(MediaRepository.class);
        when(repository.findAll()).thenReturn(List.of(portrait, longForm, show, pinned));
        MediaService media = new MediaService(repository, mock(ArtistRepository.class), null, youtube, null, mock(MediaCatalogCache.class));
        ReflectionTestUtils.setField(media, "officialChannelId", "UCJnL-TBcsYrF2SLs7tmiC8Q");
        MediaShortsPolicy policy = mock(MediaShortsPolicy.class);
        when(policy.approvedPromotions(eq(List.of(portrait, show)), any())).thenReturn(Set.of(show.getYoutubeId()));
        ReflectionTestUtils.setField(media, "shortsPolicy", policy);

        assertThat(media.reclassifyStoredTabs()).isEqualTo(1);
        assertThat(portrait.getTab()).isEqualTo("external");
        assertThat(portrait.getSubsection()).isEqualTo("chaeyeon");
        assertThat(longForm.getTab()).isEqualTo("external");
        assertThat(longForm.getSubsection()).isEqualTo("chaeyeon");
        assertThat(show.getTab()).isEqualTo("shorts");
        assertThat(show.getSubsection()).isNull();
        assertThat(pinned.getTab()).isEqualTo("external");
        assertThat(pinned.getSubsection()).isEqualTo("chaeyeon");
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
        MediaService media = new MediaService(repository, mock(ArtistRepository.class), null, youtube, null, cache);
        MediaShortsPolicy policy = mock(MediaShortsPolicy.class);
        when(policy.approvedPromotions(eq(List.of(portrait, sister)), any())).thenReturn(Set.of(portrait.getYoutubeId()));
        ReflectionTestUtils.setField(media, "shortsPolicy", policy);

        assertThat(media.promoteThumbnailShorts()).isEqualTo(1);
        assertThat(portrait.getTab()).isEqualTo("shorts");
        assertThat(portrait.getSubsection()).isNull();
        assertThat(sister.getTab()).isEqualTo("external");
        assertThat(sister.getSubsection()).isEqualTo("chaeyeon");
        assertThat(longForm.getTab()).isEqualTo("external");
        assertThat(longForm.getSubsection()).isEqualTo("chaeyeon");
        assertThat(feature.getTab()).isEqualTo("contents");
        org.mockito.Mockito.verify(youtube, org.mockito.Mockito.never()).shortsThumbnail("feature001");
        org.mockito.Mockito.verify(cache).evictAfterCommit();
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
