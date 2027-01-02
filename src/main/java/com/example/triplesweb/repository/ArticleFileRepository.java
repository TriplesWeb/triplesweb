package com.example.triplesweb.repository;

import com.example.triplesweb.entity.ArticleFile;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ArticleFileRepository extends JpaRepository<ArticleFile, Long> {
    boolean existsByFileUrlContainingIgnoreCaseOrFileSavedNameContainingIgnoreCase(String url, String savedName);
}
