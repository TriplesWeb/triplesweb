package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class SiteAlertsServiceTest {
    @Test
    void releasesAndEventsStartAtKoreanMidnightAndMultiDayStopsGetNewIds() {
        var albums = mock(AlbumService.class);
        var events = mock(EventService.class);
        var calendar = mock(SiteCalendarService.class);
        var objekts = mock(ObjektService.class);
        var live = mock(ObjektLiveSettings.class);
        var day = LocalDate.of(2026, 12, 27);
        var album = new com.example.triplesweb.entity.Album();
        album.setAlbumId(1L);
        album.setAlbumName("시험 앨범");
        album.setReleaseDate("20261227");
        var second = new com.example.triplesweb.entity.Album();
        second.setAlbumId(2L);
        second.setAlbumName("두 번째 앨범");
        second.setReleaseDate("2026-12-27");
        when(albums.listAll()).thenReturn(List.of(album, second));
        var stop = new com.example.triplesweb.entity.EventStop();
        stop.setEventDate("2026.12.27~2026.12.28");
        var event = new com.example.triplesweb.entity.Event();
        event.setEventId(4L);
        event.setEventName("겨울 팬콘");
        event.setStops(List.of(stop));
        when(events.listGroupedBySection()).thenReturn(List.of(com.example.triplesweb.dto.EventSectionGroupDto.builder()
                .name("팬콘").events(List.of(new com.example.triplesweb.dto.EventListCard(event))).build()));
        when(calendar.feed(day, day.plusDays(1))).thenReturn(List.of(
                new SiteCalendarService.Item("schedule-1", SiteCalendarService.Kind.SCHEDULE, day, day,
                        "겨울 팬콘", "", "", "행사", "/schedule/1", "", "", "", false),
                new SiteCalendarService.Item("schedule-2", SiteCalendarService.Kind.SCHEDULE, day, day,
                        "2026 tripleS World Tour [ANDLESS] in New York", "", "", "기타", "/schedule/2", "", "", "", false),
                new SiteCalendarService.Item("schedule-3", SiteCalendarService.Kind.SCHEDULE, day, day,
                        "시험 앨범 발매", "", "", "발매", "/schedule/3", "", "", "", false)));
        var before = java.time.Instant.parse("2026-12-26T14:59:59Z");
        var now = new java.util.concurrent.atomic.AtomicReference<>(before);
        var clock = new java.time.Clock() {
            public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
            public java.time.Clock withZone(java.time.ZoneId zone) { return java.time.Clock.fixed(instant(), zone); }
            public java.time.Instant instant() { return now.get(); }
        };
        var service = new SiteAlertsService(objekts, live, albums, events, calendar, clock);
        assertThat(items(service.alerts())).isEmpty();
        assertThat(service.alerts().get("nextRefreshMs")).isEqualTo(1000L);
        now.set(before.plusSeconds(1));
        var today = items(service.alerts());
        assertThat(today).extracting(SiteAlertsService.Item::type)
                .containsExactly("RELEASE", "RELEASE", "FANMEETING", "CONCERT");
        when(albums.listAll()).thenThrow(new IllegalStateException());
        now.set(before.plusSeconds(86401));
        assertThat(items(service.alerts())).singleElement().satisfies(item -> {
            assertThat(item.type()).isEqualTo("FANMEETING");
            assertThat(item.id()).isNotEqualTo(today.get(2).id());
        });
    }

    @Test
    void birthdayAndUnitAnniversaryUseSnapshotImagesWithEmptyFallback() {
        var day = LocalDate.of(2026, 12, 26);
        var objekts = mock(ObjektService.class);
        var live = mock(ObjektLiveSettings.class);
        var albums = mock(AlbumService.class);
        var events = mock(EventService.class);
        var calendar = mock(SiteCalendarService.class);
        var artists = mock(ArtistSnapshotService.class);
        var units = mock(UnitService.class);

        var kaede = new com.example.triplesweb.entity.Artist();
        kaede.setName("카에데");
        kaede.setProfileImage("https://i.namu.wiki/i/kaede.webp");
        var noPhoto = new com.example.triplesweb.entity.Artist();
        noPhoto.setName("서아");
        when(artists.findAll()).thenReturn(List.of(kaede, noPhoto));

        var aaa = new com.example.triplesweb.entity.Unit();
        aaa.setUnitName("Acid Angel from Asia");
        aaa.setSmallName("AAA");
        aaa.setUnitImage("/images/archive/unit-folders/27.png");
        var plainUnit = new com.example.triplesweb.entity.Unit();
        plainUnit.setUnitName("NXT");
        when(units.listVisibleForArchive()).thenReturn(List.of(aaa, plainUnit));

        when(calendar.feed(day, day.plusDays(1))).thenReturn(List.of(
                new SiteCalendarService.Item("birthday-9-2026", SiteCalendarService.Kind.BIRTHDAY, day, day,
                        "카에데 생일", "카에데", "#ffc935", "생일", "/schedule?date=2026-12-26", "", "카에데", "", true),
                new SiteCalendarService.Item("birthday-23-2026", SiteCalendarService.Kind.BIRTHDAY, day, day,
                        "서아 생일", "서아", "#cff3ff", "생일", "/schedule?date=2026-12-26", "", "서아", "", true),
                new SiteCalendarService.Item("decoration-1-2026", SiteCalendarService.Kind.UNIT, day, day,
                        "AAA 기념일", "AAA", "#c699d4", "유닛", "/schedule?date=2026-12-26", "", "", "Acid Angel from Asia", true),
                new SiteCalendarService.Item("decoration-2-2026", SiteCalendarService.Kind.UNIT, day, day,
                        "NXT 기념일", "NXT", "#1496b4", "유닛", "/schedule?date=2026-12-26", "", "", "NXT", true)));

        var clock = java.time.Clock.fixed(java.time.Instant.parse("2026-12-26T03:00:00Z"), java.time.ZoneOffset.UTC);
        var service = new SiteAlertsService(objekts, live, albums, events, calendar, artists, units, clock);
        var result = items(service.alerts());
        assertThat(result).extracting(SiteAlertsService.Item::title, SiteAlertsService.Item::imageUrl)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("카에데 생일", "https://i.namu.wiki/i/kaede.webp"),
                        org.assertj.core.groups.Tuple.tuple("서아 생일", ""),
                        org.assertj.core.groups.Tuple.tuple("AAA 기념일", "/images/archive/unit-folders/27.png"),
                        org.assertj.core.groups.Tuple.tuple("NXT 기념일", ""));

        when(artists.findAll()).thenThrow(new IllegalStateException("snapshot down"));
        when(units.listVisibleForArchive()).thenThrow(new IllegalStateException("units down"));
        var resilient = new SiteAlertsService(objekts, live, albums, events, calendar, artists, units, clock);
        assertThat(items(resilient.alerts())).hasSize(4)
                .allMatch(item -> item.imageUrl().isEmpty());
    }

    @SuppressWarnings("unchecked")
    private static List<SiteAlertsService.Item> items(Map<String, Object> response) {
        return (List<SiteAlertsService.Item>) response.get("items");
    }

    @Test
    @SuppressWarnings("unchecked")
    void alertsReturnTodayReleasedDrops() {
        ObjektService objekts = mock(ObjektService.class);
        ObjektLiveSettings live = mock(ObjektLiveSettings.class);
        String today = todayNoon();
        when(objekts.catalogSignature()).thenReturn("sig-2");
        when(objekts.catalogCount()).thenReturn(24);
        when(live.dropWindow()).thenReturn(true);
        when(objekts.newestDrops()).thenReturn(List.of(
                Map.of("label", "Cream02(CC) 350z 새 오브젝트 출시",
                        "href", "/cosmo/objekts?season=cream02&kind=350z",
                        "collectionId", "Cream02 HaYeon 350z",
                        "createdAt", today)
        ));

        Map<String, Object> body = new SiteAlertsService(objekts, live, mock(AlbumService.class), mock(EventService.class),
                mock(SiteCalendarService.class), java.time.Clock.systemUTC()).alerts();
        assertThat(body.get("catalogSig")).isEqualTo("sig-2");
        assertThat(body.get("dropWindow")).isEqualTo(true);
        List<Map<String, Object>> newest = (List<Map<String, Object>>) body.get("objekts");
        assertThat(newest).hasSize(1);
        assertThat(newest.get(0).get("label")).isEqualTo("Cream02(CC) 350z 새 오브젝트 출시");
        assertThat(newest.get(0).get("href")).isEqualTo("/cosmo/objekts?season=cream02&kind=350z");
        assertThat(newest.get(0).get("createdAt")).isEqualTo(today);
    }

    @Test
    @SuppressWarnings("unchecked")
    void alertsHideOlderCatalogRowsAndDropWindowWithoutARelease() {
        ObjektService objekts = mock(ObjektService.class);
        ObjektLiveSettings live = mock(ObjektLiveSettings.class);
        when(objekts.catalogSignature()).thenReturn("sig-3");
        when(objekts.catalogCount()).thenReturn(24);
        when(live.dropWindow()).thenReturn(true);
        when(objekts.newestDrops()).thenReturn(List.of(
                Map.of("label", "Cream02(CC) 334Z 새 오브젝트 출시",
                        "href", "/cosmo/objekts?season=cream02&kind=334z",
                        "createdAt", "2026-11-10T09:00:00Z")
        ));

        Map<String, Object> body = new SiteAlertsService(objekts, live, mock(AlbumService.class), mock(EventService.class),
                mock(SiteCalendarService.class), java.time.Clock.systemUTC()).alerts();
        assertThat((List<?>) body.get("objekts")).isEmpty();
        assertThat(body.get("dropWindow")).isEqualTo(false);
    }

    @Test
    @SuppressWarnings("unchecked")
    void alertsKeepTodayDropsEvenOutsideDropHours() {
        ObjektService objekts = mock(ObjektService.class);
        ObjektLiveSettings live = mock(ObjektLiveSettings.class);
        String today = todayNoon();
        when(objekts.catalogSignature()).thenReturn("sig-4");
        when(objekts.catalogCount()).thenReturn(24);
        when(live.dropWindow()).thenReturn(false);
        when(objekts.newestDrops()).thenReturn(List.of(
                Map.of("label", "Cream02(CC) 350z 새 오브젝트 출시",
                        "href", "/cosmo/objekts?season=cream02&kind=350z",
                        "createdAt", today)
        ));

        Map<String, Object> body = new SiteAlertsService(objekts, live, mock(AlbumService.class), mock(EventService.class),
                mock(SiteCalendarService.class), java.time.Clock.systemUTC()).alerts();
        assertThat(body.get("dropWindow")).isEqualTo(false);
        List<Map<String, Object>> newest = (List<Map<String, Object>>) body.get("objekts");
        assertThat(newest).hasSize(1);
        assertThat(newest.get(0).get("label")).isEqualTo("Cream02(CC) 350z 새 오브젝트 출시");
    }

    @Test
    void releasedTodayKeepsThreeNewestOfToday() {
        LocalDate today = LocalDate.of(2026, 11, 15);
        List<Map<String, Object>> drops = List.of(
                Map.of("label", "a", "createdAt", "2026-11-15T04:00:00Z"),
                Map.of("label", "b", "createdAt", "2026-11-15T03:00:00Z"),
                Map.of("label", "c", "createdAt", "2026-11-15T02:00:00Z"),
                Map.of("label", "d", "createdAt", "2026-11-15T01:00:00Z"),
                Map.of("label", "old", "createdAt", "2026-11-14T14:00:00Z")
        );
        assertThat(SiteAlertsService.releasedToday(drops, today))
                .extracting(drop -> drop.get("label"))
                .containsExactly("a", "b", "c");
    }

    @Test
    void dropAlertsKeepOnlyThreeNewestGroups() {
        List<Map<String, Object>> views = List.of(
                row("Cream02", "334Z", "HaYeon", "2026-11-15T08:00:00Z"),
                row("Cream02", "336Z", "HaYeon", "2026-11-15T07:00:00Z"),
                row("Cream02", "337Z", "HaYeon", "2026-11-15T06:00:00Z"),
                row("Cream02", "335Z", "HaYeon", "2026-11-15T05:00:00Z")
        );
        assertThat(ObjektService.dropAlerts(views)).extracting(drop -> drop.get("label"))
                .containsExactly(
                        "Cream02(CC) 334Z 새 오브젝트 출시",
                        "Cream02(CC) 336Z 새 오브젝트 출시",
                        "Cream02(CC) 337Z 새 오브젝트 출시");
    }

    @Test
    void dropAlertsCollapseSameSeasonNumberIntoOneRow() {
        Map<String, Object> hayeon = row("Cream02", "350z", "HaYeon", "2026-11-10T10:00:00Z");
        Map<String, Object> seoyeon = row("Cream02", "350z", "SeoYeon", "2026-11-10T09:00:00Z");
        Map<String, Object> older = row("Atom01", "101", "HaYeon", "2025-01-01T00:00:00Z");

        List<Map<String, Object>> drops = ObjektService.dropAlerts(List.of(hayeon, seoyeon, older));
        assertThat(drops).hasSize(2);
        assertThat(drops.get(0).get("label")).isEqualTo("Cream02(CC) 350z 새 오브젝트 출시");
        assertThat(drops.get(0).get("href")).isEqualTo("/cosmo/objekts?season=cream02&kind=350z");
        assertThat(drops.get(0).get("createdAt")).isEqualTo("2026-11-10T09:00:00Z");
        assertThat(drops.get(0).get("label").toString()).doesNotContain("HaYeon").doesNotContain("SeoYeon");
        assertThat(drops.get(1).get("label")).isEqualTo("Atom01(A) 101 새 오브젝트 출시");
    }

    @Test
    void dropLabelsOmitUnknownOrMissingSeasonCodes() {
        Map<String, Object> unknown = row("Welcome", "001Z", "HaYeon", "2026-01-02T00:00:00Z");
        Map<String, Object> noSeason = row("", "002A", "SeoYeon", "2026-01-01T00:00:00Z");
        List<Map<String, Object>> drops = ObjektService.dropAlerts(List.of(unknown, noSeason));
        assertThat(drops).extracting(drop -> drop.get("label"))
                .containsExactly("Welcome 001Z 새 오브젝트 출시", "002A 새 오브젝트 출시");
    }

    private static Map<String, Object> row(String season, String number, String member, String createdAt) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("season", season);
        item.put("seasonKey", season.toLowerCase());
        item.put("collectionNo", number);
        item.put("member", member);
        item.put("createdAt", createdAt);
        item.put("collectionId", season + " " + member + " " + number);
        item.put("slug", member.toLowerCase() + number.toLowerCase());
        return item;
    }

    private static String todayNoon() {
        return LocalDate.now(ObjektLiveSettings.ZONE).atTime(12, 0)
                .atZone(ObjektLiveSettings.ZONE).toInstant().toString();
    }
}
