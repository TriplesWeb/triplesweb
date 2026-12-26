package com.example.triplesweb.repository;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.media.MediaProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MediaRepository extends JpaRepository<Media, Long> {
    interface YoutubeCastCandidate {
        String getYoutubeId();
        String getMediaTitle();
        String getDescription();
        String getChannelId();
        String getTab();
        LocalDate getPublishedOn();
    }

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
                   m.provider, m.providerPostId, m.sourceUrl, m.videoUrl, m.coverUrl
            from Media m left join m.artists a
            order by m.sortOrder asc, m.id asc
            """)
    List<Object[]> findCatalogRows();

    boolean existsByTabAndProviderPostIdIsNotNull(String tab);

    @Query("select distinct m.subsection from Media m where m.tab = :tab and m.providerPostId is not null")
    List<String> findSocialSubsections(@Param("tab") String tab);

    /** 관리자가 저장한 설명만. 앞에 폭 없는 공백이 붙어 있다. */
    @Query("select m.youtubeId, m.description from Media m where m.description like concat(:mark, '%')")
    List<Object[]> findAdminDescriptions(@Param("mark") String mark);

    @EntityGraph(attributePaths = "artists")
    @Query("select distinct m from Media m where m.tab = :tab order by m.sortOrder asc, m.id asc")
    List<Media> findAllWithArtistsByTab(@Param("tab") String tab);

    @EntityGraph(attributePaths = "artists")
    @Query("select distinct m from Media m where m.tab in :tabs order by m.sortOrder asc, m.id asc")
    List<Media> findAllWithArtistsByTabs(@Param("tabs") Collection<String> tabs);

    @Query("select m.youtubeId from Media m where m.providerPostId is null order by m.id asc")
    List<String> findAllYoutubeIds();

    @Query("""
            select m from Media m where m.providerPostId is null and m.artists is empty
              and not exists (select r from MediaRemoval r where r.youtubeId = lower(m.youtubeId))
            order by m.publishedOn desc, m.id desc
            """)
    List<Media> findEmptyCast();

    @Query("""
            select m.youtubeId as youtubeId, m.mediaTitle as mediaTitle, m.description as description,
                   m.channelId as channelId, m.tab as tab, m.publishedOn as publishedOn
            from Media m where m.providerPostId is null
              and not exists (select r from MediaRemoval r where r.youtubeId = lower(m.youtubeId))
            """)
    List<YoutubeCastCandidate> findYoutubeCastCandidates();


    @Query("""
            select m from Media m where m.providerPostId is null and m.youtubeId in :ids and m.artists is empty
              and not exists (select r from MediaRemoval r where r.youtubeId = lower(m.youtubeId))
            """)
    List<Media> findEmptyCastByIds(@Param("ids") Collection<String> ids);

    Optional<Media> findByProviderAndProviderPostId(MediaProvider provider, String providerPostId);

    @Query("select m from Media m where m.providerPostId is null and m.youtubeId in :ids")
    List<Media> findByYoutubeIdIn(@Param("ids") Collection<String> youtubeIds);

    /** 복수 속탭은 호출부에서 펼친다. 같은 조합에서 가장 최근 공개일만 필요하다. */
    @Query("select m.tab, m.subsection, max(m.publishedOn) from Media m where m.publishedOn is not null group by m.tab, m.subsection")
    List<Object[]> latestPublications();

    long countByTab(String tab);

    Optional<Media> findByTabAndYoutubeIdIgnoreCase(String tab, String youtubeId);

    Optional<Media> findByYoutubeIdIgnoreCase(String youtubeId);

    void deleteByTabAndYoutubeIdIgnoreCase(String tab, String youtubeId);

    @Query("select coalesce(min(m.sortOrder), 0) from Media m where m.tab = :tab")
    long minSortOrder(@Param("tab") String tab);

    @Query("select coalesce(max(m.sortOrder), 0) from Media m where m.tab = :tab")
    long maxSortOrder(@Param("tab") String tab);

    @Query("select distinct m.subsection from Media m where m.tab = :tab")
    List<String> findDistinctSubsections(@Param("tab") String tab);

    /** 관리자 탐색 항목 삭제로 영향을 받는 영상의 위치와 잠금 버전만 바꾼다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Media m set m.tab = :nextTab, m.subsection = :nextSub, m.version = m.version + 1
            where m.tab = :tab and m.subsection = :sub
            """)
    int relocate(@Param("tab") String tab, @Param("sub") String sub,
                 @Param("nextTab") String nextTab, @Param("nextSub") String nextSub);

    /** 하위 탭이 null인 행만 옮긴다. null 파라미터 비교는 DB마다 타입 추론이 달라 쿼리를 나눈다. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Media m set m.tab = :nextTab, m.subsection = :nextSub, m.version = m.version + 1
            where m.tab = :tab and m.subsection is null
            """)
    int relocateNullSubsection(@Param("tab") String tab,
                               @Param("nextTab") String nextTab, @Param("nextSub") String nextSub);
}
