package com.example.triplesweb.repository;

import com.example.triplesweb.entity.MediaRemoval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Set;

public interface MediaRemovalRepository extends JpaRepository<MediaRemoval, String> {
    @Query("select r.youtubeId from MediaRemoval r")
    Set<String> findRemovedYoutubeIds();
}
