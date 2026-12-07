package com.example.triplesweb.service;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Field;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MediaSubsectionBackfillTest {
    @Test
    void emptySubsectionsAreStoredByTheClassificationRules() throws Exception {
        Media stage = video("music", "인가 무대", MediaSubsection.INKIGAYO_CHANNEL, null);
        Media stray = video("music", "무대 모음", "UCother", null);
        Media season = video("secret", "Secret Base Season 2", null, null);
        Media solo = video("fancam", "윤서연 직캠", null, null);
        Media badge = video("external", "배지전쟁 1화", "UCother", null);
        Media live = video("contents", "시그널 라이브", null, null);
        Media preview = video("shorts", "Episode #SIGNAL", null, null);
        Media whole = video("external", "전체로 둔 영상", "UCother", "");
        Media kept = video("external", "게스트 영상", "UCother", "guest");
        Media clip = video("mv", "Official MV", null, null);
        MediaRepository repository = mock(MediaRepository.class);
        when(repository.findAll()).thenReturn(List.of(stage, stray, season, solo, badge, live, preview, whole, kept, clip));
        MediaNavService nav = mock(MediaNavService.class);
        when(nav.state()).thenReturn(new MediaNavService.NavState(true, MediaNavService.defaults()));
        when(nav.subsectionsClassified()).thenReturn(false);
        when(nav.ensureClassificationSubsection(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any()))
                .thenAnswer(invocation -> invocation.getArgument(1));
        MediaService media = new MediaService(repository, null, null, null, null, mock(MediaCatalogCache.class));
        Field field = MediaService.class.getDeclaredField("mediaNav");
        field.setAccessible(true);
        field.set(media, nav);

        assertThat(media.classifyInitializedSubsections()).isEqualTo(7);
        assertThat(stage.getSubsection()).isEqualTo("inkigayo");
        assertThat(stray.getSubsection()).isEqualTo("other");
        assertThat(season.getSubsection()).isEqualTo("s2");
        assertThat(solo.getSubsection()).isEqualTo("solo");
        assertThat(badge.getSubsection()).isEqualTo("badge");
        assertThat(live.getSubsection()).isEqualTo("live");
        assertThat(preview.getSubsection()).isEqualTo("signal-preview");
        assertThat(whole.getSubsection()).isEmpty();
        assertThat(kept.getSubsection()).isEqualTo("guest");
        assertThat(clip.getSubsection()).isNull();
        verify(nav).ensureClassificationSubsection("music", "inkigayo");
        verify(nav).ensureClassificationSubsection("secret", "s2");
        verify(nav).ensureClassificationSubsection("fancam", "solo");
        verify(nav).ensureClassificationSubsection("external", "badge");
        verify(nav).ensureClassificationSubsection("contents", "live");
        verify(nav).ensureClassificationSubsection("shorts", "signal-preview");
        verify(nav).markSubsectionsClassified();
    }

    @Test
    void aFinishedClassificationIsNotRunAgain() throws Exception {
        MediaRepository repository = mock(MediaRepository.class);
        MediaNavService nav = mock(MediaNavService.class);
        when(nav.state()).thenReturn(new MediaNavService.NavState(true, MediaNavService.defaults()));
        when(nav.subsectionsClassified()).thenReturn(true);
        MediaService media = new MediaService(repository, null, null, null, null, mock(MediaCatalogCache.class));
        Field field = MediaService.class.getDeclaredField("mediaNav");
        field.setAccessible(true);
        field.set(media, nav);

        assertThat(media.classifyInitializedSubsections()).isZero();
        verify(repository, never()).findAll();
    }

    private static Media video(String tab, String title, String channelId, String subsection) {
        Media media = Media.builder()
                .youtubeId("id")
                .tab(tab)
                .mediaTitle(title)
                .mediaDur("3:00")
                .channelId(channelId)
                .publishedOn(LocalDate.of(2024, 5, 1))
                .build();
        media.setSubsection(subsection);
        return media;
    }
}
