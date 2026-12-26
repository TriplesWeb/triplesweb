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
import java.util.function.LongSupplier;

final class MetadataHttpGate {
    private static final Logger log = LoggerFactory.getLogger(MetadataHttpGate.class);
    static final Duration COSMO_SCREEN_WAIT = Duration.ofMillis(1500);
    private static final long INITIAL_PAUSE = Duration.ofMinutes(5).toMillis();
    private static final long MAX_PAUSE = Duration.ofHours(1).toMillis();

    private static final long INITIAL_RATE_PAUSE = Duration.ofMinutes(1).toMillis();
    private static final long MAX_RATE_PAUSE = Duration.ofMinutes(30).toMillis();
    private static final long BATCH_INTERVAL_NANOS = TimeUnit.SECONDS.toNanos(1);

    static final class BudgetExceeded extends CosmoPublicApi.Unavailable {
        BudgetExceeded() { super(); }
    }

    private final String service;
    private final ObjectMapper mapper;
    private final long intervalNanos;
    private final Clock clock;
    private final boolean enabled;
    private final boolean pauseOnClientErrors;
    private final LongSupplier batchNanoTime;
    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final ReentrantLock requestLock = new ReentrantLock(true);
    private volatile boolean paused;
    private volatile long pausedUntil;
    private boolean paced;
    private long nextRequest;
    private int failures;
    private long retryPause;
    private long ratePause;
    private volatile boolean batchPaced;
    private volatile long nextBatchRequest;

    MetadataHttpGate(String service, ObjectMapper mapper, boolean enabled, long intervalMs, Clock clock) {
        this(service, mapper, enabled, intervalMs, clock, true);
    }

    MetadataHttpGate(String service, ObjectMapper mapper, boolean enabled, long intervalMs, Clock clock,
                     boolean pauseOnClientErrors) {
        this(service, mapper, enabled, intervalMs, clock, pauseOnClientErrors, System::nanoTime);
    }

    MetadataHttpGate(String service, ObjectMapper mapper, boolean enabled, long intervalMs, Clock clock,
                     boolean pauseOnClientErrors, LongSupplier batchNanoTime) {
        this.service = service;
        this.mapper = mapper;
        this.enabled = enabled;
        this.pauseOnClientErrors = pauseOnClientErrors;
        this.intervalNanos = TimeUnit.MILLISECONDS.toNanos(Math.max(0, intervalMs));
        this.clock = clock;
        this.batchNanoTime = batchNanoTime;
    }

    static long deadline(Duration wait) {
        return System.nanoTime() + wait.toNanos();
    }

    static long minSendNanos(Duration timeout) {
        long timeoutNanos = Math.max(1L, timeout.toNanos());
        return Math.max(TimeUnit.MILLISECONDS.toNanos(200), timeoutNanos / 2);
    }

    JsonNode execute(HttpRequest request) {
        return execute(request, COSMO_SCREEN_WAIT);
    }

    JsonNode execute(HttpRequest request, Duration timeout) {
        return execute(request, timeout, deadline(timeout));
    }

    JsonNode execute(HttpRequest request, Duration timeout, long deadline) {
        return execute(request, timeout, deadline, false, false);
    }

    JsonNode execute(HttpRequest request, Duration timeout, long deadline, boolean shortenedBudget) {
        return execute(request, timeout, deadline, false, shortenedBudget);
    }

    // The metadata loader serializes batch starts under its load lock.
    long batchDelayNanos() {
        checkAvailable();
        return batchPaced ? Math.max(0, nextBatchRequest - batchNanoTime.getAsLong()) : 0;
    }

    JsonNode executeBatch(HttpRequest request, Duration timeout, long deadline) {
        return execute(request, timeout, deadline, true, false);
    }

    JsonNode executeBatch(HttpRequest request, Duration timeout, long deadline, boolean shortenedBudget) {
        return execute(request, timeout, deadline, true, shortenedBudget);
    }

    private static CosmoPublicApi.Unavailable budgetOrUnavailable(boolean shortenedBudget) {
        return shortenedBudget ? new BudgetExceeded() : new CosmoPublicApi.Unavailable();
    }

    private JsonNode execute(HttpRequest request, Duration timeout, long deadline,
                             boolean batch, boolean shortenedBudget) {
        checkAvailable();
        long timeoutNanos = Math.max(1L, timeout.toNanos());
        long minSendNanos = minSendNanos(timeout);
        try {
            long lockWait = deadline - System.nanoTime();
            if (lockWait <= 0 || !requestLock.tryLock(lockWait, TimeUnit.NANOSECONDS)) {
                throw budgetOrUnavailable(shortenedBudget);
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
                    if (deadline - System.nanoTime() - delay < minSendNanos) {
                        throw budgetOrUnavailable(shortenedBudget);
                    }
                    TimeUnit.NANOSECONDS.sleep(delay);
                }
            }
            long remaining = deadline - System.nanoTime();
            if (remaining < minSendNanos) throw budgetOrUnavailable(shortenedBudget);
            boolean waited = timeoutNanos - remaining > TimeUnit.MILLISECONDS.toNanos(50);
            boolean fairAttempt = !shortenedBudget && !waited
                    && remaining >= timeoutNanos - TimeUnit.MILLISECONDS.toNanos(20);
            paced = true;
            long startedAt = System.nanoTime();
            nextRequest = startedAt + intervalNanos;
            if (batch) {
                nextBatchRequest = batchNanoTime.getAsLong() + BATCH_INTERVAL_NANOS;
                batchPaced = true;
            }
            var response = client.sendAsync(request, HttpResponse.BodyHandlers.ofByteArray());
            try {
                return handle(response.get(remaining, TimeUnit.NANOSECONDS));
            } catch (TimeoutException ex) {
                response.cancel(true);
                if (fairAttempt) serverFailure(null);
                throw budgetOrUnavailable(shortenedBudget);
            } catch (ExecutionException ex) {
                response.cancel(true);
                if (fairAttempt) serverFailure(null);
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
            case 401, 403, 451 -> pause(Duration.ofHours(6).toMillis(), status);
            case 429 -> pause(retryAfter(response.headers().firstValue("Retry-After").orElse("")), status);
            default -> {
                if (status >= 500 || (status >= 400 && status != 404)) {
                    if (pauseOnClientErrors || status >= 500 || (status != 400 && status != 414 && status != 422)) {
                        serverFailure(status);
                    }
                    throw new CosmoPublicApi.Unavailable();
                }
                JsonNode parsed = null;
                if (status >= 200 && status < 300) {
                    try {
                        parsed = mapper.readTree(response.body());
                    } catch (IOException ex) {
                        serverFailure(status);
                        throw new CosmoPublicApi.Unavailable();
                    }
                } else if (status != 404) {
                    serverFailure(status);
                    throw new CosmoPublicApi.Unavailable();
                }
                failures = 0;
                retryPause = 0;
                if (paused) {
                    paused = false;
                    log.info("{} API resumed", service);
                }
                if (status == 404 || parsed != null) ratePause = 0;
                if (status == 404) return null;
                if (parsed != null) return parsed;
                serverFailure(status);
            }
        }
        throw new CosmoPublicApi.Unavailable();
    }

    private void checkAvailable() {
        if (!enabled || (paused && clock.millis() < pausedUntil)) throw new CosmoPublicApi.Unavailable();
    }

    private void serverFailure(Integer status) {
        if (++failures >= 5 || paused) {
            retryPause = retryPause == 0 ? INITIAL_PAUSE : Math.min(MAX_PAUSE, retryPause * 2);
            pause(retryPause, status);
        }
    }

    private void pause(long duration, Integer status) {
        pausedUntil = clock.millis() + duration;
        if (!paused) {
            log.warn("{} API paused (status={}, retry in {})",
                    service, status == null ? "timeout/error" : status, formatDuration(duration));
        }
        paused = true;
    }

    private static String formatDuration(long durationMs) {
        if (durationMs <= 0) return "0s";
        long seconds = Math.max(1L, TimeUnit.MILLISECONDS.toSeconds(durationMs));
        if (seconds >= 3600 && seconds % 3600 == 0) return (seconds / 3600) + "h";
        if (seconds >= 60 && seconds % 60 == 0) return (seconds / 60) + "m";
        return seconds + "s";
    }

    private long retryAfter(String value) {
        try {
            long seconds = Long.parseLong(value.strip());
            return Math.min(Long.MAX_VALUE - clock.millis(),
                    TimeUnit.SECONDS.toMillis(seconds < 0 ? 1 : seconds));
        } catch (NumberFormatException ignored) {
            try {
                long delay = ZonedDateTime.parse(value.strip(), DateTimeFormatter.RFC_1123_DATE_TIME)
                        .toInstant().toEpochMilli() - clock.millis();
                return delay < 0 ? 1000 : delay;
            } catch (DateTimeParseException invalid) {
                ratePause = ratePause == 0 ? INITIAL_RATE_PAUSE : Math.min(MAX_RATE_PAUSE, ratePause * 2);
                return ratePause;
            }
        }
    }

    boolean paused() {
        return paused && clock.millis() < pausedUntil;
    }
}
