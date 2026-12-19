package com.example.triplesweb.repository;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.media.MediaProvider;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MediaRepository extends JpaRepository<Media, Long> {

    Page<Media> findByTabOrderBySortOrderAscIdAsc(String tab, Pageable pageable);

    List<Media> findByTabOrderBySortOrderAscIdAsc(String tab);

    List<Media> findDistinctByArtists_ArtistIdOrderBySortOrderAscIdAsc(Long artistId);
    List<Media> findDistinctByArtists_ArtistIdOrderBySortOrderAscIdAsc(Long artistId, Pageable pageable);

    @EntityGraph(attributePaths = "artists")
    @Query("select distinct m from Media m order by m.sortOrder asc, m.id asc")
    List<Media> findAllWithArtists();

    /**
     * 목록 화면에 쓰는 열만 읽는다. 유튜브에서 받아 둔 긴 설명은 빼서 카탈로그를 빨리 연다.
     * 아티스트가 여러 명이면 같은 영상이 여러 줄로 나온다.
     */
    @Query("""
            select m.id, m.youtubeId, m.tab, m.mediaTitle, m.mediaDur, m.viewCount,
                   m.publishedOn, m.channelId, m.subsection, a.name, m.adminClassified,
                   m.provider, m.providerPostId, m.sourceUrl
            from Media m left join m.artists a
            order by m.sortOrder asc, m.id asc
            """)
    List<Object[]> findCatalogRows();

    /** 관리자가 저장한 설명만. 앞에 폭 없는 공백이 붙어 있다. */
    @Query("select m.youtubeId, m.description, m.id from Media m where m.description like concat(:mark, '%')")
    List<Object[]> findAdminDescriptions(@Param("mark") String mark);

    @EntityGraph(attributePaths = "artists")
    @Query("select distinct m from Media m where m.tab = :tab order by m.sortOrder asc, m.id asc")
    List<Media> findAllWithArtistsByTab(@Param("tab") String tab);

    @EntityGraph(attributePaths = "artists")
    @Query("select distinct m from Media m where m.tab in :tabs order by m.sortOrder asc, m.id asc")
    List<Media> findAllWithArtistsByTabs(@Param("tabs") Collection<String> tabs);

    @Query("select m.youtubeId from Media m where m.youtubeId is not null order by m.id asc")
    List<String> findAllYoutubeIds();

    List<Media> findByYoutubeIdIn(Collection<String> youtubeIds);

    @EntityGraph(attributePaths = "artists")
    @Query("select m from Media m where m.youtubeId in :ids")
    List<Media> findCastBackfillRows(@Param("ids") Collection<String> ids);

    long countByTab(String tab);

    Optional<Media> findByTabAndYoutubeIdIgnoreCase(String tab, String youtubeId);

    Optional<Media> findByYoutubeIdIgnoreCase(String youtubeId);

    Optional<Media> findByProviderAndProviderPostId(MediaProvider provider, String providerPostId);

    @EntityGraph(attributePaths = "artists")
    List<Media> findByIdInAndProviderNot(Collection<Long> ids, MediaProvider provider);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from Media m where m.id = :id")
    Optional<Media> findReviewRowForUpdate(@Param("id") long id);

    void deleteByTabAndYoutubeIdIgnoreCase(String tab, String youtubeId);

    @Query("select coalesce(min(m.sortOrder), 0) from Media m where m.tab = :tab")
    long minSortOrder(@Param("tab") String tab);

    @Query("select coalesce(max(m.sortOrder), 0) from Media m where m.tab = :tab")
    long maxSortOrder(@Param("tab") String tab);

    /** 탭을 지울 때 그 영상을 전체 목록에만 남긴다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Media m set m.tab = :pool, m.subsection = null, m.version = m.version + 1 where m.tab = :tab")
    int moveTabToPool(@Param("tab") String tab, @Param("pool") String pool);

    /** 속탭을 지울 때 영상은 상위 탭에 두고 속탭만 비운다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Media m set m.subsection = '', m.version = m.version + 1 where m.tab = :tab and m.subsection = :sub")
    int clearSubsection(@Param("tab") String tab, @Param("sub") String sub);
}
