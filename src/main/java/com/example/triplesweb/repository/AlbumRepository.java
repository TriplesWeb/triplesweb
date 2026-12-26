package com.example.triplesweb.repository;

import com.example.triplesweb.dto.AlbumListCard;
import com.example.triplesweb.entity.Album;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Collection;
import java.util.Optional;

/**
 * 앨범({@link Album}) JPA 저장소.
 * {@link #findByAlbumName(String)}으로 앨범명 단건 조회를 제공한다.
 */
public interface AlbumRepository extends JpaRepository<Album, Long> {
    Optional<Album> findByAlbumName(String albumName);

    @EntityGraph(attributePaths = {"unit", "tracks", "section"})
    @Query("select a from Album a where a.albumId = :id")
    Optional<Album> findByIdWithTracks(@Param("id") long id);

    List<Album> findByUnit_UnitId(Long unitId);

    List<Album> findByUnit_UnitIdInOrderByReleaseDateAscAlbumIdAsc(Collection<Long> unitIds);

    /**
     * 목록 페이지용 경량 카드. albumInfo(LONGTEXT)를 제외하고 unit·section을 join한다.
     */
    @Query("""
            select new com.example.triplesweb.dto.AlbumListCard(
                a.albumId, a.albumName, a.albumImage, a.releaseDate, a.albumFormat,
                u.unitName, s.sectionId)
            from Album a
            left join a.unit u
            left join a.section s
            order by a.releaseDate desc, a.albumId desc
            """)
    List<AlbumListCard> findAllListCards();

    /**
     * 홈 히어로용: 지정 구분(한·일 등) 앨범을 발매일 내림차순으로 가져온다.
     */
    @Query("""
            select a from Album a
            join fetch a.section s
            where s.name in :sectionNames
            order by a.releaseDate desc, a.albumId desc
            """)
    List<Album> findForHomeHero(@Param("sectionNames") Collection<String> sectionNames);

    /**
     * 멤버 프로필 OST용: 섹션명이 OST인 앨범과 참여 멤버를 한 번에 로드한다.
     * 24인 완전체({@code FULL_24})는 제외한다.
     */
    @Query("""
            select distinct a from Album a
            left join fetch a.artists
            join a.section s
            where lower(s.name) = lower(:sectionName)
              and a.albumType <> com.example.triplesweb.entity.AlbumType.FULL_24
            """)
    List<Album> findOstAlbumsWithArtists(@Param("sectionName") String sectionName);

    @Query("""
            select a.musicVideoYoutubeId as youtubeId, a.albumId as albumId, a.albumName as albumName
            from Album a
            where a.musicVideoYoutubeId in :ids
            """)
    List<AlbumVideoRef> findAlbumLinksByMusicVideos(@Param("ids") Collection<String> ids);

    @Query("""
            select t.youtubeVideoId as youtubeId, t.album.albumId as albumId, t.album.albumName as albumName
            from Track t
            where t.youtubeVideoId in :ids
            """)
    List<AlbumVideoRef> findAlbumLinksByTracks(@Param("ids") Collection<String> ids);

    @Query("""
            select a.albumId as albumId, a.albumName as albumName, a.releaseDate as releaseDate,
                   a.albumImage as albumImage, t.title as trackTitle
            from Album a left join a.tracks t
            order by a.releaseDate, a.albumId, t.trackNum, t.trackId
            """)
    List<SearchTrack> findSearchTracks();

    interface SearchTrack {
        Long getAlbumId();
        String getAlbumName();
        String getReleaseDate();
        String getTrackTitle();
        String getAlbumImage();
    }

    interface AlbumVideoRef {
        String getYoutubeId();
        Long getAlbumId();
        String getAlbumName();
    }
}
