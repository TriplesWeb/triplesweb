package com.example.triplesweb.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import static org.assertj.core.api.Assertions.assertThat;

class ObjektSerialResolverTest {

    private JdbcTemplate jdbc;
    private ObjektSerialResolver resolver;

    @BeforeEach
    void setup() {
        var ds = new DriverManagerDataSource(
                "jdbc:h2:mem:serial_resolver_" + System.nanoTime() + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        jdbc = new JdbcTemplate(ds);
        jdbc.execute("CREATE TABLE objekt_observed_token (token_id VARCHAR(78) PRIMARY KEY, collection_slug VARCHAR(200), collection_id VARCHAR(200), artist VARCHAR(40), reported_serial BIGINT, confirmed_serial BIGINT)");
        jdbc.execute("CREATE TABLE objekt_mint_event (chain_id VARCHAR(40), contract VARCHAR(42), token_id VARCHAR(78), event_kind VARCHAR(8), slug VARCHAR(200), block_number BIGINT, log_index INT, tx_hash VARCHAR(66), PRIMARY KEY (chain_id, contract, block_number, log_index))");
        jdbc.execute("CREATE TABLE objekt_catalog (slug VARCHAR(200) PRIMARY KEY, collection_id VARCHAR(120), member VARCHAR(200), season VARCHAR(80), objekt_class VARCHAR(80), collection_no VARCHAR(40), artist VARCHAR(80), front_image VARCHAR(500), thumbnail_image VARCHAR(500), on_offline VARCHAR(40))");
        resolver = new ObjektSerialResolver(jdbc);
    }

    @Test
    void preservesConfirmedSerialAnchorWhenObservedTokenHasNullSlug() {
        String slug = "divine02-kotone-103z";
        jdbc.update("INSERT INTO objekt_catalog VALUES (?, 'Divine02 Kotone 103Z', 'Kotone', 'Divine02', 'First', '103Z', 'triples', '', '', 'online')", slug);
        // Token 100 has collection_slug = NULL in objekt_observed_token, but has confirmed_serial = 15
        jdbc.update("INSERT INTO objekt_observed_token VALUES ('100', NULL, NULL, 'tripleS', NULL, 15)");
        jdbc.update("INSERT INTO objekt_mint_event VALUES ('8453', '0xfff1b07ea8439d571c35dd36e942c66e3f63f56c', '100', 'mint', ?, 100, 1, '0x100')", slug);
        jdbc.update("INSERT INTO objekt_mint_event VALUES ('8453', '0xfff1b07ea8439d571c35dd36e942c66e3f63f56c', '101', 'mint', ?, 101, 1, '0x101')", slug);

        var estimates = resolver.estimatesForSlug(slug);
        assertThat(estimates.get(100L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(15, false));
        assertThat(estimates.get(101L)).isEqualTo(new ObjektSerialEstimator.SerialEstimate(16, true));
        assertThat(resolver.findBySlugAndSerial(slug, 15))
                .contains(new ObjektSerialResolver.ResolvedToken(100L, 15, false));
    }
}
