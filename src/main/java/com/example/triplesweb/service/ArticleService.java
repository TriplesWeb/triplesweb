
package com.example.triplesweb.service;

import com.example.triplesweb.entity.Article;

import java.util.List;
import java.util.function.Consumer;

/**
 * 게시글({@link Article}) 생성·조회·삭제 및 카테고리별 목록 계약.
 * 첨부 포함 조회를 제공한다.
 */
public interface ArticleService {
    Article create(Article article);
    Article update(Article article);
    /**
     * 게시글의 제목과 본문만 수정한다. 기존 첨부 행은 그대로 둔다.
     */
    Article update(Long id, String title, String content);
    Article update(Long id, String title, String content, Consumer<Article> inTransaction);
    Article show(Long id);
    List<Article> findRecentByCategory(String category, int limit);
    List<Article> searchByCategory(String category, String type, String keyword, int limit);
    List<Article> searchLatestByCategory(String category, String keyword, int limit);
    List<Article> searchTitlesByTokens(String category, String keyword, int limit);
    List<Article> findCategoryBatchBefore(String category, String type, String keyword, long beforeId, int size);
    Article delete(Long id);

    Article showWithFiles(Long id);

    boolean removeMedia(Long id, String category, String src);
}
