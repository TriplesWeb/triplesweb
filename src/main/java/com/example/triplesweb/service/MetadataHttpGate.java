package com.example.triplesweb.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.locks.ReentrantLock;

final class MetadataHttpGate {
    private static final Logger log = LoggerFactory.getLogger(MetadataHttpGate.class);
    static final Duration COSMO_SCREEN_WAIT = Duration.ofMillis(1500);
    private static final long INITIAL_PAUSE = Duration.ofMinutes(5).toMillis();
    private static final long MAX_PAUSE = Duration.ofHours(1).toMillis();

    private final String service;
    private final ObjectMapper mapper;
    private final long intervalNanos;
    private final Clock clock;
    private final boolean enabled;
    private final boolean pauseOnClientErrors;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ReentrantLock requestLock = new ReentrantLock(true);
    private volatile boolean paused;
    private volatile long pausedUntil;
    private boolean paced;
    private long nextRequest;
    private int failures;
    private long retryPause;

    MetadataHttpGate(String service, ObjectMapper mapper, boolean enabled, long intervalMs, Clock clock) {
        this(service, mapper, enabled, intervalMs, clock, true);
    }

    MetadataHttpGate(String service, ObjectMapper mapper, boolean enabled, long intervalMs, Clock clock,
                     boolean pauseOnClientErrors) {
        this.service = service;
        this.mapper = mapper;
        this.enabled = enabled;
        this.pauseOnClientErrors = pauseOnClientErrors;
        this.intervalNanos = TimeUnit.MILLISECONDS.toNanos(Math.max(0, intervalMs));
        this.clock = clock;
    }

    static long deadline(Duration wait) {
        return System.nanoTime() + wait.toNanos();
    }

    JsonNode execute(HttpRequest request) {
        return execute(request, COSMO_SCREEN_WAIT);
    }

    JsonNode execute(HttpRequest request, Duration timeout) {
        return execute(request, timeout, deadline(timeout));
    }

    JsonNode execute(HttpRequest request, Duration timeout, long deadline) {
        checkAvailable();
        long timeoutNanos = Math.max(1L, timeout.toNanos());
        long minSendNanos = Math.max(TimeUnit.MILLISECONDS.toNanos(200), timeoutNanos / 2);
        try {
            long lockWait = deadline - System.nanoTime();
            if (lockWait <= 0 || !requestLock.tryLock(lockWait, TimeUnit.NANOSECONDS)) {
                throw new CosmoPublicApi.Unavailable();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new CosmoPublicApi.Unavailable();
        }
        try {
            checkAvailable();
            if (paced) {
                long delay = nextRequest - System.nanoTime();
                if (delay > 0) {
                    if (deadline - System.nanoTime() - delay < minSendNanos) throw new CosmoPublicApi.Unavailable();
                    TimeUnit.NANOSECONDS.sleep(delay);
                }
            }
            long remaining = deadline - System.nanoTime();
            if (remaining < minSendNanos) throw new CosmoPublicApi.Unavailable();
            boolean waited = timeoutNanos - remaining > TimeUnit.MILLISECONDS.toNanos(50);
            boolean fairAttempt = !waited && remaining >= timeoutNanos - TimeUnit.MILLISECONDS.toNanos(20);
            paced = true;
            nextRequest = System.nanoTime() + intervalNanos;
            var response = client.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
            try {
                return handle(response.get(remaining, TimeUnit.NANOSECONDS));
            } catch (TimeoutException | ExecutionException ex) {
                response.cancel(true);
                if (fairAttempt) serverFailure();
                throw new CosmoPublicApi.Unavailable();
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new CosmoPublicApi.Unavailable();
        } finally {
            requestLock.unlock();
        }
    }

    private JsonNode handle(HttpResponse<byte[]> response) {
        int status = response.statusCode();
        switch (status) {
            case 401, 403, 451 -> pause(Duration.ofHours(6).toMillis());
            case 429 -> pause(retryAfter(response.headers().firstValue("Retry-After").orElse("")));
            default -> {
                if (status >= 500 || (status >= 400 && status != 404)) {
                    if (pauseOnClientErrors || status >= 500 || (status != 400 && status != 414 && status != 422)) {
                        serverFailure();
                    }
                    throw new CosmoPublicApi.Unavailable();
                }
                JsonNode parsed = null;
                if (status >= 200 && status < 300) {
                    try {
                        parsed = mapper.readTree(response.body());
                    } catch (IOException ex) {
                        serverFailure();
                        throw new CosmoPublicApi.Unavailable();
                    }
                } else if (status != 404) {
                    serverFailure();
                    throw new CosmoPublicApi.Unavailable();
                }
                failures = 0;
                retryPause = 0;
                if (paused) {
                    paused = false;
                    log.info("{} API resumed", service);
                }
                if (status == 404) return null;
                if (parsed != null) return parsed;
                serverFailure();
            }
        }
        throw new CosmoPublicApi.Unavailable();
    }

    private void checkAvailable() {
        if (!enabled || (paused && clock.millis() < pausedUntil)) throw new CosmoPublicApi.Unavailable();
    }

    private void serverFailure() {
        if (++failures >= 5 || paused) {
            retryPause = retryPause == 0 ? INITIAL_PAUSE : Math.min(MAX_PAUSE, retryPause * 2);
            pause(retryPause);
        }
    }

    private void pause(long duration) {
        pausedUntil = clock.millis() + duration;
        if (!paused) log.info("{} API paused", service);
        paused = true;
    }

    private long retryAfter(String value) {
        try {
            return Math.min(Long.MAX_VALUE - clock.millis(),
                    TimeUnit.SECONDS.toMillis(Math.max(0, Long.parseLong(value.strip()))));
        } catch (NumberFormatException ignored) {
            try {
                return Math.max(0, ZonedDateTime.parse(value, DateTimeFormatter.RFC_1123_DATE_TIME)
                        .toInstant().toEpochMilli() - clock.millis());
            } catch (DateTimeParseException invalid) {
                return Duration.ofMinutes(30).toMillis();
            }
        }
    }

    boolean paused() {
        return paused && clock.millis() < pausedUntil;
    }
}
