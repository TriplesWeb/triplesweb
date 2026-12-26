package com.example.triplesweb.repository;

import com.example.triplesweb.entity.ObjektCatalog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

public interface ObjektCatalogRepository extends JpaRepository<ObjektCatalog, Long> {
    List<ObjektCatalog> findByArtistIgnoreCaseOrderByNumberValueAsc(String artist);

    @Query("""
            select c from ObjektCatalog c where lower(c.artist) = 'triples'
            and lower(trim(c.season)) = lower(:season)
            and lower(trim(c.collectionNo)) = lower(:number)
            """)
    List<ObjektCatalog> findTripleSGroup(String season, String number);

    @Modifying
    @Transactional
    @Query("""
            update ObjektCatalog c set c.backImage = :image
            where c.id = :id and lower(c.artist) = 'triples'
            and coalesce(trim(c.backImage), '') = ''
            and coalesce(trim(c.originalBackImage), '') = ''
            """)
    int fillMissingBackImage(long id, String image);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update ObjektCatalog c set c.backImage = :backImage
            where c.collectionId = :collectionId and lower(c.artist) = 'triples'
                and coalesce(trim(c.backImage), '') = ''
            """)
    int fillMissingBackImageByCollectionId(@Param("collectionId") String collectionId,
                                           @Param("backImage") String backImage);

    void deleteByArtistIgnoreCase(String artist);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from ObjektCatalog c where c.artist is not null and lower(c.artist) <> lower(:keep)")
    int deleteWhereArtistIsNot(@Param("keep") String keep);
}
