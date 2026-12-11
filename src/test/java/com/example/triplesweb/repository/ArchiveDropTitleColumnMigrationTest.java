package com.example.triplesweb.repository;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ArchiveDropTitleColumnMigrationTest {
    @Test
    void dropsTitleColumnAndIsIdempotentWithoutTouchingDescriptions() throws Exception {
        var source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        var jdbc = new JdbcTemplate(source);
        jdbc.execute("""
                CREATE TABLE archive (
                    id BIGINT PRIMARY KEY,
                    media_type VARCHAR(20),
                    title VARCHAR(255) NULL DEFAULT '',
                    description TEXT
                )
                """);
        jdbc.update("""
                INSERT INTO archive VALUES
                    (1, 'VIDEO', '', '기존 영상 설명'),
                    (2, 'IMAGE', '사진 제목', '사진 설명')
                """);

        Flyway.configure().dataSource(source).baselineOnMigrate(true).baselineVersion("202612081529")
                .target("202612081530").locations("classpath:db/migration").load().migrate();

        var columns = jdbc.queryForList(
                "SELECT LOWER(column_name) FROM information_schema.columns WHERE LOWER(table_name) = 'archive'",
                String.class);
        assertThat(columns).contains("id", "media_type", "description").doesNotContain("title");
        assertThat(jdbc.queryForList("SELECT description FROM archive ORDER BY id", String.class))
                .containsExactly("기존 영상 설명", "사진 설명");

        try (var connection = source.getConnection()) {
            ScriptUtils.executeSqlScript(connection,
                    new ClassPathResource("db/migration/V202612081530__drop_archive_title_column.sql"));
        }
        assertThat(jdbc.queryForList("SELECT description FROM archive ORDER BY id", String.class))
                .containsExactly("기존 영상 설명", "사진 설명");
    }
}
