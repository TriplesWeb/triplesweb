package com.example.triplesweb.repository;

import com.example.triplesweb.entity.MediaNavSubsection;
import com.example.triplesweb.entity.MediaNavSubsectionId;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MediaNavSubsectionRepository extends JpaRepository<MediaNavSubsection, MediaNavSubsectionId> {
    List<MediaNavSubsection> findByIdTabKeyOrderBySortOrderAsc(String tabKey);

    void deleteByIdTabKey(String tabKey);
}
