package com.example.triplesweb.repository;

import com.example.triplesweb.entity.MediaNavTab;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MediaNavTabRepository extends JpaRepository<MediaNavTab, String> {
    List<MediaNavTab> findAllByOrderBySortOrderAsc();
}
