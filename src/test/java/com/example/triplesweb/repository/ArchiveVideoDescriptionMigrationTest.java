package com.example.triplesweb.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ArchiveVideoDescriptionMigrationTest {
    @Test
    void movesMissingVideoDescriptionsAndClearsOnlyVideoTitles() throws Exception {
        var source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("""
                CREATE TABLE archive (
                    id BIGINT PRIMARY KEY,
                    media_type VARCHAR(20),
                    title VARCHAR(255) NOT NULL,
                    description TEXT
                )
                """);
        jdbc.update("""
                INSERT INTO archive VALUES
                    (1, 'VIDEO', '기존 영상 제목', NULL),
                    (2, 'VIDEO', '빈 설명인 영상', ''),
                    (3, 'VIDEO', '공백 설명인 영상', '   '),
                    (4, 'VIDEO', '다른 영상 제목', '직접 쓴 설명'),
                    (5, 'VIDEO', '', NULL),
                    (6, 'VIDEO', '   ', ''),
                    (8, 'IMAGE', '사진 제목', NULL),
                    (9, 'IMAGE', '두 번째 사진 제목', ''),
                    (10, 'OTHER', '기타 자료 제목', NULL)
                """);

        Flyway.configure().dataSource(source).baselineOnMigrate(true).baselineVersion("202612081339")
                .target("202612081340").locations("classpath:db/migration").load().migrate();

        var descriptions = jdbc.queryForList("SELECT description FROM archive ORDER BY id", String.class);
        assertThat(descriptions).containsExactly(
                "기존 영상 제목", "빈 설명인 영상", "공백 설명인 영상", "직접 쓴 설명",
                null, "", null, "", null);
        var titles = jdbc.queryForList("SELECT title FROM archive ORDER BY id", String.class);
        assertThat(titles).containsExactly("", "", "", "", "", "", "사진 제목", "두 번째 사진 제목", "기타 자료 제목");

        try (var connection = source.getConnection()) {
            ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/V202612081340__backfill_archive_video_descriptions.sql"));
        }
        assertThat(jdbc.queryForList("SELECT description FROM archive ORDER BY id", String.class))
                .containsExactlyElementsOf(descriptions);
        assertThat(jdbc.queryForList("SELECT title FROM archive ORDER BY id", String.class))
                .containsExactlyElementsOf(titles);

        // 새 앱이 title 열을 생략하고 INSERT 하거나 NULL 을 넣어도 실패하지 않아야 한다.
        jdbc.update("INSERT INTO archive (id, media_type, description) VALUES (11, 'VIDEO', '제목 없는 새 영상')");
        jdbc.update("INSERT INTO archive (id, media_type, title, description) VALUES (12, 'IMAGE', NULL, '새 사진')");
        assertThat(jdbc.queryForObject("SELECT title FROM archive WHERE id = 11", String.class)).isEqualTo("");
        assertThat(jdbc.queryForObject("SELECT title FROM archive WHERE id = 12", String.class)).isNull();
    }
}
