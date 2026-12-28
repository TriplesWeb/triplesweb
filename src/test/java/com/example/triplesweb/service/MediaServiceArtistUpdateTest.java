package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.media.LocalMediaCatalog;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRemovalRepository;
import com.example.triplesweb.repository.MediaRepository;
import com.example.triplesweb.repository.UnitRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MediaServiceArtistUpdateTest {
    private MediaRepository mediaRepository;
    private ArtistRepository artistRepository;
    private MediaService media;

    @BeforeEach
    void setUp() {
        mediaRepository = mock(MediaRepository.class);
        artistRepository = mock(ArtistRepository.class);
        media = new MediaService(mediaRepository, artistRepository, null, null, null, new MediaCatalogCache());
    }

    @Test
    void removingASavedMemberDropsOnlyThatMember() {
        Artist chaeyeon = artist(4L, "김채연");
        Artist kaede = artist(9L, "카에데");
        Set<Artist> cast = new LinkedHashSet<>();
        cast.add(chaeyeon);
        cast.add(kaede);
        Media row = new Media();
        row.setYoutubeId("aaaaaaaaaaa");
        row.setArtists(cast);
        when(mediaRepository.findByYoutubeIdIgnoreCase("aaaaaaaaaaa")).thenReturn(Optional.of(row));
        when(artistRepository.findByName("김채연")).thenReturn(Optional.of(chaeyeon));

        assertThat(media.updateDetails("aaaaaaaaaaa", "", "", "김채연", "fancam", null)).isTrue();

        assertThat(row.getArtists()).containsExactly(chaeyeon);
        assertThat(row.getArtists()).isSameAs(cast);
    }

    @Test
    void clearingEveryMemberRemovesTheSavedCast() {
        Artist chaeyeon = artist(4L, "김채연");
        Set<Artist> cast = new LinkedHashSet<>();
        cast.add(chaeyeon);
        Media row = new Media();
        row.setYoutubeId("aaaaaaaaaaa");
        row.setArtists(cast);
        when(mediaRepository.findByYoutubeIdIgnoreCase("aaaaaaaaaaa")).thenReturn(Optional.of(row));

        assertThat(media.updateDetails("aaaaaaaaaaa", "", "", "", "fancam", null)).isTrue();

        assertThat(row.getArtists()).isEmpty();
        assertThat(row.getArtists()).isSameAs(cast);
    }

    @Test
    void blankSubsectionIsStoredAsTheWholeTab() {
        Media row = new Media();
        row.setYoutubeId("aaaaaaaaaaa");
        row.setSubsection("hayeon");
        when(mediaRepository.findByYoutubeIdIgnoreCase("aaaaaaaaaaa")).thenReturn(Optional.of(row));

        assertThat(media.updateDetails("aaaaaaaaaaa", "", "", "", "external", "")).isTrue();
        assertThat(row.getSubsection()).isEmpty();

        assertThat(media.updateDetails("aaaaaaaaaaa", "", "", "", "external", "guest,chaeyeon")).isTrue();
        assertThat(row.getSubsection()).isEqualTo("guest,chaeyeon");
        assertThat(media.updateDetails("aaaaaaaaaaa", "", "", "", "external", "nope,guest")).isTrue();
        assertThat(row.getSubsection()).isEqualTo("guest");

        assertThat(media.updateDetails("aaaaaaaaaaa", "", "", "", "external", null)).isTrue();
        assertThat(row.getSubsection()).isNull();
    }

    @Test
    void updatesExistingShortsWithoutRecheckingTheOriginalForGroupTags() {
        String youtubeId = "aaaaaaaaaaa";
        Media existing = Media.builder().youtubeId(youtubeId).tab("shorts").channelId("external")
                .mediaTitle("기존 영상").description("기존 설명").build();
        when(mediaRepository.findByYoutubeIdIgnoreCase(youtubeId)).thenReturn(Optional.of(existing));

        assertThat(media.updateDetails(youtubeId, "수정 설명", null, "", "shorts", null)).isTrue();

        assertThat(existing.getTab()).isEqualTo("shorts");
        assertThat(existing.getChannelId()).isEqualTo("external");
        assertThat(existing.getDescription()).endsWith("수정 설명");
    }

    @Test
    void editChangesTitleOnlyWhenProvided() {
        var stored = Media.builder().youtubeId("WK2zXhyFK3E").tab("behind")
                .mediaTitle("https://youtu.be/WK2zXhyFK3E").artists(new LinkedHashSet<>()).build();
        when(mediaRepository.findByYoutubeIdIgnoreCase("WK2zXhyFK3E")).thenReturn(Optional.of(stored));
        assertThat(media.updateDetails("WK2zXhyFK3E", "", "", "", "behind", null)).isTrue();
        assertThat(stored.getMediaTitle()).isEqualTo("https://youtu.be/WK2zXhyFK3E");
        assertThat(media.updateDetails("WK2zXhyFK3E", "", "", "", "behind", null, "비하인드")).isTrue();
        assertThat(stored.getMediaTitle()).isEqualTo("비하인드");
    }

    @Test
    void registersManuallyEnteredShortsWithoutGroupTags() {
        String youtubeId = "bbbbbbbbbbb";
        ReflectionTestUtils.setField(media, "removals", mock(MediaRemovalRepository.class));
        var form = MediaDto.builder().youtubeId(youtubeId).title("직접 등록한 영상").description("직접 입력한 설명")
                .duration("0:30").publishedOn("2026-12-10").views(50L).build();

        media.registerMedia("shorts", form, "");

        verify(mediaRepository).save(argThat(row -> row.getYoutubeId().equals(youtubeId)
                && row.getTab().equals("shorts") && row.isAdminClassified()
                && row.getMediaTitle().equals("직접 등록한 영상") && row.getDescription().endsWith("직접 입력한 설명")));
    }

    @Test
    void findOneExposesOnlyAdminDescriptionAndBlocksHiddenOrRemovedVideos() {
        LocalMediaCatalog catalog = mock(LocalMediaCatalog.class);
        MediaRemovalRepository removals = mock(MediaRemovalRepository.class);
        MediaService service = new MediaService(mediaRepository, artistRepository, null, null, catalog, new MediaCatalogCache());
        ReflectionTestUtils.setField(service, "removals", removals);

        Media rawYoutube = Media.builder().youtubeId("rawdesc0001").tab("mv").mediaTitle("원본 설명 영상")
                .description("비공개 유튜브 원본 설명").build();
        when(mediaRepository.findByTabAndYoutubeIdIgnoreCase("mv", "rawdesc0001")).thenReturn(Optional.of(rawYoutube));
        assertThat(service.findOne(MediaTab.MV, "rawdesc0001")).get()
                .extracting(MediaDto::getDescription).isEqualTo("");

        Media adminNote = Media.builder().youtubeId("admdesc0001").tab("mv").mediaTitle("공개 설명 영상")
                .description("\u200b관리자가 적은 공개 설명").build();
        when(mediaRepository.findByTabAndYoutubeIdIgnoreCase("mv", "admdesc0001")).thenReturn(Optional.of(adminNote));
        assertThat(service.findOne(MediaTab.MV, "admdesc0001")).get()
                .extracting(MediaDto::getDescription).isEqualTo("관리자가 적은 공개 설명");

        when(catalog.isHidden("hidden00001")).thenReturn(true);
        assertThat(service.findOne(MediaTab.MV, "hidden00001")).isEmpty();

        Media removedRow = Media.builder().youtubeId("removed0001").tab("mv").mediaTitle("삭제 이력 영상").build();
        when(removals.existsById("removed0001")).thenReturn(true);
        when(mediaRepository.findByTabAndYoutubeIdIgnoreCase("mv", "removed0001")).thenReturn(Optional.of(removedRow));
        assertThat(service.findOne(MediaTab.MV, "removed0001")).isEmpty();
    }

    @Test
    void updatingOnlyUnitsLeavesTheSavedArtistCollectionUntouched() {
        Artist chaeyeon = artist(4L, "김채연");
        UnitRepository units = mock(UnitRepository.class);
        ReflectionTestUtils.setField(media, "unitRepository", units);
        Unit unit = new Unit();
        unit.setUnitId(7L);
        when(units.findAllById(Set.of(7L))).thenReturn(java.util.List.of(unit));
        var mutations = new java.util.concurrent.atomic.AtomicInteger();
        Set<Artist> cast = new LinkedHashSet<>(Set.of(chaeyeon)) {
            @Override
            public void clear() {
                mutations.incrementAndGet();
                super.clear();
            }

            @Override
            public boolean addAll(java.util.Collection<? extends Artist> values) {
                mutations.incrementAndGet();
                return super.addAll(values);
            }
        };
        Media row = Media.builder().youtubeId("unitonly001").tab("mv").mediaTitle("영상")
                .artists(cast).unitIds(new LinkedHashSet<>()).build();
        when(mediaRepository.findByYoutubeIdIgnoreCase("unitonly001")).thenReturn(Optional.of(row));
        when(artistRepository.findByName("김채연")).thenReturn(Optional.of(chaeyeon));
        mutations.set(0);

        assertThat(media.updateDetails("unitonly001", null, null, "김채연", "mv", null,
                null, null, null, Set.of(7L))).isTrue();

        assertThat(mutations.get()).isZero();
        assertThat(row.getArtists()).containsExactly(chaeyeon);
        assertThat(row.getUnitIds()).containsExactly(7L);
    }

    private static Artist artist(long id, String name) {
        Artist artist = new Artist();
        artist.setArtistId(id);
        artist.setName(name);
        return artist;
    }
}
