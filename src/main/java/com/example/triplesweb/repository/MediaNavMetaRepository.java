package com.example.triplesweb.repository;

import com.example.triplesweb.entity.MediaNavMeta;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;

public interface MediaNavMetaRepository extends JpaRepository<MediaNavMeta, Integer> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select m from MediaNavMeta m where m.id = :id")
    Optional<MediaNavMeta> lockForDeletion(@Param("id") int id);
}
