package com.example.triplesweb.service;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.entity.MediaNavMeta;
import com.example.triplesweb.entity.MediaNavSubsection;
import com.example.triplesweb.entity.MediaNavSubsectionId;
import com.example.triplesweb.entity.MediaNavTab;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.repository.MediaNavMetaRepository;
import com.example.triplesweb.repository.MediaNavSubsectionRepository;
import com.example.triplesweb.repository.MediaNavTabRepository;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verifyNoInteractions;

class MediaNavServiceTest {
    private MediaNavTabRepository tabs;
    private MediaNavSubsectionRepository subsections;
    private MediaNavMetaRepository meta;
    private MediaRepository media;
    private MediaCatalogCache cache;
    private MediaNavService service;

    @BeforeEach
    void setUp() {
        tabs = mock(MediaNavTabRepository.class);
        subsections = mock(MediaNavSubsectionRepository.class);
        meta = mock(MediaNavMetaRepository.class);
        media = mock(MediaRepository.class);
        cache = mock(MediaCatalogCache.class);
        service = new MediaNavService(tabs, subsections, meta, media, cache);
    }

    @Test
    void defaultsAreSeededAndTheWholeSubtabIsNotARow() throws Exception {
        String sql = new String(getClass().getClassLoader()
                .getResourceAsStream("db/migration/V202612071200__media_nav.sql")
                .readAllBytes(), StandardCharsets.UTF_8);
        for (MediaNavService.TabDef tab : MediaNavService.defaults()) {
            assertThat(sql).contains("'" + tab.key() + "'");
            for (MediaNavService.SubDef sub : tab.subsections()) {
                assertThat(sql).contains("'" + sub.key() + "'");
                assertThat(sub.key()).isNotEqualTo("all");
            }
        }
        assertThat(sql).doesNotContain("'all'");
    }

    @Test
    void renameKeepsTheKeyAndLeavesVideosWhereTheyAre() {
        ready();
        MediaNavTab fancam = tab("fancam", "직캠");
        when(tabs.findById("fancam")).thenReturn(Optional.of(fancam));

        service.renameTab("fancam", "팬캠");

        assertThat(fancam.getTabKey()).isEqualTo("fancam");
        assertThat(fancam.getLabel()).isEqualTo("팬캠");
        verifyNoInteractions(media);
    }

    @Test
    void creatingATabDoesNotTouchExistingVideos() {
        ready();

        service.createTab("새 탭");

        verifyNoInteractions(media);
    }

    @Test
    void creatingASubsectionDoesNotTouchExistingVideos() {
        ready();
        when(tabs.findById("fancam")).thenReturn(Optional.of(tab("fancam", "직캠")));

        service.createSubsection("fancam", "새 분류");

        verifyNoInteractions(media);
    }

    @Test
    void renamingASubsectionLeavesVideosWhereTheyAre() {
        ready();
        when(tabs.findById("fancam")).thenReturn(Optional.of(tab("fancam", "직캠")));
        MediaNavSubsection solo = new MediaNavSubsection();
        solo.setId(new MediaNavSubsectionId("fancam", "solo"));
        solo.setLabel("개인");
        when(subsections.findById(new MediaNavSubsectionId("fancam", "solo"))).thenReturn(Optional.of(solo));

        service.renameSubsection("fancam", "solo", "솔로");

        assertThat(solo.getLabel()).isEqualTo("솔로");
        verifyNoInteractions(media);
    }

    @Test
    void deletingATabMovesItsVideosToThePool() {
        ready();
        when(tabs.findById("fancam")).thenReturn(Optional.of(tab("fancam", "직캠")));

        when(tabs.findAllByOrderBySortOrderAsc()).thenReturn(List.of(tab("fancam", "직캠")));
        when(media.findDistinctSubsections("fancam")).thenReturn(Arrays.asList("solo", null));

        service.deleteTab("fancam");

        verify(media).relocate("fancam", "solo", MediaNavService.POOL, null);
        verify(media).relocateNullSubsection("fancam", MediaNavService.POOL, null);
        verify(media, never()).findAll();
        verify(media, never()).saveAll(any());
        verify(subsections).deleteByIdTabKey("fancam");
        verify(tabs).deleteById("fancam");
        verify(cache).evictAndWarm();
    }

    @Test
    void deletingASubsectionRelocatesOnlyAffectedGroups() {
        ready();
        when(tabs.findById("fancam")).thenReturn(Optional.of(tab("fancam", "직캠")));
        MediaNavSubsection solo = new MediaNavSubsection();
        solo.setId(new MediaNavSubsectionId("fancam", "solo"));
        solo.setLabel("개인");
        when(subsections.findById(new MediaNavSubsectionId("fancam", "solo"))).thenReturn(Optional.of(solo));

        MediaNavSubsection group = new MediaNavSubsection();
        group.setId(new MediaNavSubsectionId("fancam", "group"));
        group.setLabel("단체");
        when(tabs.findAllByOrderBySortOrderAsc()).thenReturn(List.of(tab("fancam", "직캠")));
        when(subsections.findByIdTabKeyOrderBySortOrderAsc("fancam")).thenReturn(List.of(solo, group));
        when(media.findDistinctSubsections("fancam")).thenReturn(List.of("solo", "solo,group", "group"));

        service.deleteSubsection("fancam", "solo");

        verify(media).relocate("fancam", "solo", "fancam", "group");
        verify(media).relocate("fancam", "solo,group", "fancam", "group");
        verify(media, never()).relocate("fancam", "group", "fancam", "group");
        verify(subsections).deleteById(new MediaNavSubsectionId("fancam", "solo"));
    }

    @Test
    void anExactDuplicateTabNameIsRejected() {
        ready();
        when(tabs.findAll()).thenReturn(List.of(tab("mv", "MV")));

        assertThatThrownBy(() -> service.createTab("mv"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("같은 이름");
        verify(tabs, never()).save(any());
    }

    @Test
    void deletingATabDoesNotReclassifyVideosByKeyword() {
        ready();
        when(tabs.findById("fancam")).thenReturn(Optional.of(tab("fancam", "직캠")));
        Media video = Media.builder().youtubeId("abc").tab("fancam").mediaTitle("Rising MV").channelId("UCfan").build();
        when(media.findAll()).thenReturn(List.of(video));

        when(tabs.findAllByOrderBySortOrderAsc()).thenReturn(
                List.of(tab("fancam", "직캠"), tab("fan", "팬캠"), tab("mv", "MV")));
        when(media.findDistinctSubsections("fancam")).thenReturn(List.of("solo"));

        service.deleteTab("fancam");

        verify(media).relocate("fancam", "solo", "fan", "");
        verify(media, never()).findAll();
        verify(media, never()).saveAll(any());
        assertThat(video.getTab()).isEqualTo("fancam");
    }

    @Test
    void theWholeSubsectionCannotBeRenamedOrDeleted() {
        assertThatThrownBy(() -> service.renameSubsection("fancam", "all", "전부"))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.deleteSubsection("music", "all"))
                .isInstanceOf(IllegalArgumentException.class);
        verifyNoInteractions(media);
    }

    @Test
    void anUnseededCatalogKeepsTheClassifiedTab() {
        when(meta.findById(1)).thenReturn(Optional.empty());
        assertThat(service.place("fancam")).isEqualTo("fancam");
    }

    @Test
    void aRemovedTabIsNotRecreatedByClassification() {
        ready();
        when(tabs.findAllByOrderBySortOrderAsc()).thenReturn(List.of(tab("mv", "MV")));
        when(subsections.findByIdTabKeyOrderBySortOrderAsc("mv")).thenReturn(List.of());

        assertThat(service.place("fancam")).isEqualTo(MediaNavService.POOL);
        assertThat(service.place(MediaNavService.POOL)).isEqualTo(MediaNavService.POOL);
        assertThat(service.place("mv")).isEqualTo("mv");
    }

    private void ready() {
        MediaNavMeta row = new MediaNavMeta();
        row.setId(1);
        row.setReady(true);
        when(meta.findById(1)).thenReturn(Optional.of(row));
        when(meta.lockForDeletion(1)).thenReturn(Optional.of(row));
    }

    private static MediaNavTab tab(String key, String label) {
        MediaNavTab row = new MediaNavTab();
        row.setTabKey(key);
        row.setLabel(label);
        row.setSortOrder(1);
        return row;
    }
}
