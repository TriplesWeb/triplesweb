package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class BaseObjektMintCutoverMigrationTest {

    @Test
    void emptyDatabaseIsANoOp() {
        var source = database();
        var jdbc = new JdbcTemplate(source);

        runCutoverMigration(source);

        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_catalog", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_mint_event", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_mint_total", Long.class)).isZero();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_mint_cursor", Long.class)).isZero();
    }

    @Test
    void seededAbstractDatabaseBackfillsStage1IdempotentlyAndPreservesInvariants() {
        var source = database();
        var jdbc = new JdbcTemplate(source);

        jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES (?, ?, ?)",
                "2741", "0x99bb83ae9bb0c0a6be865cacf67760947f91cb70", 90224623L);
        jdbc.update("INSERT INTO objekt_catalog (collection_id, slug) VALUES (?, ?)",
                "Divine02 Nien 100Z", "divine02-nien-100z");
        jdbc.update("INSERT INTO objekt_mint_total (slug, baseline_count, new_mints) VALUES (?, ?, ?)",
                "divine02-nien-100z", 500L, 5L);
        for (int i = 0; i < 5; i++) {
            jdbc.update("""
                    INSERT INTO objekt_mint_event
                        (chain_id, contract, token_id, event_kind, slug, block_number, log_index, tx_hash)
                    VALUES ('2741', '0x99bb83ae9bb0c0a6be865cacf67760947f91cb70', ?, 'mint', 'divine02-nien-100z', ?, ?, ?)
                    """, String.valueOf(31000000 + i), 90000000L + i, 0, "0x" + "a".repeat(64));
        }

        runCutoverMigration(source);

        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM objekt_mint_event WHERE chain_id = '8453'", Long.class)).isEqualTo(688L);
        assertThat(jdbc.queryForObject(
                "SELECT next_block FROM objekt_mint_cursor WHERE chain_id = '8453'", Long.class)).isEqualTo(67366200L);
        assertThat(jdbc.queryForObject(
                "SELECT next_block FROM objekt_mint_cursor WHERE chain_id = '2741'", Long.class)).isEqualTo(90224623L);
        assertThat(jdbc.queryForObject(
                "SELECT baseline_count FROM objekt_mint_total WHERE slug = 'divine02-nien-100z'", Long.class))
                .isEqualTo(500L);
        assertThat(jdbc.queryForObject(
                "SELECT new_mints FROM objekt_mint_total WHERE slug = 'divine02-nien-100z'", Long.class))
                .isEqualTo(5L + 22L);
        assertThat(jdbc.queryForObject("SELECT SUM(new_mints) FROM objekt_mint_total", Long.class))
                .isEqualTo(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_mint_event WHERE event_kind = 'mint'", Long.class))
                .isEqualTo(5L + 688L);

        // Re-running the migration SQL must be 100% idempotent without double counting.
        runCutoverMigration(source);

        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM objekt_mint_event WHERE chain_id = '8453'", Long.class)).isEqualTo(688L);
        assertThat(jdbc.queryForObject("SELECT SUM(new_mints) FROM objekt_mint_total", Long.class))
                .isEqualTo(5L + 688L);
    }

    private static DriverManagerDataSource database() {
        var source = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/V29__upload_blob_and_objekt_catalog.sql"),
                new ClassPathResource("db/migration/V202611241200__objekt_chain_mints.sql")).execute(source);
        return source;
    }

    private static void runCutoverMigration(DriverManagerDataSource source) {
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/V202612090700__base_objekt_mint_cutover.sql")).execute(source);
    }
}
