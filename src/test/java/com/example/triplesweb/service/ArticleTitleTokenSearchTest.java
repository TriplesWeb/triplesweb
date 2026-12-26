package com.example.triplesweb.service;

import com.example.triplesweb.entity.Article;
import com.example.triplesweb.repository.ArticleRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@ActiveProfiles("test")
@Import(ArticleServiceImpl.class)
class ArticleTitleTokenSearchTest {
    @Autowired ArticleRepository articles;
    @Autowired ArticleService service;
    @MockitoBean ArticleFileService files;

    @Test
    void titleSearchRequiresEveryTokenAndKeepsLiteralWildcards() {
        articles.save(article("카에데 포카 교환", "trade"));
        articles.save(article("카에데 앨범", "trade"));
        articles.save(article("포카만", "trade"));
        articles.save(article("### 한정", "trade"));
        articles.flush();

        assertThat(service.searchTitlesByTokens("trade", "카에데 포카", 8))
                .extracting(Article::getTitle).containsExactly("카에데 포카 교환");
        assertThat(service.searchTitlesByTokens("trade", "###", 8))
                .extracting(Article::getTitle).containsExactly("### 한정");
        assertThat(service.searchTitlesByTokens("trade", "카에데 포카", 8))
                .extracting(Article::getTitle).doesNotContain("카에데 앨범", "포카만");
    }

    private static Article article(String title, String category) {
        Article article = new Article();
        article.setTitle(title);
        article.setCategory(category);
        article.setContent("본문");
        article.setUserId("tester");
        article.setDisplayId(1L);
        return article;
    }
}
