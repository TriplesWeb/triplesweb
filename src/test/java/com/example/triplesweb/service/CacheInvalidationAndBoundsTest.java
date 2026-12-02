package com.example.triplesweb.service;

import com.example.triplesweb.entity.Album;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.repository.AlbumRepository;
import com.example.triplesweb.repository.AlbumSectionRepository;
import com.example.triplesweb.repository.ArchiveRepository;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.SiteContentRepository;
import com.example.triplesweb.repository.UnitRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CacheInvalidationAndBoundsTest {

    @AfterEach
    void cleanupSync() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void artistAndUnitAdminUpdatesInvalidateMediaGroupCastAfterCommit() {
        ArtistRepository artistRepo = mock(ArtistRepository.class);
        UnitRepository unitRepo = mock(UnitRepository.class);
        UnitService unitService = mock(UnitService.class);
        SiteContentRepository siteContentRepo = mock(SiteContentRepository.class);
        FileStorageService storage = mock(FileStorageService.class);
        MediaCatalogCache mediaCatalogCache = mock(MediaCatalogCache.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<ArtistSnapshotService> snapshotProvider = mock(ObjectProvider.class);
        MediaGroupCast cast = mock(MediaGroupCast.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<MediaGroupCast> castProvider = mock(ObjectProvider.class);
        when(castProvider.getIfAvailable()).thenReturn(cast);

        Artist artist = new Artist();
        artist.setArtistId(1L);
        artist.setName("윤서연");
        artist.setEngName("SeoYeon");
        artist.setNationality("대한민국");
        artist.setBirthDate("2003-08-06");
        artist.setRevealDate("2022-05-01");
        artist.setDormEntryDate("2022-05-01");
        when(artistRepo.findByIdWithAffiliatedUnits(1L)).thenReturn(Optional.of(artist));
        when(artistRepo.save(any(Artist.class))).thenAnswer(inv -> inv.getArgument(0));
        when(unitService.checkboxEditableUnitIds()).thenReturn(java.util.Set.of());

        ArtistAdminService artistAdmin = new ArtistAdminService(
                artistRepo, unitRepo, unitService, siteContentRepo, storage,
                mediaCatalogCache, snapshotProvider, castProvider);

        artistAdmin.updateArtist(1L, "윤서연", "SeoYeon", "대한민국", "2003-08-06",
                "", "", "", "", "2022-05-01", "2022-05-01",
                "#a78bfa", "", "", List.of(), null, false, null, false);

        verify(cast).invalidateAfterCommit();

        // UnitAdminService도 커밋 후 무효화를 호출한다.
        @SuppressWarnings("unchecked")
        ObjectProvider<UnitService> unitProvider = mock(ObjectProvider.class);
        when(unitProvider.getIfAvailable()).thenReturn(unitService);
        when(unitRepo.save(any(Unit.class))).thenAnswer(inv -> inv.getArgument(0));

        UnitAdminService unitAdmin = new UnitAdminService(unitRepo, artistRepo, storage, unitProvider, castProvider);
        unitAdmin.create("AAA", "AAA", "2022-10-28", "2022-10-28", true, null, List.of(), null, null);

        verify(cast, org.mockito.Mockito.times(2)).invalidateAfterCommit();
    }

    @Test
    void mediaGroupCastInvalidateAfterCommitClearsCacheAgainOnCommit() {
        ChemistryService chemistry = mock(ChemistryService.class);
        ChemistryGroupService chemistryGroup = mock(ChemistryGroupService.class);
        UnitService unitService = mock(UnitService.class);
        when(chemistry.findAll()).thenReturn(List.of());
        when(chemistryGroup.findAll()).thenReturn(List.of());
        AtomicInteger unitLoads = new AtomicInteger();
        when(unitService.listVisibleForArchive()).thenAnswer(inv -> {
            unitLoads.incrementAndGet();
            return List.of();
        });

        MediaGroupCast cast = new MediaGroupCast(chemistry, chemistryGroup, unitService);
        cast.membersMentioned("AAA", "");
        assertThat(unitLoads).hasValue(1);

        TransactionSynchronizationManager.initSynchronization();
        cast.invalidateAfterCommit();
        // 커밋 전 동시 읽기로 다시 채워졌더라도 커밋 후 다시 비워진다.
        cast.membersMentioned("AAA", "");
        assertThat(unitLoads).hasValue(2);

        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }
        cast.membersMentioned("AAA", "");
        assertThat(unitLoads).hasValue(3);
    }

    @Test
    void albumAdminInvalidatesAlbumListCacheAfterCommit() {
        AlbumRepository albumRepo = mock(AlbumRepository.class);
        AlbumSectionRepository sectionRepo = mock(AlbumSectionRepository.class);
        AtomicInteger loads = new AtomicInteger();
        when(albumRepo.findAll(any(Sort.class))).thenAnswer(inv -> {
            loads.incrementAndGet();
            return List.of();
        });
        AlbumService albumService = new AlbumService(albumRepo, sectionRepo);
        albumService.listAll();
        assertThat(loads).hasValue(1);

        UnitRepository unitRepo = mock(UnitRepository.class);
        ArtistRepository artistRepo = mock(ArtistRepository.class);
        FileStorageService storage = mock(FileStorageService.class);
        @SuppressWarnings("unchecked")
        ObjectProvider<UnitService> unitProvider = mock(ObjectProvider.class);
        AlbumAdminService albumAdmin = new AlbumAdminService(
                albumRepo, sectionRepo, unitRepo, artistRepo, storage,
                new ObjectMapper(), albumService, unitProvider);

        when(albumRepo.save(any(Album.class))).thenAnswer(inv -> inv.getArgument(0));

        TransactionSynchronizationManager.initSynchronization();
        albumAdmin.create("ASSEMBLE", "2024-05-08", "info", null, "CD", null, null, null, List.of(), null, null, null);
        // 커밋 전 동시 읽기로 다시 채워졌더라도 커밋 후 다시 비워진다.
        albumService.listAll();
        assertThat(loads).hasValue(2);

        for (TransactionSynchronization sync : TransactionSynchronizationManager.getSynchronizations()) {
            sync.afterCommit();
        }
        albumService.listAll();
        assertThat(loads).hasValue(3);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void archivePageCacheIsBoundedAtMaxEntries() {
        ArchiveRepository archiveRepo = mock(ArchiveRepository.class);
        when(archiveRepo.countGroupByMediaType()).thenReturn(List.<Object[]>of(new Object[]{MediaType.IMAGE, 5000L}));
        EntityManager em = mock(EntityManager.class);
        CriteriaBuilder cb = mock(CriteriaBuilder.class);
        CriteriaQuery cq = mock(CriteriaQuery.class);
        Root root = mock(Root.class);
        Path path = mock(Path.class);
        Predicate pred = mock(Predicate.class);
        TypedQuery query = mock(TypedQuery.class);

        when(em.getCriteriaBuilder()).thenReturn(cb);
        when(cb.createQuery(any(Class.class))).thenReturn(cq);
        when(cq.from(any(Class.class))).thenReturn(root);
        when(root.get(any(String.class))).thenReturn(path);
        when(path.get(any(String.class))).thenReturn(path);
        when(cb.equal(any(), any())).thenReturn(pred);
        when(cb.and(any(Predicate[].class))).thenReturn(pred);
        when(cb.conjunction()).thenReturn(pred);
        when(cb.coalesce(any(), any())).thenReturn(path);
        when(cb.desc(any())).thenReturn(mock(jakarta.persistence.criteria.Order.class));
        when(em.createQuery(cq)).thenReturn(query);
        when(query.setFirstResult(anyInt())).thenReturn(query);
        when(query.setMaxResults(anyInt())).thenReturn(query);
        when(query.getResultList()).thenReturn(List.of());

        ArchiveService service = new ArchiveService(archiveRepo, mock(FileStorageService.class), new ObjectMapper(), em);
        for (int p = 0; p < ArchiveService.PAGE_CACHE_MAX_ENTRIES + 20; p++) {
            service.pageByType(MediaType.IMAGE, p, 10, null);
        }

        Map<?, ?> pageCache = (Map<?, ?>) ReflectionTestUtils.getField(service, "pageCache");
        assertThat(pageCache).isNotNull();
        assertThat(pageCache.size()).isLessThanOrEqualTo(ArchiveService.PAGE_CACHE_MAX_ENTRIES);
    }
}
