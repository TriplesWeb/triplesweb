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
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
        verify(media, never()).moveTabToPool(any(), any());
        verify(media, never()).clearSubsection(any(), any());
        verify(media, never()).findAll();
        verify(media, never()).saveAll(any());
    }

    @Test
    void creatingATabDoesNotTouchExistingVideos() {
        ready();

        service.createTab("새 탭");

        verify(media, never()).findAll();
        verify(media, never()).saveAll(any());
        verify(media, never()).moveTabToPool(any(), any());
        verify(media, never()).clearSubsection(any(), any());
    }

    @Test
    void creatingASubsectionDoesNotTouchExistingVideos() {
        ready();
        when(tabs.findById("fancam")).thenReturn(Optional.of(tab("fancam", "직캠")));

        service.createSubsection("fancam", "새 분류");

        verify(media, never()).findAll();
        verify(media, never()).saveAll(any());
        verify(media, never()).moveTabToPool(any(), any());
        verify(media, never()).clearSubsection(any(), any());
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
        verify(media, never()).findAll();
        verify(media, never()).saveAll(any());
        verify(media, never()).moveTabToPool(any(), any());
        verify(media, never()).clearSubsection(any(), any());
    }

    @Test
    void deletingATabMovesItsVideosToThePool() {
        ready();
        when(tabs.findById("fancam")).thenReturn(Optional.of(tab("fancam", "직캠")));

        service.deleteTab("fancam");

        verify(media).moveTabToPool("fancam", MediaNavService.POOL);
        verify(media, never()).findAll();
        verify(media, never()).saveAll(any());
        verify(subsections).deleteByIdTabKey("fancam");
        verify(tabs).deleteById("fancam");
        verify(cache).evictAndWarm();
    }

    @Test
    void deletingASubsectionClearsOnlyThatSubsection() {
        ready();
        when(tabs.findById("fancam")).thenReturn(Optional.of(tab("fancam", "직캠")));
        MediaNavSubsection solo = new MediaNavSubsection();
        solo.setId(new MediaNavSubsectionId("fancam", "solo"));
        solo.setLabel("개인");
        when(subsections.findById(new MediaNavSubsectionId("fancam", "solo"))).thenReturn(Optional.of(solo));

        service.deleteSubsection("fancam", "solo");

        verify(media).clearSubsection("fancam", "solo");
        verify(media).findByTabOrderBySortOrderAscIdAsc("fancam");
        verify(media, never()).findAll();
        verify(media, never()).moveTabToPool(any(), any());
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

        service.deleteTab("fancam");

        verify(media).moveTabToPool("fancam", MediaNavService.POOL);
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
        verify(media, never()).clearSubsection(any(), any());
        verify(media, never()).moveTabToPool(any(), any());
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
    }

    private static MediaNavTab tab(String key, String label) {
        MediaNavTab row = new MediaNavTab();
        row.setTabKey(key);
        row.setLabel(label);
        row.setSortOrder(1);
        return row;
    }
}
