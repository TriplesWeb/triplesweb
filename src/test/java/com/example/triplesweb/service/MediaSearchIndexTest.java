package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.util.MemberPortraitOptions;
import com.example.triplesweb.util.SearchQuery;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MediaSearchIndexTest {
    @Test
    void secondSearchDoesNotRenormalizeTheCatalog() {
        SiteSearchService search = service(catalog(200));
        search.searchTab("서연", "media");
        SearchQuery.resetNormalizeCount();
        search.searchTab("카에데 101", "media");
        long small = SearchQuery.normalizeCount();

        SiteSearchService larger = service(catalog(800));
        larger.searchTab("서연", "media");
        SearchQuery.resetNormalizeCount();
        larger.searchTab("카에데 101", "media");
        long large = SearchQuery.normalizeCount();

        assertThat(small).isLessThan(20);
        assertThat(large).isLessThan(20);
        assertThat(Math.abs(large - small)).isLessThan(5);
    }

    @Test
    void titleChangeRebuildsTheSearchIndex() {
        List<MediaDto> items = catalog(4);
        MediaService media = mock(MediaService.class);
        when(media.allByTab(anyString())).thenReturn(List.of());
        when(media.allByTab("mv")).thenReturn(items.stream().filter(item -> "mv".equals(item.getTab())).toList());
        when(media.allByTab("signal")).thenReturn(items.stream().filter(item -> "signal".equals(item.getTab())).toList());
        when(media.listAll()).thenReturn(items);
        SiteSearchService search = service(media);
        assertThat(search.searchTab("무대 1", "media").getHits())
                .extracting(SiteSearchService.Hit::getLabel).contains("tripleS 정혜린 무대 1");
        List<MediaDto> changed = new ArrayList<>(items);
        changed.set(1, MediaDto.builder().tab("signal").youtubeId("id1")
                .title("바뀐 제목").artistNames("정혜린").publishedOn("2026-01-01").build());
        when(media.allByTab("signal")).thenReturn(changed.stream().filter(item -> "signal".equals(item.getTab())).toList());
        when(media.listAll()).thenReturn(changed);
        assertThat(search.searchTab("바뀐 제목", "media").getHits())
                .extracting(SiteSearchService.Hit::getLabel).containsExactly("바뀐 제목");
        assertThat(search.searchTab("무대 1", "media").getHits())
                .extracting(SiteSearchService.Hit::getLabel).doesNotContain("tripleS 정혜린 무대 1");
    }

    @Test
    void sameCatalogNewListsReuseTheSearchIndex() {
        List<MediaDto> items = catalog(200);
        MediaService media = mock(MediaService.class);
        stubCatalog(media, items);
        SiteSearchService search = service(media);
        search.searchTab("서연", "media");
        stubCatalog(media, copyCatalog(items));
        SearchQuery.resetNormalizeCount();
        search.searchTab("카에데 101", "media");
        long reused = SearchQuery.normalizeCount();
        SearchQuery.resetNormalizeCount();
        search.searchTab("카에데 101", "media");
        assertThat(reused).isLessThan(20);
        assertThat(SearchQuery.normalizeCount()).isLessThan(20);
        assertThat(Math.abs(SearchQuery.normalizeCount() - reused)).isLessThan(5);
    }

    private static SiteSearchService service(List<MediaDto> items) {
        MediaService media = mock(MediaService.class);
        stubCatalog(media, items);
        return service(media);
    }

    private static void stubCatalog(MediaService media, List<MediaDto> items) {
        List<MediaDto> mv = items.stream().filter(item -> "mv".equals(item.getTab())).toList();
        List<MediaDto> signal = items.stream().filter(item -> "signal".equals(item.getTab())).toList();
        when(media.allByTab(anyString())).thenReturn(List.of());
        when(media.allByTab("mv")).thenReturn(mv);
        when(media.allByTab("signal")).thenReturn(signal);
        when(media.listAll()).thenReturn(items);
        for (MediaTab tab : MediaTab.values()) {
            if (!"mv".equals(tab.getKey()) && !"signal".equals(tab.getKey())) {
                when(media.allByTab(tab.getKey())).thenReturn(List.of());
            }
        }
    }

    private static List<MediaDto> copyCatalog(List<MediaDto> items) {
        List<MediaDto> copy = new ArrayList<>(items.size());
        for (MediaDto item : items) {
            copy.add(MediaDto.builder().tab(item.getTab()).youtubeId(item.getYoutubeId())
                    .title(item.getTitle()).artistNames(item.getArtistNames())
                    .subsection(item.getSubsection()).publishedOn(item.getPublishedOn()).build());
        }
        return copy;
    }

    private static SiteSearchService service(MediaService media) {
        ArtistSnapshotService artists = mock(ArtistSnapshotService.class);
        AlbumService albums = mock(AlbumService.class);
        UnitService units = mock(UnitService.class);
        ChemistryService chemistry = mock(ChemistryService.class);
        ObjektService objekts = mock(ObjektService.class);
        GravityService gravity = mock(GravityService.class);
        ArticleService articles = mock(ArticleService.class);
        ArchiveService archives = mock(ArchiveService.class);
        EventService events = mock(EventService.class);
        ShopService shop = mock(ShopService.class);
        SiteCalendarService calendar = mock(SiteCalendarService.class);
        CalendarDecorationService decorations = mock(CalendarDecorationService.class);
        when(calendar.today()).thenReturn(LocalDate.of(2026, 12, 23));
        when(calendar.readFeed(any(), any())).thenReturn(new SiteCalendarService.FeedResult(List.of(), 0));
        when(calendar.registeredSchedules()).thenReturn(List.of());
        when(artists.findAll()).thenReturn(List.of());
        when(albums.searchTracks()).thenReturn(List.of());
        when(units.listVisible()).thenReturn(List.of());
        when(chemistry.findAll()).thenReturn(List.of());
        when(objekts.findCollections("triples")).thenReturn(List.of());
        when(archives.searchLatestByType(any(), anyString(), eq(8))).thenReturn(List.of());
        when(events.listGroupedBySection()).thenReturn(List.of());
        when(shop.listCards()).thenReturn(List.of());
        when(articles.searchTitlesByTokens(anyString(), anyString(), anyInt())).thenReturn(List.of());
        return new SiteSearchService(artists, albums, units, chemistry, objekts, gravity,
                articles, archives, media, events, shop, calendar, decorations);
    }

    static List<MediaDto> catalog(int size) {
        String allMembers = String.join(",", MemberPortraitOptions.koreanOrder());
        List<MediaDto> items = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            boolean fullCast = i % 4 == 0;
            String member = MemberPortraitOptions.koreanOrder().get(i % 24);
            items.add(MediaDto.builder()
                    .tab(i % 2 == 0 ? "mv" : "signal")
                    .youtubeId("id" + i)
                    .title("tripleS " + member + " 무대 " + i)
                    .artistNames(fullCast ? allMembers : member)
                    .subsection(i % 3 == 0 ? "stage" : "")
                    .publishedOn("2026-01-01")
                    .build());
        }
        return items;
    }
}
