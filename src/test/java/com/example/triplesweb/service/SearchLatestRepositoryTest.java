package com.example.triplesweb.service;

import com.example.triplesweb.entity.Archive;
import com.example.triplesweb.entity.Article;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.entity.SavedMeta;
import com.example.triplesweb.repository.ArchiveRepository;
import com.example.triplesweb.repository.ArticleRepository;
import com.example.triplesweb.util.ArchiveSort;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@ActiveProfiles("test")
class SearchLatestRepositoryTest {
    @Autowired ArchiveRepository archives;
    @Autowired ArticleRepository articles;
    @Autowired EntityManager entityManager;

    @Test
    void archiveSearchUsesDateBeforeLimitAndPlacesMissingDatesLast() {
        archives.save(archive("WAV newest", MediaType.IMAGE, LocalDate.of(2026, 5, 1)));
        archives.save(archive("wav middle", MediaType.IMAGE, LocalDate.of(2026, 3, 1)));
        archives.save(archive("wav oldest", MediaType.IMAGE, LocalDate.of(2025, 1, 1)));
        archives.save(archive("wav missing", MediaType.IMAGE, null));
        archives.save(archive("wav wrong type", MediaType.VIDEO, LocalDate.of(2028, 1, 1)));
        archives.save(archive("other", MediaType.IMAGE, LocalDate.of(2029, 1, 1)));
        archives.save(archive("literal w%v", MediaType.IMAGE, LocalDate.of(2029, 1, 1)));
        ArchiveService service = new ArchiveService(archives, mock(FileStorageService.class),
                new com.fasterxml.jackson.databind.ObjectMapper(), entityManager);

        assertThat(service.searchLatestByType(MediaType.IMAGE, "WaV", 2))
                .extracting(Archive::getTitle).containsExactly("WAV newest", "wav middle");
        assertThat(service.searchLatestByType(MediaType.IMAGE, "wav", 8))
                .extracting(Archive::getTitle).containsExactly("WAV newest", "wav middle", "wav oldest", "wav missing");
        assertThat(service.searchLatestByType(MediaType.IMAGE, "w%v", 8))
                .extracting(Archive::getTitle).containsExactly("literal w%v");
    }

    @Test
    void videoSearchMatchesOnlyDescription() {
        Archive video = archive("", MediaType.VIDEO, LocalDate.of(2026, 10, 2));
        video.setDescription("WAV practice");
        archives.save(video);
        archives.save(archive("WAV legacy", MediaType.VIDEO, LocalDate.of(2026, 10, 1)));
        Archive photo = archive("", MediaType.IMAGE, LocalDate.of(2026, 10, 3));
        photo.setDescription("WAV photo");
        archives.save(photo);

        ArchiveService service = new ArchiveService(archives, mock(FileStorageService.class),
                new com.fasterxml.jackson.databind.ObjectMapper(), entityManager);
        assertThat(service.searchLatestByType(MediaType.VIDEO, "wav", 8))
                .extracting(Archive::getId).containsExactly(video.getId());
        assertThat(service.pageByType(MediaType.VIDEO, 0, 8, "legacy", List.of(), null, null,
                null, false, false, ArchiveSort.NEWEST).getContent()).isEmpty();
        assertThat(service.pageByType(MediaType.VIDEO, 0, 8, "practice", List.of(), null, null,
                null, false, false, ArchiveSort.NEWEST).getContent()).extracting(Archive::getId).containsExactly(video.getId());
        assertThat(service.searchLatestByType(MediaType.IMAGE, "wav", 8)).isEmpty();
    }

    @Test
    void videoSortUsesOnlyDescription() {
        Archive newer = archive("", MediaType.VIDEO, LocalDate.of(2026, 10, 2));
        newer.setDescription("Zebra");
        Archive older = archive("Zulu", MediaType.VIDEO, LocalDate.of(2026, 10, 1));
        archives.saveAll(List.of(newer, older));
        ArchiveService service = new ArchiveService(archives, mock(FileStorageService.class),
                new com.fasterxml.jackson.databind.ObjectMapper(), entityManager);

        assertThat(service.pageByType(MediaType.VIDEO, 0, 8, null, List.of(), null, null,
                null, false, false, ArchiveSort.TITLE).getContent())
                .extracting(Archive::getId).containsExactly(older.getId(), newer.getId());
    }

    @Test
    void articleSearchUsesDateBeforeLimitAndPlacesMissingDatesLast() {
        articles.save(article("WAV newest", "trade", LocalDateTime.of(2026, 5, 1, 1, 0)));
        articles.save(article("wav middle", "trade", LocalDateTime.of(2026, 3, 1, 1, 0)));
        articles.save(article("wav oldest", "trade", LocalDateTime.of(2025, 1, 1, 1, 0)));
        Article missing = articles.save(article("wav missing", "trade", LocalDateTime.of(2024, 1, 1, 1, 0)));
        articles.save(article("wav other category", "sell", LocalDateTime.of(2028, 1, 1, 1, 0)));
        articles.save(article("literal w%v", "trade", LocalDateTime.of(2028, 1, 1, 1, 0)));
        entityManager.flush();
        entityManager.createNativeQuery("update article set formatted_created_at = null where id = :id")
                .setParameter("id", missing.getId()).executeUpdate();
        entityManager.clear();
        ArticleService service = new ArticleServiceImpl(articles, mock(ArticleFileService.class));

        assertThat(service.searchLatestByCategory("TRADE", "WaV", 2))
                .extracting(Article::getTitle).containsExactly("WAV newest", "wav middle");
        assertThat(service.searchLatestByCategory("trade", "wav", 8))
                .extracting(Article::getTitle).containsExactly("WAV newest", "wav middle", "wav oldest", "wav missing");
        assertThat(service.searchLatestByCategory("trade", "w%v", 8))
                .extracting(Article::getTitle).containsExactly("literal w%v");
    }

    private static Archive archive(String title, MediaType type, LocalDate registeredOn) {
        SavedMeta file = new SavedMeta("original", "saved", "/uploads/example", 1L, "image", type);
        Archive archive = new Archive(title, file);
        archive.setRegisteredOn(registeredOn);
        return archive;
    }

    private static Article article(String title, String category, LocalDateTime createdAt) {
        Article article = new Article();
        article.setDisplayId(1L);
        article.setTitle(title);
        article.setCategory(category);
        article.setUserId("test");
        article.setContent("test");
        article.setFormattedCreatedAt(createdAt);
        return article;
    }
}
