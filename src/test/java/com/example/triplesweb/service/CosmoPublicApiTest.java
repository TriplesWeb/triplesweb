package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.ZoneId;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.*;

class CosmoPublicApiTest {
    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicInteger status = new AtomicInteger(403);
    private final AtomicReference<String> retryAfter = new AtomicReference<>();
    private final AtomicReference<String> agent = new AtomicReference<>();
    private final AtomicReference<String> authorization = new AtomicReference<>();
    private final AtomicReference<byte[]> rawBody = new AtomicReference<>();
    private final AtomicReference<Instant> now = new AtomicReference<>(Instant.parse("2026-12-23T00:00:00Z"));
    private HttpServer server;
    private CountDownLatch requestStarted;
    private CountDownLatch releaseResponse;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", exchange -> {
            calls.incrementAndGet();
            agent.set(exchange.getRequestHeaders().getFirst("User-Agent"));
            authorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
            if (retryAfter.get() != null) exchange.getResponseHeaders().set("Retry-After", retryAfter.get());
            if (requestStarted != null) {
                requestStarted.countDown();
                try {
                    releaseResponse.await(1, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            }
            int code = status.get();
            byte[] body = rawBody.get() != null ? rawBody.get() : """
                    {"name":"Card","attributes":[{"trait_type":"Artist","value":"tripleS"}]}
                    """.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(code, code == 200 ? body.length : -1);
            if (code == 200) exchange.getResponseBody().write(body);
            exchange.close();
        });
        rawBody.set(null);
        server.start();
    }

    @AfterEach
    void stop() { server.stop(0); }

    @Test
    void denialStopsAllEndpointsForSixHoursAndDisabledMakesNoRequests() {
        var api = api(false);
        unavailable(() -> api.tokenMetadata("1"));
        assertThat(calls).hasValue(0);

        var enabled = api(true);
        unavailable(() -> enabled.userByNickname("known"));
        advance(Duration.ofHours(6).minusMillis(1));
        unavailable(() -> enabled.tokenMetadata("1"));
        assertThat(calls).hasValue(1);
        assertThat(agent.get()).isEqualTo("triplesweb/1.0");
        assertThat(authorization.get()).isNull();
        advance(Duration.ofMillis(1));
        status.set(404);
        assertThat(enabled.userByNickname("known")).isNull();
        assertThat(calls).hasValue(2);
    }

    @Test
    void retryAfterPausesBothEndpointsAndOnlyOneTrialCanRunAtExpiry() throws Exception {
        var api = api(true);
        status.set(429);
        retryAfter.set("60");
        unavailable(() -> api.tokenMetadata("1"));
        advance(Duration.ofSeconds(59));
        unavailable(() -> api.userByNickname("known"));
        assertThat(calls).hasValue(1);

        advance(Duration.ofSeconds(1));
        requestStarted = new CountDownLatch(1);
        releaseResponse = new CountDownLatch(1);
        var first = CompletableFuture.runAsync(() -> unavailable(() -> api.tokenMetadata("1")));
        assertThat(requestStarted.await(1, TimeUnit.SECONDS)).isTrue();
        var second = CompletableFuture.runAsync(() -> unavailable(() -> api.userByNickname("known")));
        releaseResponse.countDown();
        CompletableFuture.allOf(first, second).get(2, TimeUnit.SECONDS);
        assertThat(calls).hasValue(2);
    }

    @Test
    void fifthServerFailurePausesAndFailedProbeDoublesThePause() {
        var api = api(true);
        status.set(503);
        for (int count = 0; count < 5; count++) unavailable(() -> api.tokenMetadata("1"));
        unavailable(() -> api.tokenMetadata("1"));
        assertThat(calls).hasValue(5);
        advance(Duration.ofMinutes(5));
        unavailable(() -> api.tokenMetadata("1"));
        advance(Duration.ofMinutes(9));
        unavailable(() -> api.tokenMetadata("1"));
        assertThat(calls).hasValue(6);
        advance(Duration.ofMinutes(1));
        status.set(200);
        assertThat(api.tokenMetadata("1").path("name").asText()).isEqualTo("Card");
        assertThat(api.tokenMetadata("1").path("name").asText()).isEqualTo("Card");
        assertThat(calls).hasValue(7);
    }

    @Test
    void firstRequestIsNotBlockedWhenNanoTimeStartsAtZero() {
        var api = api(true);
        status.set(200);
        assertThat(api.tokenMetadata("1").path("name").asText()).isEqualTo("Card");
        assertThat(calls).hasValue(1);
    }

    @Test
    void otherClientErrorsAndUnreadableBodiesPauseAfterFiveFailures() {
        var api = api(true);
        status.set(400);
        for (int count = 0; count < 5; count++) unavailable(() -> api.tokenMetadata("1"));
        unavailable(() -> api.tokenMetadata("1"));
        assertThat(calls).hasValue(5);

        var unreadable = api(true);
        status.set(200);
        rawBody.set("not-json".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        for (int count = 0; count < 5; count++) unavailable(() -> unreadable.tokenMetadata("1"));
        unavailable(() -> unreadable.tokenMetadata("1"));
        assertThat(calls).hasValue(10);
        rawBody.set(null);
    }

    @Test
    void concurrentTokenRequestsShareOneResponse() throws Exception {
        var api = api(true);
        status.set(200);
        requestStarted = new CountDownLatch(1);
        releaseResponse = new CountDownLatch(1);
        var first = CompletableFuture.supplyAsync(() -> api.tokenMetadata("1"));
        assertThat(requestStarted.await(1, TimeUnit.SECONDS)).isTrue();
        var second = CompletableFuture.supplyAsync(() -> api.tokenMetadata("1"));
        releaseResponse.countDown();
        assertThat(first.get(2, TimeUnit.SECONDS)).isEqualTo(second.get(2, TimeUnit.SECONDS));
        assertThat(calls).hasValue(1);
    }

    private void advance(Duration duration) {
        now.updateAndGet(instant -> instant.plus(duration));
    }

    private CosmoPublicApi api(boolean enabled) {
        Clock clock = new Clock() {
            @Override public ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(ZoneId zone) { return this; }
            @Override public Instant instant() { return now.get(); }
        };
        return new CosmoPublicApi(new ObjectMapper(),
                "http://127.0.0.1:" + server.getAddress().getPort(), enabled, 0, clock);
    }

    private static void unavailable(Runnable call) {
        assertThatThrownBy(call::run).isInstanceOf(CosmoPublicApi.Unavailable.class);
    }
}
