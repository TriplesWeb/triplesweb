package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.dto.ChemistryDto;
import com.example.triplesweb.dto.EventListCard;
import com.example.triplesweb.dto.EventSectionGroupDto;
import com.example.triplesweb.dto.ShopListCard;
import com.example.triplesweb.entity.Shop;
import com.example.triplesweb.entity.Archive;
import com.example.triplesweb.entity.Album;
import com.example.triplesweb.entity.Article;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.entity.Schedule;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.entity.Event;
import com.example.triplesweb.entity.EventStop;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SiteSearchServiceTest {
    private ArtistSnapshotService artists;
    private AlbumService albums;
    private UnitService units;
    private ChemistryService chemistry;
    private ObjektService objekts;
    private GravityService gravity;
    private ArticleService articles;
    private ArchiveService archives;
    private MediaService media;
    private EventService events;
    private ShopService shop;
    private SiteCalendarService calendar;
    private CalendarDecorationService decorations;
    private SiteSearchService search;

    @BeforeEach
    void setUp() {
        artists = mock(ArtistSnapshotService.class);
        albums = mock(AlbumService.class);
        units = mock(UnitService.class);
        chemistry = mock(ChemistryService.class);
        objekts = mock(ObjektService.class);
        gravity = mock(GravityService.class);
        articles = mock(ArticleService.class);
        archives = mock(ArchiveService.class);
        media = mock(MediaService.class);
        events = mock(EventService.class);
        shop = mock(ShopService.class);
        calendar = mock(SiteCalendarService.class);
        when(calendar.today()).thenReturn(LocalDate.of(2026, 12, 23));
        when(calendar.readFeed(any(), any())).thenReturn(new SiteCalendarService.FeedResult(List.of(), 0));
        when(calendar.registeredSchedules()).thenReturn(List.of());
        decorations = mock(CalendarDecorationService.class);
        search = new SiteSearchService(artists, albums, units, chemistry, objekts, gravity,
                articles, archives, media, events, shop, calendar, decorations);
        when(artists.findAll()).thenReturn(List.of());
        when(albums.listAll()).thenReturn(List.of());
        when(units.listVisible()).thenReturn(List.of());
        when(chemistry.findAll()).thenReturn(List.of());
        when(objekts.findCollections("triples")).thenReturn(List.of());
        when(archives.searchLatestByType(eq(MediaType.IMAGE), anyString(), eq(8))).thenReturn(List.of());
        when(archives.searchLatestByType(eq(MediaType.VIDEO), anyString(), eq(8))).thenReturn(List.of());
        when(events.listGroupedBySection()).thenReturn(List.of());
        when(shop.listCards()).thenReturn(List.of());

        when(articles.searchTitlesByTokens(anyString(), anyString(), anyInt())).thenReturn(List.of());
    }

    @Test
    void findsGravityInBundledArchive() throws Exception {
        var archive = org.mockito.Mockito.spy(new GravityService(new com.fasterxml.jackson.databind.ObjectMapper()));
        var realSearch = new SiteSearchService(artists, albums, units, chemistry, objekts, archive,
                articles, archives, media, events, shop, calendar, decorations);
        assertThat(tab(realSearch.search("Vancouver Encore Gravity", "cosmo"), "cosmo").getHits())
                .extracting(SiteSearchService.Hit::getHref).contains("/cosmo/gravity/257");
        assertThat(tab(realSearch.search("Badge War 4", "cosmo"), "cosmo").getHits())
                .extracting(SiteSearchService.Hit::getHref).contains("/cosmo/gravity/219");
        org.mockito.Mockito.verify(archive, org.mockito.Mockito.times(1)).fetchGravityList("tripleS");
    }

    @Test
    void memberResultsRemainWithoutAboutSection() {
        Artist artist = new Artist();
        artist.setArtistId(1L);
        artist.setName("윤서연");
        artist.setEngName("SeoYeon");
        when(artists.findAll()).thenReturn(List.of(artist));
        when(chemistry.findAll()).thenReturn(List.of(ChemistryDto.builder().label("시선강탈")
                .memberA("서연").memberB("카에데").build()));
        SiteSearchService.Page page = search.search("서연", "about");
        assertThat(page.getActiveTab()).isEqualTo("cosmo");
        assertThat(page.getTabs()).extracting(SiteSearchService.Tab::getId).doesNotContain("about");
        assertThat(page.getMembers()).extracting(SiteSearchService.Member::getName)
                .containsExactly("윤서연");
        assertThat(page.getMembers().get(0).getEngName()).isEqualTo("SeoYeon");
        assertThat(page.getMembers().get(0).getProfileUrl()).isEqualTo("/about/members?tab=member-1");
        assertThat(page.getMembers().get(0).getProfileImage()).isEqualTo("/images/image-upload-pending.png");
    }

    @Test
    void aboutAppearsOnlyForMatchingAlbumUnitOrChemistryNames() {
        Album album = new Album();
        album.setAlbumId(14L);
        album.setAlbumName("ASSEMBLE");
        Unit unit = new Unit();
        unit.setUnitId(3L);
        unit.setUnitName("Acid Angel from Asia");
        unit.setSmallName("AAA");
        var track = mock(com.example.triplesweb.repository.AlbumRepository.SearchTrack.class);
        when(track.getAlbumId()).thenReturn(album.getAlbumId());
        when(track.getAlbumName()).thenReturn(album.getAlbumName());
        when(albums.searchTracks()).thenReturn(List.of(track));
        when(units.listVisible()).thenReturn(List.of(unit));
        when(chemistry.findAll()).thenReturn(List.of(ChemistryDto.builder().id(42L).label("시선강탈")
                .labelEn("Eye Catchers").memberA("서연").memberB("카에데").build()));

        assertThat(tab(search.search("assemble", "about"), "about").getHits())
                .extracting(SiteSearchService.Hit::getHref).containsExactly("/about/albums/14");
        assertThat(tab(search.search("AAA", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getHref).containsExactly("/about/units?tab=unit-3");
        assertThat(tab(search.search("시선강탈", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getHref).containsExactly("/about/chemistry?pair=42");
        assertThat(tab(search.search("Eye Catchers", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getKind).containsExactly("케미");
        assertThat(search.search("카에데", null).getTabs())
                .extracting(SiteSearchService.Tab::getId).doesNotContain("about");
    }

    @Test
    void cosmoTabDoesNotAddNicknameShortcutAndSurvivesGravityFailure() {
        when(objekts.findCollections("triples")).thenReturn(List.of(Map.of(
                "member", "HaYeon",
                "collectionNo", "323",
                "season", "Cream02",
                "thumbnailImage", "https://example.org/thumb.jpg",
                "frontImage", "https://example.org/front.jpg",
                "searchText", "Cream02 HaYeon 323",
                "collectionId", "Cream02 HaYeon 323",
                "slug", "hayeon-cc323"
        )));
        when(gravity.fetchGravityList("tripleS")).thenThrow(new IllegalStateException("archive unavailable"));

        SiteSearchService.Page page = search.search("cc323", "cosmo");
        SiteSearchService.Tab cosmo = tab(page, "cosmo");
        assertThat(cosmo.isActive()).isTrue();
        assertThat(cosmo.getHits()).extracting(SiteSearchService.Hit::getKind)
                .containsExactly("오브젝트");
        var objektHit = cosmo.getHits().stream().filter(SiteSearchService.Hit::isObjekt).findFirst().orElseThrow();
        assertThat(objektHit.getImageUrl()).isEqualTo("https://example.org/thumb.jpg");
        assertThat(cosmo.getHits().get(0).isObjekt()).isTrue();
        assertThat(cosmo.isHasMore()).isFalse();
        assertThat(cosmo.getCount()).isLessThanOrEqualTo(SiteSearchService.LIMIT);
        assertThat(search.search("cc323", null).getActiveTab()).isEqualTo("cosmo");
        assertThat(search.search("not-a-real-user", null).isHasAny()).isFalse();
    }

    @Test
    void cosmoSearchMatchesUnitMemberAliasesAndRejectsNumberPrefixes() {
        when(objekts.findCollections("triples")).thenReturn(List.of(
                Map.of("member", "S1 x S20", "collectionNo", "601A", "season", "Cream02"),
                Map.of("member", "S10 x S13", "collectionNo", "602A", "season", "Cream02", "slug", "s1-decoy"),
                Map.of("member", "ChaeWon", "collectionNo", "603A", "season", "Cream02")));

        for (String query : List.of("s1", "s01", "서연", "seoyeon", "박시온", "cc601")) {
            var hits = tab(search.search(query, "cosmo"), "cosmo").getHits();
            assertThat(hits).filteredOn(SiteSearchService.Hit::isObjekt)
                    .extracting(SiteSearchService.Hit::getLabel).containsExactly("윤서연 × 박시온 601A");
        }
        var hits = tab(search.search("채원", "cosmo"), "cosmo").getHits();
        assertThat(hits).filteredOn(SiteSearchService.Hit::isObjekt)
                .extracting(SiteSearchService.Hit::getLabel).containsExactly("김채원 603A");
    }

    @Test
    void mediaInfoAndScheduleTabsMapCanonicalLinks() {
        Archive photo = new Archive();
        photo.setDescription("서연 직캠");
        photo.setArtistNames("서연");
        when(archives.searchLatestByType(eq(MediaType.IMAGE), eq("서연"), eq(8)))
                .thenReturn(List.of(photo));
        when(media.allByTab(anyString())).thenReturn(List.of());
        when(media.allByTab("mv")).thenReturn(List.of(MediaDto.builder()
                .tab("mv").youtubeId("abcdefghijk").title("서연 MV").artistNames("서연").build()));
        Shop goods = new Shop();
        goods.setId(5L);
        goods.setTitle("서연 키링");
        goods.setSalesPeriod("");
        when(shop.listCards()).thenReturn(List.of(new ShopListCard(goods)));
        Schedule schedule = new Schedule("서연 생일", LocalDate.of(2026, 8, 6), LocalDate.of(2026, 8, 6));
        stubSchedules(List.of(schedule));

        SiteSearchService.Page mediaPage = search.search("서연", "media");
        assertThat(tab(mediaPage, "media").getHits()).extracting(SiteSearchService.Hit::getHref)
                .contains("/media/archive/all?type=image&q=%EC%84%9C%EC%97%B0%20%EC%A7%81%EC%BA%A0",
                        "/media/official/abcdefghijk");
        assertThat(tab(mediaPage, "info").getHits()).extracting(SiteSearchService.Hit::getHref)
                .containsExactly("/info/goods/5");
        SiteSearchService.Page infoPage = search.search("서연", "info");
        assertThat(tab(infoPage, "info").getHits()).extracting(SiteSearchService.Hit::getHref)
                .containsExactly("/info/goods/5");
        SiteSearchService.Page schedulePage = search.search("서연", "schedule");
        assertThat(tab(schedulePage, "schedule").getHits()).extracting(SiteSearchService.Hit::getHref)
                .contains("/schedule/1");
        assertThat(tab(mediaPage, "media").isHasMore()).isFalse();
        assertThat(tab(mediaPage, "info").isHasMore()).isFalse();
        assertThat(tab(mediaPage, "schedule").isHasMore()).isFalse();
    }

    @Test
    void sortsMediaAcrossSourcesByDateBeforeLimit() {
        Archive photo = new Archive(); photo.setDescription("지연 사진"); photo.setRegisteredOn(LocalDate.of(2025, 1, 1));
        Archive video = new Archive(); video.setDescription("지연 영상"); video.setRegisteredOn(LocalDate.of(2026, 1, 1));
        when(archives.searchLatestByType(MediaType.IMAGE, "지연", 8)).thenReturn(List.of(photo));
        when(archives.searchLatestByType(MediaType.VIDEO, "지연", 8)).thenReturn(List.of(video));
        when(media.allByTab("mv")).thenReturn(List.of(
                MediaDto.builder().tab("mv").youtubeId("a").title("지연 미디어 최신").publishedOn("2026-09-01").build(),
                MediaDto.builder().tab("mv").youtubeId("b").title("지연 미디어 과거").publishedOn("2024-02-01").build()));
        assertThat(tab(search.search("지연", null), "media").getHits())
                .extracting(SiteSearchService.Hit::getLabel)
                .containsExactly("지연 미디어 최신", "지연 영상", "지연 사진", "지연 미디어 과거");
    }

    @Test
    void videoSearchResultUsesDescription() {
        Archive video = new Archive();
        video.setDescription("연습 영상");
        when(archives.searchLatestByType(MediaType.VIDEO, "연습", 8)).thenReturn(List.of(video));

        assertThat(tab(search.search("연습", null), "media").getHits()).singleElement().satisfies(hit -> {
            assertThat(hit.getLabel()).isEqualTo("연습 영상");
            assertThat(hit.getHref()).isEqualTo("/media/archive/all?type=video&q=%EC%97%B0%EC%8A%B5%20%EC%98%81%EC%83%81");
        });
    }

    @Test
    void sortsInfoAndSchedulesAcrossSourcesBeforeTakingFive() {
        Event event = new Event(); event.setEventId(1L); event.setEventName("지연 행사");
        EventStop stop = new EventStop(); stop.setEventDate("2026.03.01~2026.12.31");
        event.setStops(List.of(stop));
        when(events.listGroupedBySection()).thenReturn(List.of(EventSectionGroupDto.builder()
                .name("공연").events(List.of(new EventListCard(event))).build()));
        Shop goods = new Shop(); goods.setId(2L); goods.setTitle("지연 굿즈"); goods.setSalesPeriod("2026.05.01~2026.12.01");
        when(shop.listCards()).thenReturn(List.of(new ShopListCard(goods)));
        Article article = new Article(); article.setId(3L); article.setTitle("지연 공지");
        article.setFormattedCreatedAt(LocalDateTime.of(2026, 4, 2, 10, 0));
        stubSchedules(List.of(
                new Schedule("지연 1", LocalDate.of(2020, 1, 1), null),
                new Schedule("지연 2", LocalDate.of(2022, 1, 1), null),
                new Schedule("지연 3", LocalDate.of(2023, 1, 1), null),
                new Schedule("지연 4", LocalDate.of(2024, 1, 1), null),
                new Schedule("지연 5", LocalDate.of(2025, 1, 1), null),
                new Schedule("지연 6", LocalDate.of(2026, 1, 1), null)));
        var page = search.search("지연", null);
        assertThat(tab(page, "info").getHits()).extracting(SiteSearchService.Hit::getLabel)
                .containsExactly("지연 굿즈", "지연 행사");
        assertThat(tab(page, "schedule").getHits()).extracting(SiteSearchService.Hit::getLabel)
                .containsExactly("지연 6", "지연 5", "지연 4", "지연 3", "지연 2");
    }

    @Test
    void membersStayAtTopEvenOnOtherTabsAndExactNameWins() {
        Artist seoyeon = new Artist();
        seoyeon.setArtistId(1L);
        seoyeon.setName("윤서연");
        seoyeon.setEngName("SeoYeon");
        Artist yeon = new Artist();
        yeon.setArtistId(2L);
        yeon.setName("서연");
        yeon.setEngName("Yeon");
        when(artists.findAll()).thenReturn(List.of(seoyeon, yeon));

        SiteSearchService.Page cosmo = search.search("서연", "cosmo");
        assertThat(cosmo.getActiveTab()).isEqualTo("cosmo");
        assertThat(cosmo.isHasMembers()).isTrue();
        assertThat(cosmo.getMembers()).extracting(SiteSearchService.Member::getName)
                .containsExactly("서연", "윤서연");
        assertThat(tab(cosmo, "cosmo").getHits()).extracting(SiteSearchService.Hit::getKind)
                .doesNotContain("멤버");
    }

    @Test
    void memberSearchMatchesAtLeastTwoCharactersInNamesAndOptionalRealName() {
        Artist hayeon = new Artist();
        hayeon.setArtistId(1L);
        hayeon.setName("정하연");
        hayeon.setEngName("HaYeon");
        Artist chaewon = new Artist();
        chaewon.setArtistId(2L);
        chaewon.setName("김채원");
        chaewon.setRealName("다른 본명");
        when(artists.findAll()).thenReturn(List.of(hayeon, chaewon));
        assertThat(search.search("하연", null).getMembers()).extracting(SiteSearchService.Member::getName)
                .containsExactly("정하연");
        assertThat(search.search("채원", null).getMembers()).extracting(SiteSearchService.Member::getName)
                .containsExactly("김채원");
        assertThat(search.search("본명", null).getMembers()).extracting(SiteSearchService.Member::getName)
                .containsExactly("김채원");
        assertThat(search.search("하", null).getMembers()).isEmpty();
        assertThat(search.search("HAYEON", null).getMembers()).extracting(SiteSearchService.Member::getName)
                .containsExactly("정하연");
    }

    @Test
    void cosmoShowsOnlyFiveNewestObjektsAndRetainsOtherResults() {
        when(objekts.findCollections("triples")).thenReturn(List.of(
                objekt("1", "2026-01-01"), objekt("5", "2026-05-01"),
                objekt("2", "2026-02-01"), objekt("6", "2026-06-01"),
                objekt("3", "2026-03-01"), objekt("4", "2026-04-01"),
                objekt("0", "")));
        Article trade = new Article();
        trade.setId(7L);
        trade.setTitle("지연 교환");
        when(articles.searchTitlesByTokens("trade", "지연", 8)).thenReturn(List.of(trade));

        var cosmo = tab(search.search("지연", "cosmo"), "cosmo");
        assertThat(cosmo.getHits()).filteredOn(hit -> hit.getKind().equals("오브젝트"))
                .extracting(SiteSearchService.Hit::getLabel)
                .containsExactly("지연 6", "지연 5", "지연 4", "지연 3", "지연 2");
        assertThat(cosmo.getHits()).extracting(SiteSearchService.Hit::getKind).contains("교환");
        assertThat(cosmo.isHasMore()).isTrue();
        assertThat(cosmo.getMoreHref()).isEqualTo("/cosmo/objekts?search=%EC%A7%80%EC%97%B0");

        when(objekts.findCollections("triples")).thenReturn(List.of(
                objekt("1", "2026-01-01"), objekt("2", "2026-02-01"),
                objekt("3", "2026-03-01"), objekt("4", "2026-04-01")));
        assertThat(tab(search.search("지연", "cosmo"), "cosmo").isHasMore()).isFalse();
        when(objekts.findCollections("triples")).thenReturn(List.of(
                objekt("1", "2026-01-01"), objekt("2", "2026-02-01"),
                objekt("3", "2026-03-01"), objekt("4", "2026-04-01"), objekt("5", "2026-05-01")));
        assertThat(tab(search.search("지연", "cosmo"), "cosmo").isHasMore()).isFalse();
    }

    @Test
    void keywordFillsEverySection() {
        when(objekts.findCollections("triples")).thenReturn(List.of());
        SiteSearchService.Page page = search.search("없는검색어", "cosmo");
        assertThat(page.getTabs()).extracting(SiteSearchService.Tab::getId)
                .containsExactly("cosmo", "media", "info", "schedule");
        assertThat(page.getTabs()).allMatch(tab -> !tab.isHasHits() || tab.getCount() <= SiteSearchService.LIMIT);
    }

    @Test
    void emptyKeywordDoesNotQuerySourcesAndUnknownTabFallsBack() {
        SiteSearchService.Page empty = search.search("  ", "nope");
        assertThat(empty.isHasAny()).isFalse();
        assertThat(empty.getActiveTab()).isEqualTo("cosmo");
        assertThat(empty.getTabs()).extracting(SiteSearchService.Tab::getId)
                .containsExactly("cosmo", "media", "info", "schedule");
    }

    @Test
    void includesSocialVideosInCustomTabsWithoutDuplicatingDefaultTabs() {
        var standard = MediaDto.builder().tab("mv").youtubeId("ig:mv").title("서연 릴스")
                .provider(com.example.triplesweb.media.MediaProvider.INSTAGRAM).providerPostId("mv").build();
        var custom = MediaDto.builder().tab("stage").youtubeId("ig:stage").title("서연 릴스")
                .provider(com.example.triplesweb.media.MediaProvider.INSTAGRAM).providerPostId("stage").build();
        when(media.allByTab("mv")).thenReturn(List.of(standard));
        when(media.listAll()).thenReturn(List.of(standard, custom));
        assertThat(search.searchTab("서연", "media").getHits()).extracting(SiteSearchService.Hit::getHref)
                .containsExactlyInAnyOrder("/media/official/ig:mv", "/media/official/ig:stage");
    }

    @Test
    void initialSearchDefersInactiveTabsAndLazyTabsMatchTheFullSearch() {
        Archive photo = new Archive();
        photo.setDescription("서연 직캠");
        when(archives.searchLatestByType(eq(MediaType.IMAGE), eq("서연"), eq(8))).thenReturn(List.of(photo));
        when(media.allByTab(anyString())).thenReturn(List.of());
        when(media.allByTab("mv")).thenReturn(List.of(MediaDto.builder()
                .tab("mv").youtubeId("abcdefghijk").title("서연 MV").artistNames("서연").build()));
        Shop goods = new Shop();
        goods.setId(5L);
        goods.setTitle("서연 키링");
        goods.setSalesPeriod("");
        when(shop.listCards()).thenReturn(List.of(new ShopListCard(goods)));
        stubSchedules(List.of(
                new Schedule("서연 생일", LocalDate.of(2026, 8, 6), LocalDate.of(2026, 8, 6))));
        when(objekts.findCollections("triples")).thenReturn(List.of(
                Map.of("member", "서연", "collectionNo", "101", "season", "Atom01", "createdAt", "2026-01-01")));

        SiteSearchService.Page full = search.search("서연", "cosmo");
        SiteSearchService.Page initial = search.searchInitial("서연", "cosmo");

        assertThat(initial.getTabs()).extracting(SiteSearchService.Tab::getId)
                .containsExactlyElementsOf(full.getTabs().stream().map(SiteSearchService.Tab::getId).toList());
        assertThat(tab(initial, "cosmo").isDeferred()).isFalse();
        assertThat(tab(initial, "cosmo").getHits()).extracting(SiteSearchService.Hit::getHref)
                .containsExactlyElementsOf(tab(full, "cosmo").getHits().stream().map(SiteSearchService.Hit::getHref).toList());
        assertThat(initial.isHasPending()).isTrue();
        for (String id : List.of("media", "info", "schedule")) {
            assertThat(tab(initial, id).isDeferred()).isTrue();
            assertThat(tab(initial, id).getHits()).isEmpty();
            assertThat(tab(initial, id).getLoadHref()).isEqualTo("/search?keyword=%EC%84%9C%EC%97%B0&tab=" + id + "&partial=1");
            var lazy = search.searchTab("서연", id);
            assertThat(lazy.isDeferred()).isFalse();
            assertThat(lazy.getHits()).isNotEmpty();
            assertThat(lazy.getHits()).extracting(SiteSearchService.Hit::getHref)
                    .containsExactlyElementsOf(tab(full, id).getHits().stream().map(SiteSearchService.Hit::getHref).toList());
            assertThat(lazy.getLabel()).isEqualTo(tab(full, id).getLabel());
            assertThat(lazy.getMoreHref()).isEqualTo(tab(full, id).getMoreHref());
        }
        // 활성 분류를 바꾸면 그 분류만 첫 응답에 담긴다.
        SiteSearchService.Page mediaActive = search.searchInitial("서연", "media");
        assertThat(tab(mediaActive, "media").isDeferred()).isFalse();
        assertThat(tab(mediaActive, "media").isActive()).isTrue();
        assertThat(tab(mediaActive, "cosmo").isDeferred()).isTrue();
        assertThat(search.searchTab("서연", "nope")).isNull();
        assertThat(search.searchTab("  ", "media")).isNull();
    }

    @Test
    void initialSearchKeepsAboutAndMembersInTheFirstResponse() {
        Album album = new Album();
        album.setAlbumId(14L);
        album.setAlbumName("ASSEMBLE");
        var track = mock(com.example.triplesweb.repository.AlbumRepository.SearchTrack.class);
        when(track.getAlbumId()).thenReturn(album.getAlbumId());
        when(track.getAlbumName()).thenReturn(album.getAlbumName());
        when(albums.searchTracks()).thenReturn(List.of(track));

        SiteSearchService.Page page = search.searchInitial("assemble", "about");
        assertThat(tab(page, "about").getHits()).extracting(SiteSearchService.Hit::getHref)
                .containsExactly("/about/albums/14");
        assertThat(tab(page, "about").isDeferred()).isFalse();
        assertThat(page.getActiveTab()).isEqualTo("about");
        assertThat(search.searchInitial("assemble", null).isHasAny()).isTrue();
    }

    @Test
    void indexedObjektSearchMatchesDirectFilterOrderForLargeCatalog() {
        List<Map<String, Object>> largeCatalog = new java.util.ArrayList<>();
        for (int i = 1; i <= 250; i++) {
            String member = (i % 3 == 0) ? "SeoYeon" : (i % 3 == 1 ? "HaYeon" : "ChaeWon");
            String season = (i % 2 == 0) ? "Cream02" : "Atom01";
            String colNo = String.format("%03dA", 100 + i);
            largeCatalog.add(Map.of(
                    "member", member,
                    "artist", "tripleS",
                    "season", season,
                    "collectionNo", colNo,
                    "collectionId", season + " " + member + " " + colNo,
                    "slug", (season + "-" + member + "-" + colNo).toLowerCase(),
                    "searchText", season + " " + member + " " + colNo + " tripleS",
                    "createdAt", String.format("2026-01-%02dT%02d:00:00Z", (i % 28) + 1, i % 24)
            ));
        }
        List<Map<String, Object>> immutable = List.copyOf(largeCatalog);
        when(objekts.findCollections("triples")).thenReturn(immutable);

        for (String query : List.of("tripleS", "s1", "cc", "cc350", "서연", "없는검색어")) {
            List<String> expectedSlugs = immutable.stream()
                    .filter(item -> SiteSearchService.objektMatches(query, item))
                    .sorted(java.util.Comparator.comparing((Map<String, Object> item) -> String.valueOf(item.get("createdAt")),
                            java.util.Comparator.reverseOrder()))
                    .limit(SiteSearchService.OBJEKT_LIMIT)
                    .map(com.example.triplesweb.util.ObjektLinks::detail)
                    .toList();
            List<String> actualHrefs = tab(search.search(query, "cosmo"), "cosmo").getHits().stream()
                    .filter(SiteSearchService.Hit::isObjekt)
                    .map(SiteSearchService.Hit::getHref)
                    .toList();
            assertThat(actualHrefs).as("query=%s", query).containsExactlyElementsOf(expectedSlugs);
        }
    }

    private static Map<String, Object> objekt(String number, String createdAt) {
        return Map.of("member", "지연", "collectionNo", number,
                "collectionId", "id-" + number, "slug", "slug-" + number, "createdAt", createdAt);
    }

    @Test
    void combinedObjectAndCastQueriesMatchAllTokens() {
        when(objekts.findCollections("triples")).thenReturn(List.of(
                Map.of("member", "Kaede", "collectionNo", "101"),
                Map.of("member", "Kaede", "collectionNo", "201"),
                Map.of("member", "SeoYeon", "collectionNo", "101")));
        assertThat(search.searchTab("카에데 101", "cosmo").getHits()).extracting(SiteSearchService.Hit::getLabel)
                .containsExactly("카에데 101");
        when(media.allByTab("mv")).thenReturn(List.of(
                MediaDto.builder().title("두 멤버").youtubeId("yes").artistNames("신위, 김유연").build(),
                MediaDto.builder().title("한 멤버").youtubeId("no").artistNames("신위").build(),
                MediaDto.builder().title("서연 직캠").youtubeId("title").publishedOn("2020-01-01").build(),
                MediaDto.builder().title("새 직캠").youtubeId("cast").artistNames("윤서연").publishedOn("2026-01-01").build()));
        assertThat(search.searchTab("신위 김유연", "media").getHits()).extracting(SiteSearchService.Hit::getHref)
                .containsExactly("/media/official/yes");
        assertThat(search.searchTab("서연", "media").getHits()).extracting(SiteSearchService.Hit::getHref)
                .containsExactly("/media/official/title", "/media/official/cast");
    }

    @Test
    void albumTracksAndCalendarUnitNamesAreSearchable() {
        var unit = new com.example.triplesweb.entity.Unit();
        unit.setUnitId(5L);
        unit.setUnitName("+(KR)ystal Eyes");
        when(units.listVisible()).thenReturn(List.of(unit));
        when(decorations.findAll()).thenReturn(List.of(new com.example.triplesweb.dto.CalendarDecorationDto(
                5L, "크리스탈 아이즈 기념일", "UNIT", LocalDate.of(2023, 5, 4), "+(KR)ystal Eyes", "", "", "", true)));
        var tracks = List.of(albumTrack(1L, "ACCESS", "Generation"),
                albumTrack(2L, "ASSEMBLE24", "Girls Never Die"),
                albumTrack(3L, "일본 앨범 Girls Never Die", "Girls Never Die"));
        when(albums.searchTracks()).thenReturn(tracks);
        assertThat(tab(search.search("크리스탈아이즈", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getHref).containsExactly("/about/units?tab=unit-5");
        assertThat(tab(search.search("Generation", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getSnippet).containsExactly("수록곡 Generation");
        assertThat(tab(search.search("Girls Never Die", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getLabel).containsExactly("일본 앨범 Girls Never Die", "ASSEMBLE24");
    }

    @Test
    void scheduleResultsReturnSpecificLinksAndOneFutureOccurrence() {
        LocalDate today = calendar.today();
        var birthday = new SiteCalendarService.Item("birthday-16-2027", SiteCalendarService.Kind.BIRTHDAY,
                today.plusDays(2), today.plusDays(2), "카에데 생일", "카에데", "#123", "생일",
                "/schedule?date=" + today.plusDays(2), "", "카에데", "", true);
        var unit = new SiteCalendarService.Item("decoration-5-2026", SiteCalendarService.Kind.UNIT,
                today, today, "NXT 기념일", "NXT", "#123", "유닛", "/schedule?date=" + today, "", "", "NXT", true);
        var secondUnit = new SiteCalendarService.Item("decoration-5-2027", SiteCalendarService.Kind.UNIT,
                today.plusYears(1), today.plusYears(1), "NXT 기념일", "NXT", "#123", "유닛",
                "/schedule?date=" + today.plusYears(1), "", "", "NXT", true);
        var tour = new SiteCalendarService.Item("9", SiteCalendarService.Kind.SCHEDULE, today, today,
                "Tour", "Tour", "#123", "공연", "/schedule/9", "시카고", "", "", false);
        when(calendar.readFeed(today, today.plusYears(1).plusDays(1)))
                .thenReturn(new SiteCalendarService.FeedResult(List.of(unit, birthday, secondUnit, tour), 0));
        for (String keyword : List.of("카에데 생일", "생일")) {
            assertThat(search.searchTab(keyword, "schedule").getHits())
                    .extracting(SiteSearchService.Hit::getLabel).containsExactly("카에데 생일");
        }
        assertThat(search.searchTab("NXT 기념일", "schedule").getHits())
                .extracting(SiteSearchService.Hit::getHref).containsExactly("/schedule?date=" + today);
        assertThat(search.searchTab("시카고", "schedule").getHits())
                .extracting(SiteSearchService.Hit::getHref).containsExactly("/schedule/9");
        Event event = new Event();
        event.setEventId(18L);
        event.setEventName("북미 투어");
        EventStop stop = new EventStop();
        stop.setRegion("시카고");
        stop.setVenue("Chicago Theatre");
        stop.setSetlist("Generation");
        event.setStops(List.of(stop));
        when(events.listGroupedBySection()).thenReturn(List.of(EventSectionGroupDto.builder()
                .name("공연").events(List.of(new EventListCard(event))).build()));
        for (String keyword : List.of("시카고", "Chicago Theatre", "Generation")) {
            assertThat(search.searchTab(keyword, "info").getHits())
                    .extracting(SiteSearchService.Hit::getSnippet).containsExactly(keyword);
        }
    }

    @Test
    void menuAndCatalogSuggestionsAreBoundedAndDoNotFetchData() {
        var tracks = java.util.stream.IntStream.rangeClosed(1, 12)
                .mapToObj(i -> albumTrack(i, "테스트 " + i, null)).toList();
        when(albums.searchTracks()).thenReturn(tracks);
        search.refreshSuggestions();
        org.mockito.Mockito.clearInvocations(albums, artists, units, decorations, calendar);
        assertThat(search.suggest("테스트")).hasSize(8);
        assertThat(search.suggest("총공")).extracting(SiteSearchService.Suggestion::href).containsExactly("/info/voting");
        assertThat(search.suggest("그래비티")).extracting(SiteSearchService.Suggestion::href).containsExactly("/cosmo/gravity");
        org.mockito.Mockito.verify(calendar, org.mockito.Mockito.atLeastOnce()).today();
        org.mockito.Mockito.verifyNoMoreInteractions(calendar);
        org.mockito.Mockito.verifyNoInteractions(albums, artists, units, decorations);
    }

    @Test
    void searchSeparatesFailureFromAnEmptySection() {
        assertThat(search.searchTab("없는 검색어", "info").isFailed()).isFalse();
        when(events.listGroupedBySection()).thenThrow(IllegalStateException.class);
        assertThat(search.searchTab("없는 검색어", "info").isFailed()).isTrue();
    }

    private static com.example.triplesweb.repository.AlbumRepository.SearchTrack albumTrack(long id, String album, String title) {
        var row = mock(com.example.triplesweb.repository.AlbumRepository.SearchTrack.class);
        when(row.getAlbumId()).thenReturn(id);
        when(row.getAlbumName()).thenReturn(album);
        when(row.getTrackTitle()).thenReturn(title);
        return row;
    }

    private void stubSchedules(List<Schedule> schedules) {
        LocalDate today = calendar.today();
        List<SiteCalendarService.Item> feed = new java.util.ArrayList<>();
        for (int i = 0; i < schedules.size(); i++) {
            var schedule = schedules.get(i);
            String id = String.valueOf(i + 1);
            feed.add(new SiteCalendarService.Item(id, SiteCalendarService.Kind.SCHEDULE, schedule.getStart(),
                    schedule.getEnd() == null ? schedule.getStart() : schedule.getEnd(), schedule.getTitle(),
                    schedule.getTitle(), "#00f5d4", "일정", "/schedule/" + id, "", "", "", false));
        }
        when(calendar.readFeed(today.minusYears(1), today)).thenReturn(new SiteCalendarService.FeedResult(feed, 0));
        when(calendar.registeredSchedules()).thenReturn(feed);
    }

    @Test
    void punctuationAlbumUnitAndEventNamesStaySearchable() {
        var tracks = List.of(
                albumTrack(1L, "###", null),
                albumTrack(2L, "LOVE & POP", null),
                albumTrack(3L, "Girls' Capitalism", null));
        when(albums.searchTracks()).thenReturn(tracks);
        var unit = new Unit();
        unit.setUnitId(8L);
        unit.setUnitName("∞!");
        when(units.listVisible()).thenReturn(List.of(unit));
        Event event = new Event();
        event.setEventId(3L);
        event.setEventName("@%");
        when(events.listGroupedBySection()).thenReturn(List.of(EventSectionGroupDto.builder()
                .name("공연").events(List.of(new EventListCard(event))).build()));
        assertThat(tab(search.search("###", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getLabel).containsExactly("###");
        assertThat(tab(search.search("LOVE&POP", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getLabel).contains("LOVE & POP");
        assertThat(tab(search.search("girls capitalism", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getLabel).contains("Girls' Capitalism");
        assertThat(tab(search.search("∞!", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getHref).containsExactly("/about/units?tab=unit-8");
        assertThat(search.searchTab("@%", "info").getHits())
                .extracting(SiteSearchService.Hit::getLabel).containsExactly("@%");
        var crystal = new Unit();
        crystal.setUnitId(5L);
        crystal.setUnitName("+(KR)ystal Eyes");
        when(units.listVisible()).thenReturn(List.of(crystal));
        assertThat(tab(search.search("+(KR)ystal Eyes", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getLabel).containsExactly("+(KR)ystal Eyes");
        assertThat(tab(search.search("krystal", null), "about").getHits())
                .extracting(SiteSearchService.Hit::getLabel).containsExactly("+(KR)ystal Eyes");
    }

    @Test
    void registeredSchedulesOlderThanAYearRemainSearchable() {
        LocalDate old = calendar.today().minusYears(2);
        var item = new SiteCalendarService.Item("44", SiteCalendarService.Kind.SCHEDULE, old, old,
                "오래된 팬싸", "오래된 팬싸", "#123", "팬싸", "/schedule/44", "", "", "", false);
        when(calendar.registeredSchedules()).thenReturn(List.of(item));
        assertThat(search.searchTab("오래된 팬싸", "schedule").getHits())
                .extracting(SiteSearchService.Hit::getHref).containsExactly("/schedule/44");
    }

    @Test
    void partialSourceFailureKeepsHitsAndEmptyFailureIsMarked() {
        when(shop.listCards()).thenThrow(IllegalStateException.class);
        Event event = new Event();
        event.setEventId(18L);
        event.setEventName("북미 투어");
        when(events.listGroupedBySection()).thenReturn(List.of(EventSectionGroupDto.builder()
                .name("공연").events(List.of(new EventListCard(event))).build()));
        assertThat(search.searchTab("북미", "info").isFailed()).isFalse();
        assertThat(search.searchTab("북미", "info").getHits()).isNotEmpty();
        when(events.listGroupedBySection()).thenThrow(IllegalStateException.class);
        assertThat(search.searchTab("북미", "info").isFailed()).isTrue();
    }

    @Test
    void suggestionRanksExactAliasAheadOfPartialLabels() {
        var unit = new Unit();
        unit.setUnitId(5L);
        unit.setUnitName("+(KR)ystal Eyes");
        when(units.listVisible()).thenReturn(List.of(unit));
        when(decorations.findAll()).thenReturn(List.of(new com.example.triplesweb.dto.CalendarDecorationDto(
                5L, "크리스탈 아이즈 기념일", "UNIT", LocalDate.of(2023, 5, 4), "+(KR)ystal Eyes", "", "", "", true)));
        var tracks = List.of(albumTrack(1L, "크리스탈 이야기", null));
        when(albums.searchTracks()).thenReturn(tracks);
        search.refreshSuggestions();
        assertThat(search.suggest("크리스탈아이즈")).extracting(SiteSearchService.Suggestion::type)
                .startsWith("유닛");
        assertThat(search.suggest("스")).isEmpty();
    }

    @Test
    void failedSuggestionSourceKeepsThePreviousGroup() {
        var unit = new Unit();
        unit.setUnitId(5L);
        unit.setUnitName("NXT");
        when(units.listVisible()).thenReturn(List.of(unit));
        search.refreshSuggestions();
        when(units.listVisible()).thenThrow(IllegalStateException.class);
        search.refreshSuggestions();
        assertThat(search.suggest("NXT")).extracting(SiteSearchService.Suggestion::type).contains("유닛");
    }

    @Test
    void tradeSearchUsesTokenAndMatching() {
        Article trade = new Article();
        trade.setId(7L);
        trade.setTitle("카에데 포카 교환");
        when(articles.searchTitlesByTokens("trade", "카에데 포카", 8)).thenReturn(List.of(trade));
        assertThat(search.searchTab("카에데 포카", "cosmo").getHits())
                .extracting(SiteSearchService.Hit::getLabel).contains("카에데 포카 교환");
    }

    private static SiteSearchService.Tab tab(SiteSearchService.Page page, String id) {
        return page.getTabs().stream().filter(item -> id.equals(item.getId())).findFirst().orElseThrow();
    }
}
