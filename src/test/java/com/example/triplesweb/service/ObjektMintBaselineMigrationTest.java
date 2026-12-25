package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class ObjektMintBaselineMigrationTest {
    private static final ClassPathResource MIGRATION = new ClassPathResource(
            "db/migration/V202612260010__correct_objekt_mint_baselines.sql");
    private static final Pattern OLD_BASELINE = Pattern.compile("(?m)^    \\('([a-z0-9_-]+)', (\\d+)\\),?$");
    private static final Pattern NEW_BASELINE = Pattern.compile("(?m)^    WHEN '([a-z0-9_-]+)' THEN (\\d+)$");

    @Test
    void approvedDeltasOnlyRaiseMatchingRowsAndCanBeRunAgain() throws IOException {
        String sql = MIGRATION.getContentAsString(StandardCharsets.UTF_8);
        var oldBaselines = readBaselines(sql, OLD_BASELINE);
        var newBaselines = readBaselines(sql, NEW_BASELINE);
        assertThat(oldBaselines).hasSize(4258).containsOnlyKeys(newBaselines.keySet());
        assertThat(oldBaselines.entrySet()).allSatisfy(row ->
                assertThat(newBaselines.get(row.getKey())).isGreaterThan(row.getValue()));
        long totalIncrease = oldBaselines.entrySet().stream()
                .mapToLong(row -> newBaselines.get(row.getKey()) - row.getValue()).sum();
        assertThat(totalIncrease).isEqualTo(637_073);

        var source = database();
        var jdbc = new JdbcTemplate(source);
        var affectedSlugs = oldBaselines.keySet().iterator();
        String stale = affectedSlugs.next();
        String missing = affectedSlugs.next();
        long staleBaseline = newBaselines.get(stale) + 7;
        var expected = new LinkedHashMap<String, MintTotal>();
        var seed = new LinkedHashMap<String, MintTotal>();
        for (var row : oldBaselines.entrySet()) {
            String slug = row.getKey();
            if (slug.equals(missing)) continue;
            long newMints = seed.size() % 71;
            seed.put(slug, new MintTotal(slug.equals(stale) ? staleBaseline : row.getValue(), newMints));
            expected.put(slug, new MintTotal(slug.equals(stale) ? staleBaseline : newBaselines.get(slug), newMints));
        }
        seed.put("unrelated-objekt", new MintTotal(101, 29));
        expected.put("unrelated-objekt", seed.get("unrelated-objekt"));
        jdbc.batchUpdate("INSERT INTO objekt_mint_total (slug, baseline_count, new_mints) VALUES (?, ?, ?)",
                seed.entrySet(), 500, (statement, entry) -> {
                    statement.setString(1, entry.getKey());
                    statement.setLong(2, entry.getValue().baseline());
                    statement.setLong(3, entry.getValue().newMints());
                });

        new ResourceDatabasePopulator(MIGRATION).execute(source);
        assertThat(readTotals(jdbc)).containsExactlyInAnyOrderEntriesOf(expected);

        new ResourceDatabasePopulator(MIGRATION).execute(source);
        assertThat(readTotals(jdbc)).containsExactlyInAnyOrderEntriesOf(expected);
    }

    @Test
    void emptyDatabaseRemainsEmpty() {
        var source = database();
        new ResourceDatabasePopulator(MIGRATION).execute(source);
        assertThat(readTotals(new JdbcTemplate(source))).isEmpty();
    }

    private static Map<String, Long> readBaselines(String sql, Pattern pattern) {
        return pattern.matcher(sql).results().collect(Collectors.toMap(
                match -> match.group(1), match -> Long.parseLong(match.group(2))));
    }

    private static Map<String, MintTotal> readTotals(JdbcTemplate jdbc) {
        return jdbc.query("SELECT slug, baseline_count, new_mints FROM objekt_mint_total", rows -> {
            var result = new LinkedHashMap<String, MintTotal>();
            while (rows.next()) {
                result.put(rows.getString("slug"),
                        new MintTotal(rows.getLong("baseline_count"), rows.getLong("new_mints")));
            }
            return result;
        });
    }

    private static DriverManagerDataSource database() {
        var source = new DriverManagerDataSource(
                "jdbc:h2:mem:" + UUID.randomUUID() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/V202611241200__objekt_chain_mints.sql")).execute(source);
        return source;
    }

    private record MintTotal(long baseline, long newMints) {}
}
