package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeOembedClient;
import com.example.triplesweb.media.LocalMediaCatalog;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaProvider;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.media.SocialMediaLinks;
import com.example.triplesweb.repository.MediaRemovalRepository;
import com.example.triplesweb.repository.MediaRepository;
import com.example.triplesweb.util.MediaOrdering;
import jakarta.persistence.EntityManager;
import org.hibernate.resource.jdbc.spi.StatementInspector;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@DataJpaTest(properties = {
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.session_factory.statement_inspector=com.example.triplesweb.service.MediaSocialServiceTest$Statements"
})
@ActiveProfiles("test")
@Import({MediaService.class, MediaCatalogCache.class, SocialMediaUploadFiles.class})
class MediaSocialServiceTest {
    public static class Statements implements StatementInspector {
        private static final ThreadLocal<List<String>> CAPTURED = new ThreadLocal<>();

        @Override
        public String inspect(String sql) {
            List<String> statements = CAPTURED.get();
            if (statements != null && sql.startsWith("update media set")) statements.add(sql);
            return sql;
        }
    }


    @Autowired MediaService service;
    @Autowired MediaRepository media;
    @Autowired MediaRemovalRepository removals;
    @Autowired MediaCatalogCache cache;
    @Autowired EntityManager em;
    @Autowired JdbcTemplate jdbc;
    @MockitoBean LocalMediaCatalog local;
    @MockitoBean YoutubeDataApiClient youtube;
    @MockitoBean YoutubeOembedClient oembed;
    @MockitoBean MediaNavService nav;
    @MockitoBean FileStorageService storage;

    @BeforeEach
    void setup() {
        cache.evict();
        when(nav.hasTab("shorts")).thenReturn(true);
        when(nav.hasTab("mv")).thenReturn(true);
        when(nav.place(any())).thenAnswer(call -> call.getArgument(0));
        when(nav.storedSubsection("shorts", "challenge")).thenReturn("challenge");
        when(nav.storedSubsection("mv", "teaser")).thenReturn("teaser");
        when(local.appendMissing(any())).thenAnswer(call -> call.getArgument(0));
    }

    @ParameterizedTest
    @EnumSource(value = MediaProvider.class, names = {"TIKTOK", "INSTAGRAM"})
    void registersInShortsAndKeepsTheExistingEndpointKey(MediaProvider provider) {
        MediaDto form = form(provider);
        form.setDescription("업로드 설명");
        long unitId = unitId(false);
        form.setUnitIds(Set.of(unitId, Long.MAX_VALUE));
        service.registerMedia("shorts", form, "");
        String key = form.getYoutubeId();
        var row = media.findByYoutubeIdIgnoreCase(key).orElseThrow();
        assertThat(row.getProvider()).isEqualTo(provider);
        assertThat(row.getProviderPostId()).isEqualTo(form.getProviderPostId());
        assertThat(row.getSourceUrl()).isEqualTo(form.getSourceUrl());
        assertThat(row.getVideoUrl()).isEqualTo(form.getVideoUrl());
        assertThat(row.getCoverUrl()).isEqualTo(form.getCoverUrl());
        assertThat(row.getTab()).isEqualTo("shorts");
        assertThat(row.getDescription()).isNull();
        assertThat(row.isAdminClassified()).isTrue();
        assertThat(row.isCuratedTab()).isFalse();
        assertThat(row.getChannelId()).isNull();
        assertThat(row.getViewCount()).isZero();
        assertThat(row.getMediaDur()).isEmpty();
        assertThat(row.getSortOrder()).isPositive();
        assertThat(media.findAllYoutubeIds()).doesNotContain(key);
        assertThat(media.findByYoutubeIdIn(List.of(key))).isEmpty();
        assertThat(media.findEmptyCast()).noneMatch(item -> key.equals(item.getYoutubeId()));
        assertThat(media.findEmptyCastByIds(List.of(key))).isEmpty();
        assertStatus(HttpStatus.CONFLICT, () -> service.registerMedia("shorts", form, ""));

        Artist artist = artist();
        assertThat(service.updateDetails(key, "편집 설명", "2026-12-20", artist.getName(),
                "shorts", "challenge", "편집 제목", "2:05")).isTrue();
        em.flush();
        em.clear();

        MediaDto detail = service.findOne(MediaTab.SHORTS, key).orElseThrow();
        assertThat(detail.isSocial()).isTrue();
        assertThat(detail.getUnitIds()).containsExactly(unitId);
        assertThat(detail.getViews()).isNull();
        assertThat(detail.getProviderLabel()).isEqualTo(provider.getLabel());
        assertThat(detail.getSourceUrl()).isEqualTo(form.getSourceUrl());
        assertThat(detail.getProviderPostId()).isEqualTo(form.getProviderPostId());
        assertThat(detail.getTitle()).isEqualTo("편집 제목");
        assertThat(detail.getDescription()).isEqualTo("편집 설명");
        assertThat(detail.getPublishedOn()).isEqualTo("2026-12-20");
        assertThat(detail.getDuration()).isEqualTo("2:05");
        assertThat(detail.getSubsection()).isEqualTo("challenge");
        assertThat(detail.getArtistNames()).isEqualTo(artist.getName());
        assertThat(service.catalogByYoutubeId(List.of(key)).get(key)).satisfies(catalog -> {
            assertThat(catalog.getUnitIds()).containsExactly(unitId);
            assertThat(catalog.getVideoUrl()).isEqualTo(form.getVideoUrl());
            assertThat(catalog.getCoverUrl()).isEqualTo(form.getCoverUrl());
        });
        assertThat(service.remove(key)).isTrue();
        em.flush();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM media_unit WHERE media_id = ?", Long.class, row.getId())).isZero();
        assertThat(service.remove(key)).isFalse();
        assertThat(removals.existsById(key)).isFalse();
        verifyNoInteractions(youtube, oembed);
    }

    @Test
    void usesShortsSortOrderSubsectionsAndOptionalArtists() {
        var earlier = form(MediaProvider.TIKTOK);
        service.registerMedia("shorts", earlier, "");
        var earlierRow = media.findByYoutubeIdIgnoreCase(earlier.getYoutubeId()).orElseThrow();
        earlierRow.setSortOrder(-10L);
        assertThat(earlierRow.getArtistNames()).isEmpty();

        var upload = form(MediaProvider.INSTAGRAM);
        upload.setAddFirst(true);
        upload.setSubsection("challenge");
        service.registerMedia("shorts", upload, artist().getName() + "," + artist("니엔", "Nien").getName());
        var row = media.findByYoutubeIdIgnoreCase(upload.getYoutubeId()).orElseThrow();
        assertThat(row.getTab()).isEqualTo("shorts");
        assertThat(row.getSortOrder()).isEqualTo(-11);
        assertThat(row.getSubsection()).isEqualTo("challenge");
        assertThat(row.getArtistNames().split(",")).containsExactlyInAnyOrder("코토네", "니엔");
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.updateDetails(row.getYoutubeId(), null, null, "", "mv", null));
        assertThat(service.assignTabs(List.of(row.getYoutubeId()), "mv", "teaser")).isFalse();
        assertThat(row.getTab()).isEqualTo("shorts");
        assertThat(row.getSubsection()).isEqualTo("challenge");
        assertThat(row.getArtistNames().split(",")).containsExactlyInAnyOrder("코토네", "니엔");
        assertThat(service.assignTabs(List.of(row.getYoutubeId()), "shorts", "")).isTrue();
        assertThat(row.getSubsection()).isEmpty();
        assertThat(service.assignTabs(List.of(row.getYoutubeId()), "shorts", "challenge")).isTrue();
        assertThat(row.getSubsection()).isEqualTo("challenge");
    }

    @Test
    void rejectsUnavailableTabsAndAnotherTabsSubsection() {
        var upload = form(MediaProvider.TIKTOK);
        for (String tab : List.of("unknown", "all", MediaNavService.POOL, "signal", "mv")) {
            assertStatus(HttpStatus.BAD_REQUEST, () -> service.registerMedia(tab, upload, ""));
        }
        upload.setSubsection("teaser");
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registerMedia("shorts", upload, ""));
        when(nav.hasTab("shorts")).thenReturn(false);
        upload.setSubsection("");
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registerMedia("shorts", upload, ""));
        assertThat(media.count()).isZero();
    }

    @Test
    void defaultsBlankUploadDateToTodayInSeoulAndSortsItFirst() {
        MediaDto older = form(MediaProvider.TIKTOK);
        older.setPublishedOn("2020-01-01");
        service.registerMedia("shorts", older, "");

        MediaDto latest = form(MediaProvider.INSTAGRAM);
        latest.setPublishedOn(" ");
        ZoneId seoul = ZoneId.of("Asia/Seoul");
        LocalDate before = LocalDate.now(seoul);
        service.registerMedia("shorts", latest, "");
        LocalDate after = LocalDate.now(seoul);
        em.clear();

        assertThat(media.findByYoutubeIdIgnoreCase(latest.getYoutubeId()).orElseThrow().getPublishedOn())
                .isIn(before, after);
        var listing = new ArrayList<>(service.allByTab("shorts"));
        MediaOrdering.sort(listing, "latest");
        assertThat(listing).extracting(MediaDto::getYoutubeId)
                .containsExactly(latest.getYoutubeId(), older.getYoutubeId());
    }

    @Test
    void preservesExplicitUploadDateAndLetsAnEditClearIt() {
        MediaDto form = form(MediaProvider.TIKTOK);
        form.setPublishedOn("2026-02-28");
        service.registerMedia("shorts", form, "");
        em.clear();

        String key = form.getYoutubeId();
        assertThat(media.findByYoutubeIdIgnoreCase(key).orElseThrow().getPublishedOn())
                .isEqualTo(LocalDate.of(2026, 2, 28));
        assertThat(service.updateDetails(key, null, "", "", "shorts", null)).isTrue();
        em.flush();
        em.clear();
        assertThat(media.findByYoutubeIdIgnoreCase(key).orElseThrow().getPublishedOn()).isNull();
    }

    @Test
    void validatesManualFieldsAndTheCanonicalKey() {
        MediaDto form = form(MediaProvider.TIKTOK);
        when(nav.hasTab("shorts")).thenReturn(false);
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registerMedia("shorts", form, ""));
        when(nav.hasTab("shorts")).thenReturn(true);
        form.setTitle(" ");
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registerMedia("shorts", form, ""));
        form.setTitle("x".repeat(201));
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registerMedia("shorts", form, ""));
        form.setTitle("제목");
        form.setDuration("2:60");
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registerMedia("shorts", form, ""));
        form.setDuration("2:00");
        form.setPublishedOn("2026-02-30");
        assertThatExceptionOfType(ResponseStatusException.class)
                .isThrownBy(() -> service.registerMedia("shorts", form, ""))
                .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST))
                .withMessageContaining("공개일을 확인해 주세요.");
        form.setPublishedOn("2026-02-28");
        form.setSubsection("challenge,invalid");
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registerMedia("shorts", form, ""));
        form.setSubsection("challenge,");
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registerMedia("shorts", form, ""));
        form.setSubsection("");
        form.setYoutubeId("tt:999");
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.registerMedia("shorts", form, ""));
        assertThat(media.count()).isZero();
        verifyNoInteractions(youtube, oembed);
    }

    @Test
    void legacyProviderValueNeverChangesYoutubeIdentityOrStoredPlacement() {
        jdbc.update("""
                insert into media (youtube_id, provider, tab, media_title, media_dur, view_count,
                    sort_order, subsection, curated_external, admin_classified, version, published_on)
                values ('abcdefghijk', 'INSTAGRAM', 'shorts', '이전 제목', '2:15',
                    100, 4, 'challenge', false, true, 0, '2026-12-19')
                """);
        Artist artist = artist();
        jdbc.update("insert into media_artist (media_id, artist_id) select id, ? from media where youtube_id = ?",
                artist.getArtistId(), "abcdefghijk");
        em.clear();
        assertThat(media.findAllYoutubeIds()).containsExactly("abcdefghijk");
        assertThat(media.findByYoutubeIdIn(List.of("abcdefghijk"))).extracting(item -> item.getYoutubeId())
                .containsExactly("abcdefghijk");
        assertThat(media.findEmptyCast()).isEmpty();
        assertThat(service.listAll()).singleElement().satisfies(MediaSocialServiceTest::assertLegacyDto);
        assertThat(service.allByTab("shorts")).singleElement().satisfies(MediaSocialServiceTest::assertLegacyDto);
        assertLegacyDto(service.findOne(MediaTab.SHORTS, "abcdefghijk").orElseThrow());
        service.registerMedia("shorts", form(MediaProvider.TIKTOK), "");
        assertLegacyDto(service.catalogByYoutubeId(List.of("abcdefghijk")).get("abcdefghijk"));
        List<String> updates = new ArrayList<>();
        Statements.CAPTURED.set(updates);
        try {
            assertThat(service.updateDetails("abcdefghijk", null, "2026-12-19",
                    artist.getName(), null, "challenge", "고친 제목")).isTrue();
            em.flush();
        } finally {
            Statements.CAPTURED.remove();
        }
        assertThat(updates).singleElement().asString().contains("media_title").doesNotContain("provider");
        em.clear();
        var updated = media.findByYoutubeIdIgnoreCase("abcdefghijk").orElseThrow();
        assertThat(updated.getProvider()).isEqualTo(MediaProvider.INSTAGRAM);
        assertThat(updated.getPublishedOn()).isEqualTo(LocalDate.of(2026, 12, 19));
        assertThat(updated.getTab()).isEqualTo("shorts");
        assertThat(updated.getSubsection()).isEqualTo("challenge");
        assertThat(updated.getArtistNames()).isEqualTo(artist.getName());
        assertThat(updated.getMediaTitle()).isEqualTo("고친 제목");
        assertThat(service.assignTabs(List.of("abcdefghijk"), "mv", "challenge,teaser")).isTrue();
        assertThat(updated.getTab()).isEqualTo("mv");
        assertThat(updated.getSubsection()).isEqualTo("teaser");
        assertThat(updated.getArtistNames()).isEqualTo(artist.getName());
        verifyNoInteractions(youtube, oembed);
    }

    private static void assertLegacyDto(MediaDto video) {
        assertThat(video.isSocial()).isFalse();
        assertThat(video.getProvider()).isEqualTo(MediaProvider.YOUTUBE);
        assertThat(video.getProviderLabel()).isEqualTo("YouTube");
        assertThat(video.getViews()).isEqualTo(100L);
        assertThat(video.getVideoUrl()).isNull();
        assertThat(video.getCoverUrl()).isNull();
    }

    private static MediaDto form(MediaProvider provider) {
        String token = SocialMediaLinks.newToken();
        return MediaDto.builder().provider(provider).providerPostId(token)
                .sourceUrl(provider == MediaProvider.TIKTOK ? "https://www.tiktok.com/@test/video/123"
                        : "https://www.instagram.com/reel/Short_1/")
                .youtubeId(SocialMediaLinks.storageKey(provider, token))
                .videoUrl("/uploads/videos/media-social/2026-12-21/" + "a".repeat(32) + ".mp4")
                .coverUrl("/uploads/images/media-social/2026-12-21/" + "b".repeat(32) + ".jpg")
                .title("제목").addFirst(false).build();
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(propagation =
            org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void deletesOwnedFilesAfterCommitEvenIfOneRemovalFails() {
        MediaDto form = form(MediaProvider.TIKTOK);
        service.registerMedia("shorts", form, "");
        when(storage.deleteFile(form.getVideoUrl())).thenThrow(new IllegalStateException("저장소 오류"));
        assertThat(service.remove(form.getYoutubeId())).isTrue();
        assertThat(media.findByYoutubeIdIgnoreCase(form.getYoutubeId())).isEmpty();
        org.mockito.Mockito.verify(storage).deleteFile(form.getVideoUrl());
        org.mockito.Mockito.verify(storage).deleteFile(form.getCoverUrl());
    }

    @Test
    @org.springframework.transaction.annotation.Transactional(propagation =
            org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    void skipsDeletingSocialFilesOutsideTheUploadDirectories() {
        MediaDto form = form(MediaProvider.TIKTOK);
        service.registerMedia("shorts", form, "");
        var row = media.findByYoutubeIdIgnoreCase(form.getYoutubeId()).orElseThrow();
        row.setVideoUrl("/uploads/videos/archive/secret.mp4");
        row.setCoverUrl("/uploads/images/archive/secret.jpg");
        media.saveAndFlush(row);
        assertThat(service.remove(form.getYoutubeId())).isTrue();
        org.mockito.Mockito.verify(storage, org.mockito.Mockito.never()).deleteFile("/uploads/videos/archive/secret.mp4");
        org.mockito.Mockito.verify(storage, org.mockito.Mockito.never()).deleteFile("/uploads/images/archive/secret.jpg");
    }

    @Test
    void keepsLegacyOffShortsSocialRowsReadableAndDeletable() {
        jdbc.update("""
                insert into media (youtube_id, provider, provider_post_id, tab, media_title, media_dur, view_count,
                    sort_order, subsection, curated_external, admin_classified, version, published_on,
                    video_url, cover_url)
                values ('tt:aaaaaaaaaaaaaaaaaaaa', 'TIKTOK', 'aaaaaaaaaaaaaaaaaaaa', 'mv', '이전 틱톡', '0:20',
                    0, 1, 'teaser', false, true, 0, '2026-12-19',
                    '/uploads/videos/media-social/2026-12-21/aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa.mp4',
                    '/uploads/images/media-social/2026-12-21/bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb.jpg')
                """);
        em.clear();
        var stored = media.findByYoutubeIdIgnoreCase("tt:aaaaaaaaaaaaaaaaaaaa").orElseThrow();
        assertThat(stored.isSocial()).isTrue();
        assertThat(stored.getTab()).isEqualTo("mv");
        assertThat(service.findOne(MediaTab.MV, "tt:aaaaaaaaaaaaaaaaaaaa")).isPresent();
        assertStatus(HttpStatus.BAD_REQUEST, () -> service.updateDetails(
                "tt:aaaaaaaaaaaaaaaaaaaa", "설명", "2026-12-19", "", "mv", "teaser", "고친 제목"));
        assertThat(media.findByYoutubeIdIgnoreCase("tt:aaaaaaaaaaaaaaaaaaaa").orElseThrow().getTab()).isEqualTo("mv");
        assertThat(service.assignTabs(List.of("tt:aaaaaaaaaaaaaaaaaaaa"), "shorts", "challenge")).isFalse();
        assertThat(media.findByYoutubeIdIgnoreCase("tt:aaaaaaaaaaaaaaaaaaaa").orElseThrow().getTab()).isEqualTo("mv");
        assertThat(service.remove("tt:aaaaaaaaaaaaaaaaaaaa")).isTrue();
        assertThat(media.findByYoutubeIdIgnoreCase("tt:aaaaaaaaaaaaaaaaaaaa")).isEmpty();
    }

    @Test
    void permitsSameTitleForSeparateUploads() {
        service.registerMedia("shorts", form(MediaProvider.TIKTOK), "");
        service.registerMedia("shorts", form(MediaProvider.TIKTOK), "");
        assertThat(media.count()).isEqualTo(2);
    }

    @Test
    void savesYoutubeUnitsIndependentlyAndDistinguishesAnOmittedEditFromAnEmptyEdit() {
        long visible = unitId(true);
        long hidden = unitId(false);
        var artist = artist();
        String id = "unitVideo01";
        var form = MediaDto.builder().youtubeId(id).title("영상").duration("3:15").views(30L)
                .publishedOn("2026-12-20").subsection("teaser").unitIds(Set.of(visible, hidden, Long.MAX_VALUE)).build();
        service.registerMedia("mv", form, artist.getName());
        em.flush();
        em.clear();

        assertThat(service.findOneForCastEdit(id).orElseThrow().getUnitIds()).containsExactlyInAnyOrder(visible, hidden);
        assertThat(service.updateDetails(id, null, form.getPublishedOn(), artist.getName(), "mv", "teaser")).isTrue();
        assertThat(service.findOne(MediaTab.MV, id).orElseThrow().getUnitIds()).containsExactlyInAnyOrder(visible, hidden);
        assertThat(service.updateDetails(id, null, form.getPublishedOn(), artist.getName(), "mv", "teaser",
                null, null, null, Set.of(hidden, Long.MAX_VALUE))).isTrue();
        em.flush();
        em.clear();
        cache.evict();
        var dto = service.detach(List.of(service.catalogByYoutubeId(List.of(id)).get(id))).get(0);
        assertThat(dto.getUnitIds()).containsExactly(hidden);
        assertThat(dto.getTab()).isEqualTo("mv");
        assertThat(dto.getSubsection()).isEqualTo("teaser");
        assertThat(dto.getArtistNames()).isEqualTo(artist.getName());

        assertThat(service.updateDetails(id, null, form.getPublishedOn(), artist.getName(), "mv", "teaser",
                null, null, null, Set.of())).isTrue();
        em.flush();
        em.clear();
        assertThat(service.findOneForCastEdit(id).orElseThrow().getUnitIds()).isEmpty();
    }

    @Test
    void allByTabIncludesSavedUnitIdsForCustomTabsAndDetailReturnsSortedIds() {
        long second = unitId(true);
        long first = unitId(false);
        long low = Math.min(first, second);
        long high = Math.max(first, second);
        String id = "customTab01";
        var saved = com.example.triplesweb.entity.Media.builder()
                .youtubeId(id).tab("custom_stage").mediaTitle("커스텀 탭 영상").mediaDur("2:10")
                .adminClassified(true).publishedOn(LocalDate.of(2026, 12, 20))
                .unitIds(new java.util.LinkedHashSet<>(List.of(high, low))).build();
        media.saveAndFlush(saved);
        em.clear();
        cache.evict();

        assertThat(service.allByTab("custom_stage")).singleElement().satisfies(dto -> {
            assertThat(dto.getYoutubeId()).isEqualTo(id);
            assertThat(dto.getUnitIds()).containsExactly(low, high);
        });
        assertThat(service.findOne(MediaTab.MV, id).orElseThrow().getUnitIds()).containsExactly(low, high);
    }

    private long unitId(boolean visible) {
        Unit unit = new Unit();
        unit.setUnitName(visible ? "공개 유닛" : "숨김 유닛");
        unit.setFormationDate("2026-12-20");
        unit.setVisible(visible);
        em.persist(unit);
        return unit.getUnitId();
    }

    private Artist artist() {
        return artist("코토네", "Kotone");
    }

    private Artist artist(String name, String engName) {
        Artist artist = new Artist();
        artist.setName(name);
        artist.setEngName(engName);
        artist.setNationality("KR");
        artist.setBirthDate("2000-01-01");
        artist.setBirthPlace("Seoul");
        artist.setRevealDate("2022-01-01");
        artist.setDormEntryDate("2022-01-02");
        artist.setColor("#ffde00");
        em.persist(artist);
        em.flush();
        return artist;
    }

    private static void assertStatus(HttpStatus status, Runnable call) {
        assertThatExceptionOfType(ResponseStatusException.class).isThrownBy(call::run)
                .satisfies(ex -> assertThat(ex.getStatusCode()).isEqualTo(status));
    }
}
