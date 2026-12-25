package com.example.triplesweb.service;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;

import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpRequest;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MetadataHttpGateTest {
    @Test
    void rateLimitBackoffDoublesCapsAndResetsAndHonorsRetryAfter() throws Exception {
        var now = new AtomicReference<>(Instant.parse("2026-12-25T00:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        var status = new AtomicInteger(429);
        var retryAfter = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            if (retryAfter.get() != null) exchange.getResponseHeaders().set("Retry-After", retryAfter.get());
            byte[] body = "{}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(status.get(), body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        try {
            var gate = new MetadataHttpGate("test", new ObjectMapper(), true, 0, clock);
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort())).build();
            for (long minutes : new long[]{1, 2, 4, 8, 16, 30, 30}) {
                if (minutes == 2) retryAfter.set("invalid");
                assertPause(gate, request, now, Duration.ofMinutes(minutes));
            }
            status.set(200);
            assertThat(gate.execute(request).isObject()).isTrue();
            status.set(429);
            assertPause(gate, request, now, Duration.ofMinutes(1));

            retryAfter.set("45");
            assertPause(gate, request, now, Duration.ofSeconds(45));
            retryAfter.set("-5");
            assertPause(gate, request, now, Duration.ofSeconds(1));
            retryAfter.set("Fri, 25 Dec 2026 00:00:00 GMT");
            assertPause(gate, request, now, Duration.ofSeconds(1));
            retryAfter.set(DateTimeFormatter.RFC_1123_DATE_TIME.format(now.get().plusSeconds(18).atZone(ZoneOffset.UTC)));
            assertPause(gate, request, now, Duration.ofSeconds(18));
        } finally {
            server.stop(0);
        }
    }

    private static void assertPause(MetadataHttpGate gate, HttpRequest request, AtomicReference<Instant> now,
                                    Duration pause) {
        assertThatThrownBy(() -> gate.execute(request)).isInstanceOf(CosmoPublicApi.Unavailable.class);
        now.updateAndGet(time -> time.plus(pause).minusMillis(1));
        assertThat(gate.paused()).isTrue();
        now.updateAndGet(time -> time.plusMillis(1));
        assertThat(gate.paused()).isFalse();
    }

    @Test
    void logsStatusAndRetryDurationOncePerPauseWithoutLeakingUrlHeadersOrKey() throws Exception {
        var status = new AtomicInteger(401);
        var retryAfter = new AtomicReference<String>();
        var now = new AtomicReference<>(Instant.parse("2026-12-25T00:00:00Z"));
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            int code = status.get();
            if (retryAfter.get() != null) exchange.getResponseHeaders().set("Retry-After", retryAfter.get());
            byte[] body = code == 200 ? "{\"ok\":true}".getBytes(StandardCharsets.UTF_8) : new byte[0];
            exchange.sendResponseHeaders(code, code == 200 ? body.length : -1);
            if (code == 200) exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();

        var logger = (Logger) LoggerFactory.getLogger(MetadataHttpGate.class);
        var previousLevel = logger.getLevel();
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.setLevel(Level.INFO);
        logger.addAppender(appender);
        try {
            var gate = new MetadataHttpGate("Alchemy", new ObjectMapper(), true, 0, clock);
            URI uri = URI.create("http://127.0.0.1:" + server.getAddress().getPort() + "/secret-path?apiKey=secret-url-key");
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .header("Authorization", "Bearer secret-header-key")
                    .header("X-Custom-Secret", "custom-header-val")
                    .GET().build();

            assertThatThrownBy(() -> gate.execute(request)).isInstanceOf(CosmoPublicApi.Unavailable.class);
            // Still paused: does not log again.
            assertThatThrownBy(() -> gate.execute(request)).isInstanceOf(CosmoPublicApi.Unavailable.class);
            // Retry window expires, still failing with 403: same pause continues, so no duplicate WARN.
            now.updateAndGet(t -> t.plus(Duration.ofHours(6)));
            status.set(403);
            assertThatThrownBy(() -> gate.execute(request)).isInstanceOf(CosmoPublicApi.Unavailable.class);

            var warns = appender.list.stream().filter(e -> e.getLevel() == Level.WARN).toList();
            assertThat(warns).hasSize(1);
            assertThat(warns.get(0).getFormattedMessage()).contains("Alchemy", "401", "6h");

            // Recover, then pause again on 429 with Retry-After: logs a fresh WARN once.
            now.updateAndGet(t -> t.plus(Duration.ofHours(6)));
            status.set(200);
            assertThat(gate.execute(request).path("ok").asBoolean()).isTrue();

            status.set(429);
            retryAfter.set("45");
            assertThatThrownBy(() -> gate.execute(request)).isInstanceOf(CosmoPublicApi.Unavailable.class);
            assertThatThrownBy(() -> gate.execute(request)).isInstanceOf(CosmoPublicApi.Unavailable.class);

            warns = appender.list.stream().filter(e -> e.getLevel() == Level.WARN).toList();
            assertThat(warns).hasSize(2);
            assertThat(warns.get(1).getFormattedMessage()).contains("Alchemy", "429", "45s");

            assertThat(appender.list).extracting(ILoggingEvent::getFormattedMessage).allSatisfy(msg -> {
                assertThat(msg).doesNotContain("secret-path", "secret-url-key", "secret-header-key",
                        "Authorization", "X-Custom-Secret", "custom-header-val", "127.0.0.1");
            });
        } finally {
            logger.detachAppender(appender);
            logger.setLevel(previousLevel);
            appender.stop();
            server.stop(0);
        }
    }

    @Test
    void shortenedBudgetTimeoutThrowsBudgetExceededWithoutTrippingCircuitBreaker() throws Exception {
        var calls = new AtomicInteger();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            try {
                Thread.sleep(600);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            byte[] body = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        var executor = java.util.concurrent.Executors.newCachedThreadPool();
        server.setExecutor(executor);
        server.start();
        try {
            var gate = new MetadataHttpGate("Alchemy", new ObjectMapper(), true, 0, Clock.systemUTC());
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getAddress().getPort())).build();
            for (int i = 0; i < 6; i++) {
                long deadline = MetadataHttpGate.deadline(Duration.ofMillis(260));
                assertThatThrownBy(() -> gate.executeBatch(request, Duration.ofMillis(500), deadline, true))
                        .isInstanceOf(MetadataHttpGate.BudgetExceeded.class);
            }
            assertThat(calls).hasValue(6);
            assertThat(gate.paused()).isFalse();
            // Even shorter than minSendNanos skips sending altogether.
            long tinyDeadline = MetadataHttpGate.deadline(Duration.ofMillis(100));
            assertThatThrownBy(() -> gate.executeBatch(request, Duration.ofMillis(500), tinyDeadline, true))
                    .isInstanceOf(MetadataHttpGate.BudgetExceeded.class);
            assertThat(calls).hasValue(6);
            assertThat(gate.paused()).isFalse();
        } finally {
            server.stop(0);
            executor.shutdownNow();
        }
    }
}
