package com.example.triplesweb.service;

import com.example.triplesweb.entity.ObjektCatalog;
import com.example.triplesweb.repository.ObjektCatalogRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@ActiveProfiles("test")
@Import(ObjektCatalogStore.class)
class ObjektCatalogStoreTest {
    @Autowired ObjektCatalogStore store;
    @Autowired ObjektCatalogRepository repository;

    @Test void retainOnlyDeletesArtistsOtherThanTriples() {
        repository.save(row("cream02-hayeon-367z", "Cream02 HaYeon 367Z", "triples"));
        repository.save(row("drop-heejin-101z", "Drop HeeJin 101Z", "artms"));
        repository.save(row("idntt-one-001z", "One IDNTT 001Z", "idntt"));
        store.retainOnly("triples");
        assertThat(repository.findAll()).extracting(ObjektCatalog::getArtist).containsExactly("triples");
        assertThat(store.load("triples")).extracting(ObjektCatalog::getCollectionId)
                .containsExactly("Cream02 HaYeon 367Z");
        assertThat(store.load("artms")).isEmpty();
    }

    @Test void onlyChainModeRemovesOtherArtistsAtStartup() {
        repository.save(row("triples", "Cream02 HaYeon 001Z", "triples"));
        repository.save(row("artms-keep-id", "Drop HeeJin 101Z", "artms"));
        var catalog = new ObjektService("http://localhost", 3000, store, null);

        catalog.loadStoredCatalog();
        assertThat(repository.findAll()).extracting(ObjektCatalog::getArtist)
                .containsExactlyInAnyOrder("triples", "artms");
        assertThat(catalog.findByKey("triples")).isNotNull();

        ReflectionTestUtils.setField(catalog, "chainMints", true);
        catalog.loadStoredCatalog();
        assertThat(repository.findAll()).extracting(ObjektCatalog::getCollectionId)
                .containsExactly("Cream02 HaYeon 001Z");
        assertThat(repository.findAll()).extracting(ObjektCatalog::getArtist).containsExactly("triples");
    }

    @Test void dailyEnrichmentFillsOnlyMissingBackImagesRegardlessOfExternalId() {
        ObjektCatalog chain = row("chain", "Chain collection", "triples");
        chain.setExternalId("chain");
        chain.setFrontImage("/chain-front.jpg");
        repository.save(chain);
        ObjektCatalog existing = row("existing", "Existing collection", "triples");
        existing.setExternalId("existing-external-id");
        existing.setBackImage("/existing.jpg");
        repository.save(existing);
        ObjektCatalog legacy = row("legacy", "Legacy collection", "tripleS");
        legacy.setExternalId("legacy-external-id");
        legacy.setBackImage("   ");
        repository.save(legacy);
        ObjektCatalog otherArtist = row("other-artist", "Other artist collection", "artms");
        otherArtist.setExternalId("other-artist-external-id");
        repository.save(otherArtist);

        var external = List.of(chain, existing, legacy, otherArtist).stream()
                .map(item -> {
                    ObjektCatalog update = row("external-" + item.getSlug(), item.getCollectionId(), "triples");
                    update.setBackImage("/from-catalog.jpg");
                    return update;
                }).toList();

        var catalog = new ObjektService("http://localhost", 3000, store, null);
        catalog.reloadStoredCatalog();
        catalog.enrichMissingBackImagesFromCatalog(external);
        assertThat(catalog.findByKey("chain")).containsEntry("backImage", "");

        ReflectionTestUtils.setField(catalog, "chainMints", true);
        catalog.enrichMissingBackImagesFromCatalog(external);
        assertThat(catalog.findByKey("chain")).containsEntry("backImage", "/from-catalog.jpg");
        assertThat(catalog.findByKey("chain")).containsEntry("frontImage", "/chain-front.jpg");
        assertThat(store.fillMissingBackImagesFromCatalog(external)).isZero();
        assertThat(repository.findAll()).filteredOn(item -> item.getSlug().equals("chain"))
                .extracting(ObjektCatalog::getBackImage).containsExactly("/from-catalog.jpg");
        assertThat(repository.findAll()).filteredOn(item -> item.getSlug().equals("existing"))
                .extracting(ObjektCatalog::getBackImage).containsExactly("/existing.jpg");
        assertThat(repository.findAll()).filteredOn(item -> item.getSlug().equals("legacy"))
                .extracting(ObjektCatalog::getBackImage).containsExactly("/from-catalog.jpg");
        assertThat(repository.findAll()).filteredOn(item -> item.getSlug().equals("other-artist"))
                .extracting(ObjektCatalog::getBackImage).containsExactly((String) null);
    }

    @Test void invalidExternalCardsDoNotPreventOtherBackImagesFromBeingFilled() throws Exception {
        for (String slug : List.of("long", "duplicate", "valid")) {
            ObjektCatalog stored = row(slug, slug, "triples");
            stored.setExternalId(slug);
            repository.save(stored);
        }
        byte[] response = """
                {"collections":[
                  {"backImage":"/missing-id.jpg"},
                  {"collectionId":"long","backImage":"https://example.test/%s"},
                  {"collectionId":"duplicate","backImage":"/first.jpg"},
                  {"collectionId":"duplicate","backImage":"/second.jpg"},
                  {"collectionId":"valid","backImage":"/valid.jpg"}
                ]}
                """.formatted("x".repeat(ObjektCatalog.BACK_IMAGE_MAX_LENGTH)).getBytes(StandardCharsets.UTF_8);
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/collections", exchange -> {
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            try (var body = exchange.getResponseBody()) {
                body.write(response);
            }
        });
        server.start();
        try {
            var catalog = new ObjektService("http://127.0.0.1:" + server.getAddress().getPort(), 3000, store, null);
            ReflectionTestUtils.setField(catalog, "chainMints", true);
            catalog.reloadStoredCatalog();
            catalog.enrichMissingBackImagesFromCatalog(catalog.fetchExternalCatalogForAudit());

            assertThat(catalog.findByKey("valid")).containsEntry("backImage", "/valid.jpg");
            assertThat(catalog.findByKey("long")).containsEntry("backImage", "");
            assertThat(catalog.findByKey("duplicate")).containsEntry("backImage", "");
        } finally {
            server.stop(0);
        }
    }

    @Test void pendingCollectionKeepsFirstTimestampUntilStoredCatalogContainsIt() {
        var catalog = new ObjektService("http://localhost", 3000, store, null);
        var first = row("cream02-hayeon-367z", "Cream02 HaYeon 367Z", "triples");
        first.setCreatedAt("2026-11-26T01:00:00Z");
        var later = row(first.getSlug(), "cream02  hayeon 367z ", "triples");
        later.setCreatedAt("2026-11-26T01:01:00Z");

        catalog.publishPendingCollections(List.of(first));
        catalog.publishPendingCollections(List.of());
        catalog.publishPendingCollections(List.of(later));
        assertThat(catalog.findCollections("triples")).hasSize(1);
        assertThat(catalog.findByKey(first.getSlug()))
                .containsEntry("mintPending", true).containsEntry("createdAt", first.getCreatedAt());

        later.setSlug("legacy-hayeon");
        repository.save(later);
        catalog.reloadStoredCatalog();
        catalog.publishPendingCollections(List.of(first));
        assertThat(catalog.findCollections("triples")).hasSize(1);
        assertThat(catalog.findStoredByKey(first.getCollectionId()))
                .containsEntry("slug", "legacy-hayeon").doesNotContainKey("mintPending");
    }

    private static ObjektCatalog row(String slug, String collectionId, String artist) {
        ObjektCatalog row = new ObjektCatalog();
        row.setSlug(slug);
        row.setCollectionId(collectionId);
        row.setArtist(artist);
        row.setNumberValue(1);
        return row;
    }
}
