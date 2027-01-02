package com.example.triplesweb.web;

import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.function.LongSupplier;

import static java.util.concurrent.TimeUnit.NANOSECONDS;

public final class FixedWindowRateLimiter {
    private final long windowNanos;
    private final int requestLimit;
    private final int maxClients;
    private final LongSupplier clock;
    private final LinkedHashMap<String, Window> windows = new LinkedHashMap<>();

    public FixedWindowRateLimiter(Duration window, int requestLimit, int maxClients, LongSupplier clock) {
        if (window == null || window.isZero() || window.isNegative() || requestLimit <= 0 || maxClients <= 0) {
            throw new IllegalArgumentException("Rate limits must be positive");
        }
        this.windowNanos = window.toNanos();
        this.requestLimit = requestLimit;
        this.maxClients = maxClients;
        this.clock = clock;
    }

    public synchronized long reserve(String key) {
        long now = clock.getAsLong();
        var oldest = windows.values().iterator();
        while (oldest.hasNext() && now - oldest.next().started >= windowNanos) {
            oldest.remove();
        }
        Window window = windows.get(key);
        if (window == null) {
            if (windows.size() >= maxClients) {
                var first = windows.keySet().iterator();
                first.next();
                first.remove();
            }
            window = new Window(now);
            windows.put(key, window);
        }
        if (window.count >= requestLimit) {
            return NANOSECONDS.toSeconds(windowNanos - (now - window.started) - 1) + 1;
        }
        window.count++;
        return 0;
    }

    public synchronized void clear(String key) {
        windows.remove(key);
    }

    private static final class Window {
        private final long started;
        private int count;

        private Window(long started) {
            this.started = started;
        }
    }
}
