package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;

import static org.assertj.core.api.Assertions.assertThat;

class MediaNavMigrationRetryTest {
    @Test
    void partialNavTablesCanBeMigratedAgain() throws Exception {
        try (Connection connection = DriverManager.getConnection(
                "jdbc:h2:mem:media_nav_retry;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "")) {
            execute(connection, "CREATE TABLE media_nav_meta (id INT NOT NULL PRIMARY KEY, ready BOOLEAN NOT NULL)");
            execute(connection, "INSERT INTO media_nav_meta (id, ready) VALUES (1, TRUE)");
            execute(connection, """
                    CREATE TABLE media_nav_tab (
                        tab_key VARCHAR(32) NOT NULL PRIMARY KEY,
                        label VARCHAR(80) NOT NULL,
                        sort_order INT NOT NULL,
                        sub_param VARCHAR(32) NULL,
                        span_class VARCHAR(80) NULL,
                        group_label VARCHAR(80) NULL)
                    """);
            execute(connection, "INSERT INTO media_nav_tab (tab_key, label, sort_order) VALUES ('mv', 'MV', 1)");

            run(connection, "db/migration/V202612071200__media_nav.sql");
            run(connection, "db/migration/V202612071200__media_nav.sql");
            run(connection, "db/migration/V202612072130__classify_media_subsections.sql");
            run(connection, "db/migration/V202612072130__classify_media_subsections.sql");

            assertThat(count(connection, "media_nav_meta")).isEqualTo(1);
            assertThat(count(connection, "media_nav_tab")).isEqualTo(9);
            assertThat(count(connection, "media_nav_subsection")).isEqualTo(28);
            assertThat(label(connection, "mv")).isEqualTo("MV");
            assertThat(classified(connection, 1)).isFalse();
        }
    }

    @Test
    void metaColumnWithoutDefaultStillAcceptsTheSeedRow() throws Exception {
        try (Connection connection = DriverManager.getConnection(
                "jdbc:h2:mem:media_nav_no_default;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1", "sa", "")) {
            execute(connection, """
                    CREATE TABLE media_nav_meta (
                        id INT NOT NULL PRIMARY KEY,
                        ready BOOLEAN NOT NULL,
                        subsections_classified BOOLEAN NOT NULL)
                    """);
            execute(connection, """
                    CREATE TABLE media_nav_tab (
                        tab_key VARCHAR(32) NOT NULL PRIMARY KEY,
                        label VARCHAR(80) NOT NULL,
                        sort_order INT NOT NULL,
                        sub_param VARCHAR(32) NULL,
                        span_class VARCHAR(80) NULL,
                        group_label VARCHAR(80) NULL)
                    """);
            execute(connection, """
                    CREATE TABLE media_nav_subsection (
                        tab_key VARCHAR(32) NOT NULL,
                        sub_key VARCHAR(32) NOT NULL,
                        label VARCHAR(80) NOT NULL,
                        sort_order INT NOT NULL,
                        PRIMARY KEY (tab_key, sub_key))
                    """);

            run(connection, "db/migration/V202612071200__media_nav.sql");

            assertThat(count(connection, "media_nav_meta")).isEqualTo(1);
            assertThat(classified(connection, 1)).isFalse();
            assertThat(count(connection, "media_nav_tab")).isEqualTo(9);
        }
    }

    private static void run(Connection connection, String resource) throws Exception {
        String sql = new String(MediaNavMigrationRetryTest.class.getClassLoader()
                .getResourceAsStream(resource).readAllBytes(), StandardCharsets.UTF_8);
        for (String statement : sql.split(";")) {
            String trimmed = statement.trim();
            if (!trimmed.isEmpty()) execute(connection, trimmed);
        }
    }

    private static void execute(Connection connection, String sql) throws Exception {
        try (Statement statement = connection.createStatement()) {
            statement.execute(sql);
        }
    }

    private static int count(Connection connection, String table) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery("SELECT COUNT(*) FROM " + table)) {
            rows.next();
            return rows.getInt(1);
        }
    }

    private static boolean classified(Connection connection, int id) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "SELECT subsections_classified FROM media_nav_meta WHERE id = " + id)) {
            rows.next();
            return rows.getBoolean(1);
        }
    }

    private static String label(Connection connection, String tabKey) throws Exception {
        try (Statement statement = connection.createStatement();
             ResultSet rows = statement.executeQuery(
                     "SELECT label FROM media_nav_tab WHERE tab_key = '" + tabKey + "'")) {
            rows.next();
            return rows.getString(1);
        }
    }
}
