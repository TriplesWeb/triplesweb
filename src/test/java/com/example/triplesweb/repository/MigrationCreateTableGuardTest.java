package com.example.triplesweb.repository;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 로컬 앱이 공유 DB에 ddl-auto=update로 표를 먼저 만들면 운영 Flyway의 CREATE TABLE이 1050으로 실패해
 * 배포가 멈춘다(2026-12-20 youtube_quota_state). 새 마이그레이션은 표가 이미 있어도 통과해야 한다.
 */
class MigrationCreateTableGuardTest {
    /** 이 버전부터의 새 마이그레이션에 적용한다. 이미 배포된 이전 파일은 바꾸지 않는다. */
    private static final long GUARDED_FROM = 202612201200L;
    private static final Pattern VERSION = Pattern.compile("^V(\\d+)__.*\\.sql$");
    private static final Pattern CREATE_TABLE = Pattern.compile("(?i)\\bCREATE\\s+TABLE\\s+(?!IF\\s+NOT\\s+EXISTS)");

    @Test
    void newMigrationsCreateTablesOnlyWhenTheyAreMissing() throws IOException {
        List<String> offenders;
        try (Stream<Path> files = Files.list(Path.of("src/main/resources/db/migration"))) {
            offenders = files.filter(path -> guarded(path.getFileName().toString()))
                    .filter(MigrationCreateTableGuardTest::createsWithoutGuard)
                    .map(path -> path.getFileName().toString()).sorted().toList();
        }
        assertThat(offenders)
                .as("V%d 이후 마이그레이션의 CREATE TABLE은 IF NOT EXISTS여야 한다", GUARDED_FROM)
                .isEmpty();
    }

    @Test
    void quotaStateMigrationSucceedsWhenTheTableWasAlreadyCreatedByHibernate() {
        var source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(source);
        // ddl-auto=update가 엔티티(YoutubeQuotaState)로 만드는 표 모양: 기본값 없음.
        jdbc.execute("""
                CREATE TABLE youtube_quota_state (
                    quota_day DATE NOT NULL, search_list_units BIGINT NOT NULL, videos_list_units BIGINT NOT NULL,
                    channels_list_units BIGINT NOT NULL, playlist_items_list_units BIGINT NOT NULL,
                    other_units BIGINT NOT NULL, live_view_units BIGINT NOT NULL, search_slices_done INT NOT NULL,
                    last_slice_at DATETIME(6), paused_until DATETIME(6), updated_at DATETIME(6) NOT NULL,
                    PRIMARY KEY (quota_day))
                """);
        jdbc.update("INSERT INTO youtube_quota_state VALUES (DATE '2026-12-20', 7, 0, 0, 0, 0, 0, 1, NULL, NULL, "
                + "TIMESTAMP '2026-12-20 00:00:00')");

        migrate(source);
        migrate(source);

        assertThat(jdbc.queryForObject("SELECT search_list_units FROM youtube_quota_state", Long.class)).isEqualTo(7L);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM youtube_quota_state", Integer.class)).isEqualTo(1);
    }

    @Test
    void quotaStateMigrationCreatesTheTableOnAFreshDatabaseAndCanRunAgain() {
        var source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(source);

        migrate(source);
        migrate(source);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM youtube_quota_state", Integer.class)).isZero();
    }

    @Test
    void mediaUnitMigrationLeavesExistingRowsAndCascadesOnMediaDeletion() {
        var source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        JdbcTemplate jdbc = new JdbcTemplate(source);
        jdbc.execute("CREATE TABLE media (id BIGINT PRIMARY KEY, tab VARCHAR(32))");
        jdbc.update("INSERT INTO media VALUES (1, 'mv')");
        var migration = new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/V202612281200__media_unit.sql"));
        migration.execute(source);
        migration.execute(source);
        assertThat(jdbc.queryForObject("SELECT tab FROM media WHERE id = 1", String.class)).isEqualTo("mv");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM media_unit", Long.class)).isZero();
        jdbc.update("INSERT INTO media_unit VALUES (1, 7)");
        jdbc.update("DELETE FROM media WHERE id = 1");
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM media_unit", Long.class)).isZero();
    }

    private static void migrate(DriverManagerDataSource source) {
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/V202612201200__youtube_quota_state.sql")).execute(source);
    }

    private static boolean guarded(String name) {
        Matcher matcher = VERSION.matcher(name);
        return matcher.matches() && Long.parseLong(matcher.group(1)) >= GUARDED_FROM;
    }

    private static boolean createsWithoutGuard(Path path) {
        try {
            String sql = Files.readString(path, StandardCharsets.UTF_8);
            return CREATE_TABLE.matcher(sql).find();
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }
}
