package com.example.triplesweb.service;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;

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
