package com.example.triplesweb.service;

import com.example.triplesweb.entity.Article;
import com.example.triplesweb.repository.ArticleRepository;
import com.example.triplesweb.util.SearchQuery;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ConcurrentHashMap;

/**
 * {@link ArticleService} 구현체. 게시글 CRUD와 카테고리별 최신 조회를 수행한다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class ArticleServiceImpl implements ArticleService {

    private static final long SEARCH_CACHE_TTL_MS = 60_000L;
    private static final int SEARCH_CACHE_MAX_ENTRIES = 256;

    private final ArticleRepository articleRepository;
    private final ArticleFileService articleFileService;
    private final ConcurrentHashMap<String, CachedSearch> searchCache = new ConcurrentHashMap<>();
    @PersistenceContext
    private EntityManager entityManager;

    private record CachedSearch(List<Article> items, long expiresAt) {}

    private void invalidateSearchCache() {
        searchCache.clear();
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                searchCache.clear();
            }
        });
    }

    @Override
    public Article create(Article article) {
        Long maxDisplayId = articleRepository.findMaxDisplayIdByCategory(article.getCategory());
        long nextDisplayId = (maxDisplayId == null) ? 1L : maxDisplayId + 1;
        article.setDisplayId(nextDisplayId);
        Article saved = articleRepository.save(article);
        invalidateSearchCache();
        return saved;
    }

    @Override
    public Article update(Article article) {
        if (article == null || article.getId() == null) {
            throw new IllegalArgumentException("수정할 게시글이 없습니다.");
        }
        Article saved = articleRepository.save(article);
        invalidateSearchCache();
        return saved;
    }

    @Override
    public Article updateWithFiles(Long id, String title, String content,
                                   List<MultipartFile> multipartFiles,
                                   List<String> uploadedFiles,
                                   List<Long> deletedFileIds) throws IOException {
        Article article = articleRepository.findByIdWithFiles(id)
                .orElseThrow(() -> new IllegalArgumentException("수정할 게시글이 없습니다."));
        article.setTitle(title);
        article.setContent(content);
        articleFileService.unlinkFiles(article, deletedFileIds);
        if (multipartFiles != null) {
            for (MultipartFile mf : multipartFiles) {
                if (mf != null && !mf.isEmpty()) {
                    articleFileService.uploadFile(mf, article);
                }
            }
        }
        articleFileService.attachUploadedFiles(uploadedFiles, article);
        articleFileService.extractAndSaveFilesFromContent(article);
        Article saved = articleRepository.save(article);
        invalidateSearchCache();
        return saved;
    }

    @Override
    @Transactional(readOnly = true)
    public Article showWithFiles(Long id) {
        return articleRepository.findByIdWithFiles(id).orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public Article show(Long id) {
        return articleRepository.findById(id).orElse(null);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Article> findRecentByCategory(String category, int limit) {
        return articleRepository.findByCategoryIgnoreCaseOrderByIdDesc(category, PageRequest.of(0, limit));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Article> searchByCategory(String category, String type, String keyword, int limit) {
        int safeLimit = Math.min(100, Math.max(1, limit));
        var pageable = PageRequest.of(0, safeLimit);
        if (keyword == null || keyword.isBlank()) return findRecentByCategory(category, safeLimit);
        String query = keyword.trim();
        String mode = type == null ? "title" : type.toLowerCase(Locale.ROOT);
        String cacheKey = (category == null ? "" : category.toLowerCase(Locale.ROOT))
                + "|" + mode + "|" + query.toLowerCase(Locale.ROOT) + "|" + safeLimit;
        long now = System.currentTimeMillis();
        CachedSearch cached = searchCache.get(cacheKey);
        if (cached != null && now < cached.expiresAt()) {
            return cached.items();
        }
        List<Article> loaded = List.copyOf(switch (mode) {
            case "content" -> articleRepository.findByCategoryIgnoreCaseAndContentContainingIgnoreCaseOrderByIdDesc(category, query, pageable);
            case "writer", "userid", "author" -> articleRepository.findByCategoryIgnoreCaseAndUserIdContainingIgnoreCaseOrderByIdDesc(category, query, pageable);
            default -> articleRepository.findByCategoryIgnoreCaseAndTitleContainingIgnoreCaseOrderByIdDesc(category, query, pageable);
        });
        if (searchCache.size() >= SEARCH_CACHE_MAX_ENTRIES) {
            searchCache.entrySet().removeIf(e -> now >= e.getValue().expiresAt());
            if (searchCache.size() >= SEARCH_CACHE_MAX_ENTRIES) searchCache.clear();
        }
        searchCache.put(cacheKey, new CachedSearch(loaded, now + SEARCH_CACHE_TTL_MS));
        return loaded;
    }

    @Override
    @Transactional(readOnly = true)
    public List<Article> searchTitlesByTokens(String category, String keyword, int limit) {
        if (category == null || category.isBlank() || keyword == null || keyword.isBlank() || limit <= 0) {
            return List.of();
        }
        SearchQuery search = SearchQuery.of(keyword);
        if (search.raw().isEmpty()) return List.of();
        var clauses = new ArrayList<String>();
        if (search.usableTokens()) {
            for (int i = 0; i < search.tokens().size(); i++) {
                clauses.add("lower(a.title) like :token" + i + " escape :escape");
            }
        }
        var parts = new ArrayList<String>();
        parts.add("locate(lower(:phrase), lower(a.title)) > 0");
        if (!clauses.isEmpty()) parts.add("(" + String.join(" and ", clauses) + ")");
        if (search.tokens().isEmpty() || search.reduced()) parts.add("locate(lower(:raw), lower(a.title)) > 0");
        var query = entityManager.createQuery("""
                select a from Article a
                where lower(trim(a.category)) = lower(trim(:category)) and (
                """ + String.join(" or ", parts) + """
                ) order by a.id desc
                """, Article.class);
        query.setParameter("category", category.trim()).setParameter("phrase", keyword.strip());
        if (!clauses.isEmpty()) query.setParameter("escape", '\\');
        if (search.tokens().isEmpty() || search.reduced()) query.setParameter("raw", search.raw());
        for (int i = 0; i < search.tokens().size() && search.usableTokens(); i++) {
            query.setParameter("token" + i, SearchQuery.likePattern(search.tokens().get(i)));
        }
        return query.setMaxResults(Math.min(limit, 100)).getResultList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Article> searchLatestByCategory(String category, String keyword, int limit) {
        if (category == null || category.isBlank() || keyword == null || keyword.isBlank() || limit <= 0) return List.of();
        return articleRepository.searchLatestByCategory(category.trim(), keyword.trim(), PageRequest.of(0, Math.min(limit, 100)));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Article> findCategoryBatchBefore(String category, String type, String keyword, long beforeId, int size) {
        var page = PageRequest.of(0, Math.min(100, Math.max(1, size)));
        if (keyword == null || keyword.isBlank())
            return articleRepository.findByCategoryIgnoreCaseAndIdLessThanOrderByIdDesc(category, beforeId, page);
        String query = keyword.trim();
        return switch (type == null ? "title" : type.toLowerCase(java.util.Locale.ROOT)) {
            case "content" -> articleRepository.findByCategoryIgnoreCaseAndContentContainingIgnoreCaseAndIdLessThanOrderByIdDesc(category, query, beforeId, page);
            case "writer", "userid", "author" -> articleRepository.findByCategoryIgnoreCaseAndUserIdContainingIgnoreCaseAndIdLessThanOrderByIdDesc(category, query, beforeId, page);
            default -> articleRepository.findByCategoryIgnoreCaseAndTitleContainingIgnoreCaseAndIdLessThanOrderByIdDesc(category, query, beforeId, page);
        };
    }

    @Override
    public Article delete(Long id) {
        return articleRepository.findById(id)
                .map(a -> {
                    articleRepository.delete(a);
                    invalidateSearchCache();
                    return a;
                })
                .orElse(null);
    }
}
