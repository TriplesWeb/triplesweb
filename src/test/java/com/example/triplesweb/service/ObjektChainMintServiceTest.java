package com.example.triplesweb.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.example.triplesweb.entity.ObjektCatalog;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionTemplate;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Function;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class ObjektChainMintServiceTest {
    private static final String ZERO = "0".repeat(40);
    private static final String SPIN = "a".repeat(40);
    private static final String OWNER = "b".repeat(40);
    private static final String CONTRACT = "0x" + "c".repeat(40);
    private static final String TRANSFER = "0xddf252ad1be2c89b69c2b068fc378daa952ba7f163c4a11628f55a4df523b3ef";

    @Test
    void previewsMintsRollsBackReorgsAndConfirmsWithoutCountingTwice() throws Exception {
        var mapper = new ObjectMapper();
        var head = new AtomicLong(1000);
        var fork = new AtomicInteger();
        var server = rpcServer(mapper, request -> {
            var filter = request.path("params").path(0);
            return switch (request.path("method").asText()) {
                case "eth_chainId" -> "0xab5";
                case "eth_blockNumber" -> hex(head.get());
                case "eth_getBlockByNumber" -> Map.of("timestamp", "0x654a2abd", "hash", blockHash(fork.get()));
                case "eth_getLogs" -> {
                    boolean mintFilter = filter.path("topics").path(1).isTextual();
                    long start = Long.decode(filter.path("fromBlock").asText());
                    long end = Long.decode(filter.path("toBlock").asText());
                    if (start <= 1001 && end >= 1001 && fork.get() != 1) {
                        yield mintFilter
                                ? List.of(log(1001, 0, 2, ZERO, OWNER, fork.get()),
                                          log(1001, 1, 1, ZERO, OWNER, fork.get()))
                                : List.of(log(1001, 2, 20, OWNER, SPIN, fork.get()),
                                          log(1001, 3, 21, OWNER, ZERO, fork.get()),
                                          log(1001, 4, 22, OWNER, ZERO, fork.get()));
                    }
                    yield mintFilter && start <= 1002 && end >= 1002 && head.get() >= 1062
                            ? List.of(log(1002, 0, 1, ZERO, OWNER, fork.get()),
                                      log(1002, 1, 3, ZERO, OWNER, fork.get()),
                                      log(1002, 2, 4, ZERO, OWNER, fork.get()),
                                      log(1002, 3, 5, ZERO, OWNER, fork.get()),
                                      log(1002, 4, 6, ZERO, OWNER, fork.get()),
                                      log(1002, 5, 7, ZERO, OWNER, fork.get())) : List.of();
                }
                default -> throw new AssertionError(request);
            };
        });

        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            var transaction = new TransactionTemplate(new DataSourceTransactionManager(source));
            var catalog = mock(ObjektService.class);
            var market = mock(ObjektMarketDataService.class);
            Map<String, Object> existing = Map.of("slug", "atom01-member-101z",
                    "collectionId", "Atom01 Member 101Z");
            var external = new ObjektCatalog();
            external.setSlug("atom01-member-101z");
            external.setCollectionId("Atom01 Member 101Z");
            when(catalog.findStoredByKey("atom01-member-101z")).thenReturn(existing);
            when(catalog.findStoredByCollectionName("Atom01 Member 101Z")).thenReturn(existing);
            when(catalog.fetchExternalCatalog()).thenReturn(List.of(external));
            when(market.fetchExternalMintCounts()).thenReturn(Map.of("atom01-member-101z", 7L, "other-artist", 200L));
            when(market.fetchCollectedTokenMetadata("1")).thenReturn(mapper.readTree(metadata("101Z", "1")));
            when(market.fetchCollectedTokenMetadata("2")).thenReturn(mapper.readTree(metadata("102Z", "2")));
            when(market.fetchCollectedTokenMetadata("3")).thenReturn(mapper.readTree(metadata("103Z", "3")));
            when(market.fetchCollectedTokenMetadata("4")).thenReturn(mapper.readTree(metadata("103Z", "4")
                    .replace("Atom01 Member 103Z #4", "  aToM01  MEMBER  103z  #4  ")));
            when(market.fetchCollectedTokenMetadata("5")).thenReturn(mapper.readTree(metadata("104Z", "5")));
            when(market.fetchCollectedTokenMetadata("6")).thenReturn(mapper.readTree(metadata("101Z", "6").replace(" Member ", " Mem+ber ")));
            when(market.fetchCollectedTokenMetadata("7")).thenReturn(mapper.readTree(metadata("103Z", "7").replace(" Member ", " Mem+ber ")));
            String rpc = "http://127.0.0.1:" + server.getAddress().getPort();
            jdbc.update("INSERT INTO objekt_catalog (collection_id, slug) VALUES (?, ?)",
                    "Atom01 Member 101Z", "atom01-member-101z");
            var collector = new ObjektChainMintService(jdbc, transaction, catalog, market,
                    rpc, "2741", CONTRACT, "0x" + SPIN, 60, 200);
            collector.collect();
            verify(market).installMintCounts(Map.of("atom01-member-101z", 7L));
            head.set(1001);
            collector.collect();
            verify(market).installMintCounts(Map.of("atom01-member-101z", 8L, "atom01-member-102z", 1L));
            verify(catalog).publishPendingCollections(argThat(rows -> rows.size() == 1
                    && "atom01-member-102z".equals(rows.get(0).getSlug())));
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_catalog", Long.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_mint_event", Long.class)).isZero();

            fork.set(1);
            collector.collect();
            verify(market, times(2)).installMintCounts(Map.of("atom01-member-101z", 7L));
            verify(catalog, times(2)).publishPendingCollections(List.of());

            fork.set(0);
            collector.collect();
            head.set(1061);
            jdbc.update("""
                    INSERT INTO objekt_mint_event
                      (chain_id, contract, token_id, event_kind, slug, block_number, log_index, tx_hash)
                    VALUES ('2741', ?, '20', 'mint', 'atom01-member-101z', 1000, 0, ?)
                    """, CONTRACT, "0x" + "a".repeat(64));
            jdbc.update("""
                    INSERT INTO objekt_observed_token (token_id, collection_slug, artist)
                    VALUES ('21', 'atom01-member-101z', 'tripleS')
                    """);
            collector.collect();
            verify(market).fetchCollectedTokenMetadata("1");
            verify(market).fetchCollectedTokenMetadata("2");
            verify(market, never()).fetchCollectedTokenMetadata("20");
            verify(market, never()).fetchCollectedTokenMetadata("21");
            verify(market, never()).fetchCollectedTokenMetadata("22");
            assertThat(jdbc.queryForList("SELECT event_kind FROM objekt_mint_event WHERE chain_id = '2741'", String.class))
                    .containsExactlyInAnyOrder("mint", "mint", "mint", "spin", "burn");
            assertThat(jdbc.queryForList("SELECT slug FROM objekt_catalog", String.class))
                    .containsExactlyInAnyOrder("atom01-member-101z", "atom01-member-102z");
            verify(market, org.mockito.Mockito.atLeastOnce()).installMintCounts(Map.of("atom01-member-101z", 8L, "atom01-member-102z", 1L));
            verify(market, never()).installMintCounts(argThat(counts ->
                    counts.getOrDefault("atom01-member-101z", 0L) > 8
                            || counts.getOrDefault("atom01-member-102z", 0L) > 1));

            when(market.fetchExternalMintCounts()).thenReturn(Map.of("atom01-member-101z", 4L));
            when(catalog.fetchExternalCatalogForAudit()).thenReturn(List.of(external));
            collector.audit();
            verify(catalog).enrichMissingBackImagesFromCatalog(List.of(external));
            assertThat(jdbc.queryForObject("SELECT baseline_count FROM objekt_mint_total WHERE slug = 'atom01-member-101z'",
                    Long.class)).isEqualTo(7);

            head.set(1062);
            jdbc.update("INSERT INTO objekt_catalog (collection_id, slug) VALUES (?, ?)",
                    "Atom01 Member 104Z", "legacy-104");
            var restarted = new ObjektChainMintService(jdbc, transaction, catalog, market,
                    rpc, "2741", CONTRACT, "0x" + SPIN, 60, 200);
            restarted.collect();
            verify(market, times(2)).fetchExternalMintCounts();
            assertThat(jdbc.queryForObject("SELECT next_block FROM objekt_mint_cursor", Long.class)).isEqualTo(1003);
            assertThat(jdbc.queryForList("SELECT collection_id FROM objekt_catalog", String.class))
                    .containsExactlyInAnyOrder("Atom01 Member 101Z", "Atom01 Member 102Z", "Atom01 Member 103Z",
                            "Atom01 Member 104Z", "Atom01 Mem+ber 101Z", "Atom01 Mem+ber 103Z");
            String collisionWithStored = slugForCollection(jdbc, "Atom01 Mem+ber 101Z");
            String collisionInBatch = slugForCollection(jdbc, "Atom01 Mem+ber 103Z");
            assertThat(collisionWithStored).startsWith("atom01-member-101z-");
            assertThat(collisionInBatch).startsWith("atom01-member-103z-");
            assertThat(jdbc.queryForList("SELECT slug FROM objekt_mint_event WHERE block_number = 1002", String.class))
                    .containsExactlyInAnyOrder("atom01-member-103z", "atom01-member-103z", "legacy-104",
                            collisionWithStored, collisionInBatch);
            assertThat(jdbc.queryForObject("SELECT new_mints FROM objekt_mint_total WHERE slug = 'legacy-104'",
                    Long.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT new_mints FROM objekt_mint_total WHERE slug = 'atom01-member-101z'",
                    Long.class)).isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT SUM(new_mints) FROM objekt_mint_total", Long.class)).isEqualTo(7);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void advancesCursorDuringOutageAndCountsRecoveredMintsExactlyOnceAcrossRestarts() throws Exception {
        var mapper = new ObjectMapper();
        var server = rpcServer(mapper, request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0xab5";
            case "eth_blockNumber" -> hex(1202);
            case "eth_getBlockByNumber" -> Map.of("timestamp", "0x654a2abd", "hash", blockHash(0));
            case "eth_getLogs" -> {
                var filter = request.path("params").path(0);
                yield filter.path("topics").path(1).isTextual()
                        && Long.decode(filter.path("fromBlock").asText()) == 1001
                        ? List.of(log(1001, 0, 3, ZERO, OWNER, 0),
                                  log(1001, 1, 4, ZERO, OWNER, 0)) : List.of();
            }
            default -> throw new AssertionError(request);
        });
        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES ('2741', ?, 1001)", CONTRACT);
            var market = mock(ObjektMarketDataService.class);
            when(market.fetchCollectedTokenMetadata("3")).thenThrow(new CosmoPublicApi.Unavailable());
            collector(source, market, server).collect();
            assertThat(jdbc.queryForObject("SELECT next_block FROM objekt_mint_cursor", Long.class)).isEqualTo(1143);
            assertThat(jdbc.queryForList("SELECT attempts FROM objekt_mint_pending", Integer.class)).containsExactly(0, 0);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_mint_event", Long.class)).isZero();
            verify(market, never()).fetchCollectedTokenMetadata("4");

            doReturn(mapper.readTree(metadata("103Z", "3"))).when(market).fetchCollectedTokenMetadata("3");
            when(market.fetchCollectedTokenMetadata("4")).thenReturn(mapper.readTree(metadata("103Z", "4")));
            collector(source, market, server).collect();
            collector(source, market, server).collect();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_mint_pending", Long.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT SUM(new_mints) FROM objekt_mint_total", Long.class)).isEqualTo(2);
            verify(market, times(2)).fetchCollectedTokenMetadata("3");
            verify(market).fetchCollectedTokenMetadata("4");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void noKeyQueuesNewMintsAndRestartWithAlchemyDrainsThemInOrder() throws Exception {
        var mapper = new ObjectMapper();
        var rpc = rpcServer(mapper, request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0xab5";
            case "eth_blockNumber" -> hex(1202);
            case "eth_getBlockByNumber" -> Map.of("timestamp", "0x654a2abd", "hash", blockHash(0));
            case "eth_getLogs" -> {
                var filter = request.path("params").path(0);
                yield filter.path("topics").path(1).isTextual()
                        && Long.decode(filter.path("fromBlock").asText()) == 1001
                        ? List.of(log(1001, 0, 3, ZERO, OWNER, 0), log(1001, 1, 4, ZERO, OWNER, 0)) : List.of();
            }
            default -> throw new AssertionError(request);
        });
        var http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var cosmoRequests = new AtomicInteger();
        var alchemyRequests = new java.util.ArrayList<String>();
        http.createContext("/bff", exchange -> {
            cosmoRequests.incrementAndGet();
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        http.createContext("/getNFTMetadata", exchange -> {
            String id = exchange.getRequestURI().getQuery().contains("tokenId=3") ? "3" : "4";
            alchemyRequests.add(id);
            byte[] body = mapper.writeValueAsBytes(Map.of("raw", Map.of(
                    "metadata", mapper.readTree(metadata("103Z", id)))));
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        http.start();
        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES ('2741', ?, 1001)", CONTRACT);
            String url = "http://127.0.0.1:" + http.getAddress().getPort();
            String rpcUrl = "http://127.0.0.1:" + rpc.getAddress().getPort();
            new org.springframework.boot.test.context.runner.ApplicationContextRunner()
                    .withBean(ObjectMapper.class, () -> mapper)
                    .withUserConfiguration(CosmoPublicApi.class, ObjektMetadataService.class)
                    .withPropertyValues("cosmo.public-api.base-url=" + url)
                    .run(context -> {
                        var cosmo = context.getBean(CosmoPublicApi.class);
                        var offline = new ObjektMarketDataService(url, cosmo, context.getBean(ObjektMetadataService.class),
                                rpcUrl, CONTRACT, new ObjektIndexClient(url), new ObjektSerialSupplyService(url), null, false);
                        collector(source, offline, rpc).collect();
                        assertThat(jdbc.queryForObject("SELECT next_block FROM objekt_mint_cursor", Long.class)).isEqualTo(1143);
                        assertThat(jdbc.queryForList("SELECT attempts FROM objekt_mint_pending", Integer.class))
                                .containsExactly(0, 0);
                        assertThat(alchemyRequests).isEmpty();
                        assertThat(cosmoRequests).hasValue(0);

                        var metadata = new ObjektMetadataService(cosmo, mapper, "local-key", url, CONTRACT, 0);
                        var market = new ObjektMarketDataService(url, cosmo, metadata, rpcUrl, CONTRACT,
                                new ObjektIndexClient(url), new ObjektSerialSupplyService(url), null, false);
                        collector(source, market, rpc).collect();
                        collector(source, market, rpc).collect();
                        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_mint_pending", Long.class)).isZero();
                        assertThat(jdbc.queryForObject("SELECT new_mints FROM objekt_mint_total", Long.class)).isEqualTo(2);
                        assertThat(market.mintCount("atom01-member-103z")).isEqualTo(2);
                        assertThat(alchemyRequests).containsExactly("3", "4");
                        assertThat(cosmoRequests).hasValue(0);
                    });
        } finally {
            rpc.stop(0);
            http.stop(0);
        }
    }

    @Test
    void seedsAndAuditsLocalSlugsByExternalCollectionNameWhilePreservingExistingBaseline() throws Exception {
        var server = rpcServer(new ObjectMapper(), request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0xab5";
            case "eth_blockNumber" -> hex(1000);
            default -> throw new AssertionError(request);
        });
        var logger = (Logger) LoggerFactory.getLogger(ObjektChainMintService.class);
        var previousLevel = logger.getLevel();
        var auditLog = new ListAppender<ILoggingEvent>();
        auditLog.start();
        logger.setLevel(Level.INFO);
        logger.addAppender(auditLog);
        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            String plain = "Atom01 Member 101Z";
            String collision = "Atom01 Mem+ber 101Z";
            String localPlain = "atom01-member-101z";
            String localCollision = "atom01-member-101z-local-suffix";
            jdbc.update("INSERT INTO objekt_catalog (collection_id, slug) VALUES (?, ?)", plain, localPlain);
            jdbc.update("INSERT INTO objekt_catalog (collection_id, slug) VALUES (?, ?)", collision, localCollision);
            jdbc.update("INSERT INTO objekt_mint_total (slug, baseline_count) VALUES (?, 11)", localPlain);

            var catalog = mock(ObjektService.class);
            var market = mock(ObjektMarketDataService.class);
            var externalPlain = externalCollection("atom01-member-101z", "atom01 member 101z");
            var externalCollision = externalCollection("external-collision", collision);
            when(catalog.fetchExternalCatalog()).thenReturn(List.of(externalPlain, externalCollision));
            when(catalog.fetchExternalCatalogForAudit()).thenReturn(List.of(externalPlain, externalCollision));
            when(catalog.findStoredByCollectionName(externalPlain.getCollectionId()))
                    .thenReturn(Map.of("collectionId", plain, "slug", localPlain));
            when(catalog.findStoredByCollectionName(collision))
                    .thenReturn(Map.of("collectionId", collision, "slug", localCollision));
            when(market.fetchExternalMintCounts()).thenReturn(
                    Map.of(externalPlain.getSlug(), 99L, externalCollision.getSlug(), 29L),
                    Map.of(externalPlain.getSlug(), 11L, externalCollision.getSlug(), 29L));
            var collector = new ObjektChainMintService(jdbc,
                    new TransactionTemplate(new DataSourceTransactionManager(source)), catalog, market,
                    "http://127.0.0.1:" + server.getAddress().getPort(), "2741", CONTRACT, "0x" + SPIN, 60, 200);
            collector.collect();
            collector.audit();

            assertThat(jdbc.queryForList("SELECT slug FROM objekt_mint_total", String.class))
                    .containsExactlyInAnyOrder(localPlain, localCollision);
            assertThat(jdbc.queryForObject("SELECT baseline_count FROM objekt_mint_total WHERE slug = ?", Long.class,
                    localPlain)).isEqualTo(11);
            assertThat(jdbc.queryForObject("SELECT baseline_count FROM objekt_mint_total WHERE slug = ?", Long.class,
                    localCollision)).isEqualTo(29);
            assertThat(slugForCollection(jdbc, collision)).isEqualTo(localCollision);
            assertThat(auditLog.list).extracting(ILoggingEvent::getFormattedMessage)
                    .contains("오브젝트 일일 대조: 카탈로그 누락 0, 수량 차이 0, 공급량 slug 모호 0, 예시 [], 모호 slug 예시 []");
        } finally {
            logger.detachAppender(auditLog);
            logger.setLevel(previousLevel);
            auditLog.stop();
            server.stop(0);
        }
    }

    @Test
    void excludesExternalSupplyThatCouldBelongToEitherOfTwoLocalSlugs() throws Exception {
        var server = rpcServer(new ObjectMapper(), request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0xab5";
            case "eth_blockNumber" -> hex(1000);
            default -> throw new AssertionError(request);
        });
        var logger = (Logger) LoggerFactory.getLogger(ObjektChainMintService.class);
        var previousLevel = logger.getLevel();
        var auditLog = new ListAppender<ILoggingEvent>();
        auditLog.start();
        logger.setLevel(Level.INFO);
        logger.addAppender(auditLog);
        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            var catalog = mock(ObjektService.class);
            var market = mock(ObjektMarketDataService.class);
            var first = externalCollection("shared-slug", "Atom01 Member 101Z");
            var second = externalCollection("shared-slug", "Atom01 Mem+ber 101Z");
            var other = externalCollection("clear-slug", "Atom01 Member 102Z");
            var sameName = externalCollection("clear-slug", "  ATOM01   MEMBER 102Z ");
            for (var row : List.of(first, second, other)) {
                String slug = row == second ? "shared-slug-local-suffix" : row.getSlug();
                jdbc.update("INSERT INTO objekt_catalog (collection_id, slug) VALUES (?, ?)", row.getCollectionId(), slug);
                when(catalog.findStoredByCollectionName(row.getCollectionId()))
                        .thenReturn(Map.of("collectionId", row.getCollectionId(), "slug", slug));
            }
            when(catalog.findStoredByCollectionName(sameName.getCollectionId()))
                    .thenReturn(Map.of("collectionId", other.getCollectionId(), "slug", other.getSlug()));
            when(catalog.fetchExternalCatalog()).thenReturn(List.of(first, second, other, sameName));
            when(catalog.fetchExternalCatalogForAudit()).thenReturn(List.of(first, second, other, sameName));
            when(market.fetchExternalMintCounts()).thenReturn(Map.of("shared-slug", 29L, "clear-slug", 11L));
            var collector = new ObjektChainMintService(jdbc,
                    new TransactionTemplate(new DataSourceTransactionManager(source)), catalog, market,
                    "http://127.0.0.1:" + server.getAddress().getPort(), "2741", CONTRACT, "0x" + SPIN, 60, 200);
            collector.collect();
            collector.audit();
            assertThat(jdbc.queryForList("SELECT slug FROM objekt_mint_total", String.class))
                    .containsExactly("clear-slug");
            assertThat(jdbc.queryForObject("SELECT baseline_count FROM objekt_mint_total", Long.class)).isEqualTo(11);
            assertThat(jdbc.queryForObject("SELECT next_block FROM objekt_mint_cursor", Long.class)).isEqualTo(1001);
            assertThat(auditLog.list).extracting(ILoggingEvent::getFormattedMessage).contains(
                    "오브젝트 초기 기준 수량에서 모호한 외부 slug 1개 제외: [shared-slug]",
                    "오브젝트 일일 대조: 카탈로그 누락 0, 수량 차이 0, 공급량 slug 모호 1, 예시 [], 모호 slug 예시 [shared-slug]");
        } finally {
            logger.detachAppender(auditLog);
            logger.setLevel(previousLevel);
            auditLog.stop();
            server.stop(0);
        }
    }

    private static ObjektCatalog externalCollection(String slug, String name) {
        var external = new ObjektCatalog();
        external.setSlug(slug);
        external.setCollectionId(name);
        return external;
    }

    @Test
    void rejectsAnUpsertMatchWithADifferentNormalizedName() throws Exception {
        var mapper = new ObjectMapper();
        var server = rpcServer(mapper, request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0xab5";
            case "eth_blockNumber" -> hex(1202);
            case "eth_getBlockByNumber" -> Map.of("timestamp", "0x654a2abd", "hash", blockHash(0));
            case "eth_getLogs" -> {
                var filter = request.path("params").path(0);
                yield filter.path("topics").path(1).isTextual()
                        && Long.decode(filter.path("fromBlock").asText()) == 1001
                        ? List.of(log(1001, 0, 3, ZERO, OWNER, 0)) : List.of();
            }
            default -> throw new AssertionError(request);
        });
        var logger = (Logger) LoggerFactory.getLogger(ObjektChainMintService.class);
        var previousLevel = logger.getLevel();
        var auditLog = new ListAppender<ILoggingEvent>();
        auditLog.start();
        logger.setLevel(Level.WARN);
        logger.addAppender(auditLog);
        try {
            var source = database(true);
            var jdbc = new JdbcTemplate(source);
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES ('2741', ?, 1001)", CONTRACT);
            jdbc.update("INSERT INTO objekt_catalog (collection_id, slug) VALUES (?, ?)",
                    "Atom01 Mémber 103Z", "legacy-accent");
            var market = mock(ObjektMarketDataService.class);
            when(market.cachedTokenMetadata("3")).thenReturn(mapper.readTree(metadata("103Z", "3")));
            var collector = collector(source, market, server);
            collector.collect();

            assertThat(auditLog.list).extracting(ILoggingEvent::getFormattedMessage)
                    .anySatisfy(message -> assertThat(message).contains("블록 1001~1142", "DB 컬렉션 이름 불일치",
                            "요청 'Atom01 Member 103Z', 저장 'Atom01 Mémber 103Z'"));
            assertThat(jdbc.queryForObject("SELECT next_block FROM objekt_mint_cursor", Long.class)).isEqualTo(1001);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_mint_event", Long.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_mint_total", Long.class)).isZero();
            assertThat(jdbc.queryForList("SELECT slug FROM objekt_catalog", String.class)).containsExactly("legacy-accent");
        } finally {
            logger.detachAppender(auditLog);
            logger.setLevel(previousLevel);
            auditLog.stop();
            server.stop(0);
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void previewCachesStayBoundedAndExpireEvenWhenTheTipCheckFails() throws Exception {
        var mapper = new ObjectMapper();
        var tipReads = new AtomicInteger();
        var server = rpcServer(mapper, request -> switch (request.path("method").asText()) {
            case "eth_getBlockByNumber" -> Map.of("timestamp", "0x654a2abd", "hash", blockHash(tipReads.getAndIncrement()));
            case "eth_getLogs" -> List.of(log(1000, 0, 1, ZERO, OWNER, 0), log(1000, 1, 2, ZERO, OWNER, 0));
            default -> throw new AssertionError(request);
        });
        try {
            var market = mock(ObjektMarketDataService.class);
            when(market.fetchCollectedTokenMetadata("1")).thenReturn(mapper.readTree(metadata("101Z", "1")));
            when(market.fetchCollectedTokenMetadata("2")).thenThrow(new IllegalStateException("not ready"));
            var collector = collector(database(false), market, server);
            var metadata = (Map<AbstractTransferLog, Object>) ReflectionTestUtils.getField(collector, "previewMetadata");
            var retryAt = (Map<AbstractTransferLog, Long>) ReflectionTestUtils.getField(collector, "metadataRetryAt");
            var startingRows = AbstractTransferLog.parse(mapper.valueToTree(IntStream.range(0, 2_000)
                    .mapToObj(i -> log(998, i, i + 3, ZERO, OWNER, 0)).toList()));
            startingRows.forEach(row -> {
                metadata.put(row, new Object());
                retryAt.put(row, 1L);
            });
            assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(collector, "collectPreview", 1000L, true))
                    .hasMessageContaining("최근 블록이 조회 중 교체되었습니다.");
            assertThat(metadata).hasSize(2_000).doesNotContainKey(startingRows.get(0));
            assertThat(retryAt).hasSize(2_000).doesNotContainKey(startingRows.get(0));

            // Old logs from this mock RPC violate the newer window before prepare runs.
            assertThatThrownBy(() -> ReflectionTestUtils.invokeMethod(collector, "collectPreview", 1400L, true))
                    .hasMessageContaining("RPC 이벤트 값이 올바르지 않습니다.");
            assertThat(metadata).isEmpty();
            assertThat(retryAt).isEmpty();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void baseCutoverSeedsCursorWithoutCallingExternalApiAndSkipsDisabledAudit() throws Exception {
        var mapper = new ObjectMapper();
        var server = rpcServer(mapper, request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0x2105";
            default -> throw new AssertionError("Unexpected RPC call: " + request);
        });
        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES (?, ?, ?)",
                    "2741", "0x99bb83ae9bb0c0a6be865cacf67760947f91cb70", 90224623L);
            jdbc.update("INSERT INTO objekt_mint_total (slug, baseline_count, new_mints) VALUES (?, ?, ?)",
                    "atom01-member-101z", 11L, 0L);

            var catalog = mock(ObjektService.class);
            var market = mock(ObjektMarketDataService.class);
            String rpc = "http://127.0.0.1:" + server.getAddress().getPort();
            var collector = new ObjektChainMintService(jdbc,
                    new TransactionTemplate(new DataSourceTransactionManager(source)), catalog, market,
                    rpc, "8453", CONTRACT, "0x" + SPIN, 150, 500, 67366200L,
                    31619887L, rpc, "0x99bb83ae9bb0c0a6be865cacf67760947f91cb70", 250, 5, false);
            collector.collect();
            collector.audit();

            verify(catalog, never()).fetchExternalCatalog();
            verify(catalog, never()).fetchExternalCatalogForAudit();
            verify(market, never()).fetchExternalMintCounts();
            verify(market).installMintCounts(Map.of("atom01-member-101z", 11L));
            assertThat(jdbc.queryForObject(
                    "SELECT next_block FROM objekt_mint_cursor WHERE chain_id = '8453' AND contract = ?",
                    Long.class, CONTRACT)).isEqualTo(67366200L);
            assertThat(jdbc.queryForObject(
                    "SELECT next_block FROM objekt_mint_cursor WHERE chain_id = '2741'",
                    Long.class)).isEqualTo(90224623L);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void emptyDatabaseCallsInitializeEvenWhenStartBlockIsConfigured() throws Exception {
        var mapper = new ObjectMapper();
        var server = rpcServer(mapper, request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0x2105";
            case "eth_blockNumber" -> hex(67366500L);
            default -> throw new AssertionError("Unexpected RPC call: " + request);
        });
        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            var catalog = mock(ObjektService.class);
            var market = mock(ObjektMarketDataService.class);
            var external = new ObjektCatalog();
            external.setSlug("atom01-member-101z");
            external.setCollectionId("Atom01 Member 101Z");
            when(catalog.fetchExternalCatalog()).thenReturn(List.of(external));
            when(market.fetchExternalMintCounts()).thenReturn(Map.of("atom01-member-101z", 42L));
            jdbc.update("INSERT INTO objekt_catalog (collection_id, slug) VALUES (?, ?)",
                    "Atom01 Member 101Z", "atom01-member-101z");

            String rpc = "http://127.0.0.1:" + server.getAddress().getPort();
            var collector = new ObjektChainMintService(jdbc,
                    new TransactionTemplate(new DataSourceTransactionManager(source)), catalog, market,
                    rpc, "8453", CONTRACT, "0x" + SPIN, 150, 500, 67366200L,
                    31619887L, rpc, "0x99bb83ae9bb0c0a6be865cacf67760947f91cb70", 250, 5, false);
            collector.collect();

            verify(catalog).fetchExternalCatalog();
            verify(market).fetchExternalMintCounts();
            verify(market).installMintCounts(Map.of("atom01-member-101z", 42L));
            assertThat(jdbc.queryForObject(
                    "SELECT baseline_count FROM objekt_mint_total WHERE slug = 'atom01-member-101z'", Long.class))
                    .isEqualTo(42L);
            assertThat(jdbc.queryForObject(
                    "SELECT next_block FROM objekt_mint_cursor WHERE chain_id = '8453'", Long.class))
                    .isEqualTo(67366501L);
        } finally {
            server.stop(0);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void resolvesConfirmedSpinsFromCurrentAndLegacyMints(boolean configureLegacyContract) throws Exception {
        String abstractContract = "0x" + "d".repeat(40);
        String otherContract = "0x" + "f".repeat(40);
        var server = rpcServer(new ObjectMapper(), request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0x2105";
            case "eth_blockNumber" -> hex(1061);
            case "eth_getBlockByNumber" -> Map.of("timestamp", "0x654a2abd", "hash", blockHash(1));
            case "eth_getLogs" -> {
                var filter = request.path("params").path(0);
                boolean confirmedSpins = filter.path("fromBlock").asText().equals(hex(1001))
                        && filter.path("topics").path(2).isArray();
                yield confirmedSpins ? IntStream.rangeClosed(20, 24)
                        .mapToObj(token -> log(1001, token, token, OWNER, SPIN, 1)).toList() : List.of();
            }
            default -> throw new AssertionError(request);
        });
        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES ('8453', ?, 1001)",
                    CONTRACT);
            jdbc.update("""
                    INSERT INTO objekt_mint_event
                      (chain_id, contract, token_id, event_kind, slug, block_number, log_index, tx_hash)
                    VALUES ('2741', ?, '20', 'mint', 'legacy-only', 1000, 0, ?),
                           ('8453', ?, '21', 'mint', 'current', 1000, 1, ?),
                           ('2741', ?, '21', 'mint', 'conflicting', 1000, 2, ?),
                           ('137', ?, '22', 'mint', 'unrelated', 1000, 3, ?),
                           ('8453', ?, '22', 'mint', 'unrelated', 1000, 4, ?),
                           ('2741', ?, '23', 'mint', 'other-abstract-contract', 1000, 5, ?),
                           ('2741', ?, '24', 'mint', 'legacy-a', 1000, 6, ?),
                           ('2741', ?, '24', 'mint', 'legacy-b', 1000, 7, ?)
                    """, abstractContract, blockHash(2), CONTRACT, blockHash(2), abstractContract, blockHash(2),
                    CONTRACT, blockHash(2), otherContract, blockHash(2), otherContract, blockHash(2),
                    abstractContract, blockHash(2), otherContract, blockHash(2));
            jdbc.update("""
                    INSERT INTO objekt_observed_token (token_id, collection_slug, artist)
                    VALUES ('24', 'conflict-fallback', 'tripleS')
                    """);
            var collector = new ObjektChainMintService(jdbc,
                    new TransactionTemplate(new DataSourceTransactionManager(source)), mock(ObjektService.class),
                    mock(ObjektMarketDataService.class), "http://127.0.0.1:" + server.getAddress().getPort(),
                    "8453", CONTRACT, "0x" + SPIN, 60, 200, 1001, 0, "",
                    configureLegacyContract ? abstractContract : "", 250, 5, false);

            collector.collect();

            List<String> expectedSlugs = configureLegacyContract
                    ? List.of("legacy-only", "current", "legacy-a")
                    : List.of("legacy-only", "current", "other-abstract-contract");
            assertThat(jdbc.queryForList("""
                    SELECT slug FROM objekt_mint_event WHERE event_kind = 'spin' ORDER BY token_id
                    """, String.class)).containsExactlyElementsOf(expectedSlugs);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void twoStageMigrationFilterAndPreviewWindowAndRpcErrorRetry(CapturedOutput output) throws Exception {
        var mapper = new ObjectMapper();
        var head = new AtomicLong(67366500L);
        var legacyRpcCalls = new AtomicInteger();
        var failLegacyToken500 = new AtomicInteger(1);
        var previewStartBlocks = new java.util.ArrayList<Long>();

        var baseServer = rpcServer(mapper, request -> {
            var filter = request.path("params").path(0);
            return switch (request.path("method").asText()) {
                case "eth_chainId" -> "0x2105";
                case "eth_blockNumber" -> hex(head.get());
                case "eth_getBlockByNumber" -> Map.of("timestamp", "0x67550000", "hash", blockHash(1));
                case "eth_getLogs" -> {
                    boolean mintFilter = filter.path("topics").path(1).isTextual();
                    long start = Long.decode(filter.path("fromBlock").asText());
                    long end = Long.decode(filter.path("toBlock").asText());
                    if (mintFilter && end == head.get()) {
                        previewStartBlocks.add(start);
                        yield List.of(
                                log(head.get(), 0, 200, ZERO, OWNER, 1),
                                log(head.get(), 1, 300, ZERO, OWNER, 1));
                    }
                    if (!mintFilter && start <= 67366200L && end >= 67366200L) {
                        yield List.of(
                                log(67366200L, 0, 100, ZERO, OWNER, 1),
                                log(67366200L, 1, 200, ZERO, OWNER, 1),
                                log(67366200L, 2, 300, ZERO, OWNER, 1),
                                log(67366200L, 3, 400, ZERO, OWNER, 1),
                                log(67366200L, 4, 31619888, ZERO, OWNER, 1));
                    }
                    if (!mintFilter && start <= 67366300L && end >= 67366300L) {
                        yield List.of(log(67366300L, 0, 500, ZERO, OWNER, 1));
                    }
                    yield List.of();
                }
                default -> throw new AssertionError("Unexpected Base RPC: " + request);
            };
        });

        var legacyServer = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        legacyServer.createContext("/", exchange -> {
            legacyRpcCalls.incrementAndGet();
            JsonNode req = mapper.readTree(exchange.getRequestBody());
            String data = req.path("params").path(0).path("data").asText();
            long tokenId = Long.parseLong(data.substring(10), 16);
            Map<String, Object> payload;
            if (tokenId == 200L) {
                payload = Map.of("id", 1, "jsonrpc", "2.0", "result", "0x" + "0".repeat(24) + OWNER);
            } else if (tokenId == 300L || tokenId == 400L) {
                payload = Map.of("id", 1, "jsonrpc", "2.0",
                        "error", Map.of("code", 3, "message", "execution reverted", "data", "0x7e273289"));
            } else if (tokenId == 500L && failLegacyToken500.get() > 0) {
                payload = Map.of("id", 1, "jsonrpc", "2.0",
                        "error", Map.of("code", -32000, "message", "upstream timeout"));
            } else {
                throw new AssertionError("Unexpected legacy ownerOf token: " + tokenId);
            }
            byte[] body = mapper.writeValueAsBytes(payload);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        legacyServer.start();

        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES (?, ?, ?)",
                    "2741", "0x99bb83ae9bb0c0a6be865cacf67760947f91cb70", 90224623L);
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES (?, ?, ?)",
                    "8453", CONTRACT, 67366200L);
            jdbc.update("""
                    INSERT INTO objekt_mint_event
                        (chain_id, contract, token_id, event_kind, slug, block_number, log_index, tx_hash)
                    VALUES ('2741', '0x99bb83ae9bb0c0a6be865cacf67760947f91cb70', '100', 'mint', 'atom01-member-101z', 90000000, 0, ?)
                    """, "0x" + "f".repeat(64));

            var catalog = mock(ObjektService.class);
            var market = mock(ObjektMarketDataService.class);
            when(market.fetchCollectedTokenMetadata("300")).thenReturn(mapper.readTree(metadata("301A", "300")));
            when(market.fetchCollectedTokenMetadata("400")).thenReturn(mapper.readTree(metadata("101Z", "400")));
            when(market.fetchCollectedTokenMetadata("31619888")).thenReturn(mapper.readTree(metadata("102Z", "31619888")));

            String baseRpc = "http://127.0.0.1:" + baseServer.getAddress().getPort();
            String legacyRpc = "http://127.0.0.1:" + legacyServer.getAddress().getPort();
            var collector = new ObjektChainMintService(jdbc,
                    new TransactionTemplate(new DataSourceTransactionManager(source)), catalog, market,
                    baseRpc, "8453", CONTRACT, "0x" + SPIN, 150, 50, 67366200L,
                    31619887L, legacyRpc, "0x99bb83ae9bb0c0a6be865cacf67760947f91cb70", 120, 5, false);
            collector.collect();

            // Preview scan window was capped at previewMaxBlocks (120): 67366500 - 120 + 1 = 67366381
            assertThat(previewStartBlocks).contains(67366381L);
            // Batch 67366200..67366249 succeeded, batch 67366300..67366349 failed on token 500 -> cursor stops at 67366300
            assertThat(jdbc.queryForObject(
                    "SELECT next_block FROM objekt_mint_cursor WHERE chain_id = '8453'", Long.class))
                    .isEqualTo(67366300L);
            assertThat(jdbc.queryForList(
                    "SELECT token_id FROM objekt_mint_event WHERE chain_id = '8453' ORDER BY token_id", String.class))
                    .containsExactly("300", "31619888");
            verify(market, never()).fetchCollectedTokenMetadata("100");
            verify(market, never()).fetchCollectedTokenMetadata("200");
            assertThat(output).contains("A 클래스가 아니므로 집계에서 제외합니다");
            // 200 and 300 were cached in legacyExistedOnAbstract during preview, 400 and 500 queried once each
            assertThat(legacyRpcCalls.get()).isEqualTo(4);
        } finally {
            baseServer.stop(0);
            legacyServer.stop(0);
        }
    }

    @Test
    void pendingTokenFailureDoesNotBlockLaterTokensOrDoubleCount() throws Exception {
        var mapper = new ObjectMapper();
        var server = rpcServer(mapper, request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0xab5";
            case "eth_blockNumber" -> hex(1202);
            case "eth_getBlockByNumber" -> Map.of("timestamp", "0x654a2abd", "hash", blockHash(0));
            case "eth_getLogs" -> List.of();
            default -> throw new AssertionError(request);
        });
        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES ('2741', ?, 1143)", CONTRACT);
            jdbc.update("""
                    INSERT INTO objekt_mint_pending
                    (chain_id, contract, token_id, block_number, log_index, tx_hash, block_timestamp)
                    VALUES ('2741', ?, '3', 1001, 0, ?, 1), ('2741', ?, '4', 1001, 1, ?, 1)
                    """, CONTRACT, "0x" + "e".repeat(64), CONTRACT, "0x" + "e".repeat(64));
            var catalog = mock(ObjektService.class);
            var market = mock(ObjektMarketDataService.class);
            when(market.fetchCollectedTokenMetadata("3")).thenThrow(new RuntimeException("slug collision"));
            when(market.fetchCollectedTokenMetadata("4")).thenReturn(mapper.readTree(metadata("103Z", "4")));
            var collector = new ObjektChainMintService(jdbc,
                    new TransactionTemplate(new DataSourceTransactionManager(source)), catalog, market,
                    "http://127.0.0.1:" + server.getAddress().getPort(), "2741", CONTRACT, "0x" + SPIN, 60, 200);
            collector.collect();
            assertThat(jdbc.queryForList("SELECT token_id FROM objekt_mint_pending", String.class)).containsExactly("3");
            assertThat(jdbc.queryForObject("SELECT attempts FROM objekt_mint_pending WHERE token_id = '3'", Integer.class))
                    .isEqualTo(1);
            assertThat(jdbc.queryForObject("SELECT new_mints FROM objekt_mint_total WHERE slug = 'atom01-member-103z'",
                    Long.class)).isEqualTo(1);
            collector.collect();
            assertThat(jdbc.queryForObject("SELECT SUM(new_mints) FROM objekt_mint_total", Long.class)).isEqualTo(1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void pendingCountOnlyUpdateDoesNotReloadTheWholeCatalog() throws Exception {
        var mapper = new ObjectMapper();
        var server = rpcServer(mapper, request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0xab5";
            case "eth_blockNumber" -> hex(1202);
            case "eth_getBlockByNumber" -> Map.of("timestamp", "0x654a2abd", "hash", blockHash(0));
            case "eth_getLogs" -> List.of();
            default -> throw new AssertionError(request);
        });
        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES ('2741', ?, 1143)", CONTRACT);
            jdbc.update("INSERT INTO objekt_catalog (collection_id, slug) VALUES (?, ?)",
                    "Atom01 Member 103Z", "atom01-member-103z");
            jdbc.update("""
                    INSERT INTO objekt_mint_pending
                    (chain_id, contract, token_id, block_number, log_index, tx_hash, block_timestamp)
                    VALUES ('2741', ?, '3', 1001, 0, ?, 1)
                    """, CONTRACT, "0x" + "e".repeat(64));
            var catalog = mock(ObjektService.class);
            when(catalog.findStoredByCollectionName("Atom01 Member 103Z"))
                    .thenReturn(Map.of("collectionId", "Atom01 Member 103Z", "slug", "atom01-member-103z"));
            var market = mock(ObjektMarketDataService.class);
            when(market.fetchCollectedTokenMetadata("3")).thenReturn(mapper.readTree(metadata("103Z", "3")));
            var collector = new ObjektChainMintService(jdbc,
                    new TransactionTemplate(new DataSourceTransactionManager(source)), catalog, market,
                    "http://127.0.0.1:" + server.getAddress().getPort(), "2741", CONTRACT, "0x" + SPIN, 60, 200);
            ReflectionTestUtils.setField(collector, "loaded", true);
            ReflectionTestUtils.setField(collector, "nextConfirmedBlock", 1143L);
            collector.collect();
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM objekt_mint_pending", Long.class)).isZero();
            assertThat(jdbc.queryForObject("SELECT new_mints FROM objekt_mint_total WHERE slug = 'atom01-member-103z'",
                    Long.class)).isEqualTo(1);
            verify(catalog, never()).reloadStoredCatalog();
        } finally {
            server.stop(0);
        }
    }

    @Test
    void pendingDatabaseOutageDoesNotIncrementEveryToken() throws Exception {
        var mapper = new ObjectMapper();
        var server = rpcServer(mapper, request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0xab5";
            case "eth_blockNumber" -> hex(1202);
            case "eth_getBlockByNumber" -> Map.of("timestamp", "0x654a2abd", "hash", blockHash(0));
            case "eth_getLogs" -> List.of();
            default -> throw new AssertionError(request);
        });
        try {
            var source = database(false);
            var jdbc = new JdbcTemplate(source);
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES ('2741', ?, 1143)", CONTRACT);
            jdbc.update("""
                    INSERT INTO objekt_mint_pending
                    (chain_id, contract, token_id, block_number, log_index, tx_hash, block_timestamp)
                    VALUES ('2741', ?, '3', 1001, 0, ?, 1), ('2741', ?, '4', 1001, 1, ?, 1)
                    """, CONTRACT, "0x" + "e".repeat(64), CONTRACT, "0x" + "e".repeat(64));
            var market = mock(ObjektMarketDataService.class);
            when(market.fetchCollectedTokenMetadata("3")).thenReturn(mapper.readTree(metadata("103Z", "3")));
            when(market.fetchCollectedTokenMetadata("4")).thenReturn(mapper.readTree(metadata("103Z", "4")));
            var transactions = new TransactionTemplate(new DataSourceTransactionManager(source)) {
                @Override
                public <T> T execute(org.springframework.transaction.support.TransactionCallback<T> action) {
                    throw new org.springframework.jdbc.CannotGetJdbcConnectionException("db down");
                }
            };
            var collector = new ObjektChainMintService(jdbc, transactions, mock(ObjektService.class), market,
                    "http://127.0.0.1:" + server.getAddress().getPort(), "2741", CONTRACT, "0x" + SPIN, 60, 200);
            collector.collect();
            assertThat(jdbc.queryForList("SELECT attempts FROM objekt_mint_pending ORDER BY token_id", Integer.class))
                    .containsExactly(0, 0);
            verify(market, never()).fetchCollectedTokenMetadata("4");
        } finally {
            server.stop(0);
        }
    }

    @Test
    void pendingUnavailableWarnsAtMostOncePerHourWithoutPollingCountEveryTick() throws Exception {
        var mapper = new ObjectMapper();
        var server = rpcServer(mapper, request -> switch (request.path("method").asText()) {
            case "eth_chainId" -> "0xab5";
            case "eth_blockNumber" -> hex(1202);
            case "eth_getBlockByNumber" -> Map.of("timestamp", "0x654a2abd", "hash", blockHash(0));
            case "eth_getLogs" -> List.of();
            default -> throw new AssertionError(request);
        });
        var logger = (Logger) LoggerFactory.getLogger(ObjektChainMintService.class);
        var previousLevel = logger.getLevel();
        var logs = new ListAppender<ILoggingEvent>();
        logs.start();
        logger.setLevel(Level.WARN);
        logger.addAppender(logs);
        try {
            var source = database(false);
            var countQueries = new AtomicInteger();
            var jdbc = new JdbcTemplate(source) {
                @Override
                public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
                    if (sql.contains("COUNT(*)") && sql.contains("objekt_mint_pending")) {
                        countQueries.incrementAndGet();
                    }
                    return super.queryForObject(sql, requiredType, args);
                }
            };
            jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES ('2741', ?, 1143)", CONTRACT);
            jdbc.update("""
                    INSERT INTO objekt_mint_pending
                    (chain_id, contract, token_id, block_number, log_index, tx_hash, block_timestamp)
                    VALUES ('2741', ?, '3', 1001, 0, ?, 1), ('2741', ?, '4', 1001, 1, ?, 1)
                    """, CONTRACT, "0x" + "e".repeat(64), CONTRACT, "0x" + "e".repeat(64));

            var market = mock(ObjektMarketDataService.class);
            when(market.fetchCollectedTokenMetadata("3")).thenThrow(new CosmoPublicApi.Unavailable());
            var now = new java.util.concurrent.atomic.AtomicReference<>(java.time.Instant.parse("2026-12-25T00:00:00Z"));
            java.time.Clock clock = new java.time.Clock() {
                @Override public java.time.ZoneId getZone() { return java.time.ZoneOffset.UTC; }
                @Override public java.time.Clock withZone(java.time.ZoneId zone) { return this; }
                @Override public java.time.Instant instant() { return now.get(); }
            };
            var collector = new ObjektChainMintService(jdbc,
                    new TransactionTemplate(new DataSourceTransactionManager(source)), mock(ObjektService.class),
                    market, "http://127.0.0.1:" + server.getAddress().getPort(), "2741", CONTRACT, "0x" + SPIN, 60, 200);
            ReflectionTestUtils.setField(collector, "clock", clock);

            collector.collect();
            now.updateAndGet(t -> t.plusSeconds(5));
            collector.collect();
            now.updateAndGet(t -> t.plus(java.time.Duration.ofMinutes(59)));
            collector.collect();

            var warns = logs.list.stream()
                    .filter(e -> e.getLevel() == Level.WARN && e.getFormattedMessage().contains("오브젝트 대기열"))
                    .toList();
            assertThat(warns).hasSize(1);
            assertThat(warns.get(0).getFormattedMessage()).contains("2건");
            assertThat(countQueries).hasValue(1);

            now.updateAndGet(t -> t.plusSeconds(55));
            collector.collect();
            warns = logs.list.stream()
                    .filter(e -> e.getLevel() == Level.WARN && e.getFormattedMessage().contains("오브젝트 대기열"))
                    .toList();
            assertThat(warns).hasSize(2);
            assertThat(countQueries).hasValue(2);
        } finally {
            logger.detachAppender(logs);
            logger.setLevel(previousLevel);
            logs.stop();
            server.stop(0);
        }
    }

    @ParameterizedTest
    @CsvSource({
            "true, 1101, 0, 0, 10, 0, 1000",
            "true, 301, 2, 0, 2, 2, 200",
            "true, 301, 0, 2, 2, 1, 100",
            "true, 104, 0, 0, 2, 3, 104",
            "false, 21, 0, 0, 20, 1, 20"
    })
    void drainsPendingBatchesWithinLimitsAndPublishesCommittedChanges(
            boolean alchemy, int size, int stopTimeAfterBatch, int unavailableBatch,
            int expectedRequests, int expectedMints, int expectedInspectedRows) throws Exception {
        var source = database(false);
        var jdbc = new JdbcTemplate(source);
        jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES ('2741', ?, 1143)", CONTRACT);
        var tokens = IntStream.rangeClosed(1, size).boxed().toList();
        jdbc.batchUpdate("""
                INSERT INTO objekt_mint_pending
                (chain_id, contract, token_id, block_number, log_index, tx_hash, block_timestamp)
                VALUES ('2741', ?, ?, 1001, ?, ?, 1)
                """, tokens, 250, (statement, token) -> {
            statement.setString(1, CONTRACT);
            statement.setString(2, token.toString());
            statement.setInt(3, token);
            statement.setString(4, "0x" + "e".repeat(64));
        });
        var catalog = mock(ObjektService.class);
        var market = mock(ObjektMarketDataService.class);
        var mapper = new ObjectMapper();
        var firstCollection = mapper.readTree(metadata("103Z", "1"));
        var collidingCollection = mapper.readTree(metadata("103Z", "102").replace("Member", "Mem+ber")
                .replace("\"trait_type\":\"Mem+ber\"", "\"trait_type\":\"Member\""));
        var now = new AtomicLong(1_800_000_000_000L);
        Clock clock = mock(Clock.class);
        when(clock.millis()).thenAnswer(call -> now.get());
        when(market.alchemyEnabled()).thenReturn(alchemy);
        var calls = new AtomicInteger();
        var lookedUp = new HashSet<String>();
        when(market.fetchCollectedTokenMetadata(any(String.class))).thenAnswer(call -> {
            calls.incrementAndGet();
            return "1".equals(call.getArgument(0)) ? firstCollection : null;
        });
        when(market.fetchTokenMetadataBatch(anyList(), any(Duration.class))).thenAnswer(call -> {
            List<String> ids = call.getArgument(0);
            assertThat(lookedUp).doesNotContainAnyElementsOf(ids);
            lookedUp.addAll(ids);
            int number = calls.incrementAndGet();
            if (number == unavailableBatch) throw new CosmoPublicApi.Unavailable();
            if (number == stopTimeAfterBatch) now.addAndGet(19_999);
            if (size > 1000) return Map.of();
            if (number == 1) return size == 104
                    ? Map.of("1", firstCollection, "2", firstCollection) : Map.of("1", firstCollection);
            if (stopTimeAfterBatch > 0) return Map.of("101", firstCollection);
            return Map.of("101", firstCollection, "102", collidingCollection);
        });
        if (size == 104) {
            jdbc.update("""
                    INSERT INTO objekt_mint_event
                    (chain_id, contract, token_id, event_kind, slug, block_number, log_index, tx_hash)
                    VALUES ('2741', ?, '2', 'mint', 'previous', 1001, 2, ?)
                    """, CONTRACT, "0x" + "e".repeat(64));
        }
        var collector = new ObjektChainMintService(jdbc,
                new TransactionTemplate(new DataSourceTransactionManager(source)), catalog, market,
                "http://127.0.0.1:1", "2741", CONTRACT, "0x" + SPIN, 60, 200);
        ReflectionTestUtils.setField(collector, "clock", clock);
        if (stopTimeAfterBatch > 0) {
            doAnswer(call -> {
                now.incrementAndGet();
                return null;
            }).when(market).discardTokenMetadata("200");
        }

        assertThat(ReflectionTestUtils.<Boolean>invokeMethod(collector, "processPending"))
                .isEqualTo(unavailableBatch == 0);

        assertThat(calls).hasValue(expectedRequests);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM objekt_mint_pending WHERE attempts > 0", Integer.class))
                .isEqualTo(expectedInspectedRows - expectedMints - (size == 104 ? 1 : 0));
        assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(new_mints), 0) FROM objekt_mint_total", Integer.class))
                .isEqualTo(expectedMints);
        verify(catalog, times(expectedMints == 0 ? 0 : 1)).reloadStoredCatalog();
        if (expectedMints > 0) {
            var displayed = (Map<?, ?>) ReflectionTestUtils.getField(collector, "confirmedCounts");
            assertThat(displayed.values().stream().mapToLong(value -> (Long) value).sum()).isEqualTo(expectedMints);
        }
        if (size == 104) {
            assertThat(slugForCollection(jdbc, "Atom01 Member 103Z")).isEqualTo("atom01-member-103z");
            assertThat(slugForCollection(jdbc, "Atom01 Mem+ber 103Z")).startsWith("atom01-member-103z-");
        }
    }

    @Test
    void budgetExceededStopsDrainingQuietlyWithoutDisablingPreviewMetadata() throws Exception {
        var source = database(false);
        var jdbc = new JdbcTemplate(source);
        jdbc.update("INSERT INTO objekt_mint_cursor (chain_id, contract, next_block) VALUES ('2741', ?, 1143)", CONTRACT);
        var tokens = IntStream.rangeClosed(1, 200).boxed().toList();
        jdbc.batchUpdate("""
                INSERT INTO objekt_mint_pending
                (chain_id, contract, token_id, block_number, log_index, tx_hash, block_timestamp)
                VALUES ('2741', ?, ?, 1001, ?, ?, 1)
                """, tokens, 250, (statement, token) -> {
            statement.setString(1, CONTRACT);
            statement.setString(2, token.toString());
            statement.setInt(3, token);
            statement.setString(4, "0x" + "e".repeat(64));
        });
        var catalog = mock(ObjektService.class);
        var market = mock(ObjektMarketDataService.class);
        var mapper = new ObjectMapper();
        var firstCollection = mapper.readTree(metadata("103Z", "1"));
        when(market.alchemyEnabled()).thenReturn(true);
        var calls = new AtomicInteger();
        when(market.fetchTokenMetadataBatch(anyList(), any(Duration.class))).thenAnswer(call -> {
            if (calls.incrementAndGet() == 1) return Map.of("1", firstCollection);
            throw new MetadataHttpGate.BudgetExceeded();
        });
        var collector = new ObjektChainMintService(jdbc,
                new TransactionTemplate(new DataSourceTransactionManager(source)), catalog, market,
                "http://127.0.0.1:1", "2741", CONTRACT, "0x" + SPIN, 60, 200);
        var logger = (Logger) LoggerFactory.getLogger(ObjektChainMintService.class);
        var previousLevel = logger.getLevel();
        var logs = new ListAppender<ILoggingEvent>();
        logs.start();
        logger.setLevel(Level.WARN);
        logger.addAppender(logs);
        try {
            assertThat(ReflectionTestUtils.<Boolean>invokeMethod(collector, "processPending")).isTrue();
            assertThat(calls).hasValue(2);
            assertThat(jdbc.queryForObject("SELECT COALESCE(SUM(new_mints), 0) FROM objekt_mint_total", Integer.class))
                    .isEqualTo(1);
            verify(catalog, times(1)).reloadStoredCatalog();
            assertThat(logs.list).noneMatch(e -> e.getFormattedMessage().contains("오브젝트 대기열 처리가 메타데이터 조회 실패로 지연 중"));
        } finally {
            logger.detachAppender(logs);
            logger.setLevel(previousLevel);
            logs.stop();
        }
    }

    private static DriverManagerDataSource database(boolean accentInsensitive) {
        var source = new DriverManagerDataSource("jdbc:h2:mem:" + UUID.randomUUID()
                + ";MODE=MySQL;DB_CLOSE_DELAY=-1", "sa", "");
        if (accentInsensitive) new JdbcTemplate(source).execute("SET COLLATION ENGLISH STRENGTH PRIMARY");
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/V29__upload_blob_and_objekt_catalog.sql"),
                new ClassPathResource("db/migration/V202611241200__objekt_chain_mints.sql"),
                new ClassPathResource("db/migration/V36__objekt_continuous_observations.sql"),
                new ClassPathResource("db/migration/V202612231200__objekt_mint_pending.sql")).execute(source);
        return source;
    }

    private static ObjektChainMintService collector(DriverManagerDataSource source, ObjektMarketDataService market,
                                                    HttpServer server) {
        return new ObjektChainMintService(new JdbcTemplate(source),
                new TransactionTemplate(new DataSourceTransactionManager(source)), mock(ObjektService.class),
                market, "http://127.0.0.1:" + server.getAddress().getPort(),
                "2741", CONTRACT, "0x" + SPIN, 60, 200);
    }

    private static HttpServer rpcServer(ObjectMapper mapper,
                                        Function<JsonNode, Object> respond) throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            Object result = respond.apply(mapper.readTree(exchange.getRequestBody()));
            byte[] body = mapper.writeValueAsBytes(Map.of("id", 1, "jsonrpc", "2.0", "result", result));
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var out = exchange.getResponseBody()) {
                out.write(body);
            }
        });
        server.start();
        return server;
    }

    private static String slugForCollection(JdbcTemplate jdbc, String name) {
        return jdbc.queryForObject("SELECT slug FROM objekt_catalog WHERE collection_id = ?", String.class, name);
    }

    private static String metadata(String number, String token) {
        return """
                {"name":"Atom01 Member %s #%s","image":"https://example.com/original/card.png",
                "attributes":[{"trait_type":"Artist","value":"tripleS"},{"trait_type":"Season","value":"Atom01"},
                {"trait_type":"Member","value":"Member"},{"trait_type":"Class","value":"First"},
                {"trait_type":"Collection","value":"%s"}]}
                """.formatted(number, token, number);
    }

    private static Map<String, Object> log(long block, int index, int token, String from, String to, int fork) {
        return Map.of("blockNumber", hex(block), "logIndex", hex(index), "transactionHash", "0x" + "e".repeat(64),
                "blockHash", blockHash(fork), "topics", List.of(TRANSFER, "0x" + "0".repeat(24) + from, "0x" + "0".repeat(24) + to, hex(token)));
    }

    private static String blockHash(int fork) {
        return "0x" + String.valueOf(fork).repeat(64);
    }

    private static String hex(long value) {
        return "0x" + Long.toHexString(value);
    }
}
