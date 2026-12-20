package com.example.triplesweb.infra;

import com.example.triplesweb.repository.YoutubeQuotaStateRepository;
import com.example.triplesweb.repository.YoutubeQuotaStateRepository.Counts;
import com.example.triplesweb.repository.YoutubeQuotaStateRepository.Row;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.sql.init.dependency.DependsOnDatabaseInitialization;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import java.util.NavigableMap;
import java.util.TreeMap;
import java.util.concurrent.locks.ReentrantLock;

@Component
@DependsOnDatabaseInitialization
public class YoutubeQuotaLedger {
    private static final Logger log = LoggerFactory.getLogger(YoutubeQuotaLedger.class);
    private static final int RETENTION_DAYS = 7;

    private static class Day {
        Counts saved = Counts.ZERO;
        Counts pending = Counts.ZERO;
        Instant lastSlice;
        Instant pendingSlice;
        Instant pendingPause;

        boolean dirty() {
            return !Counts.ZERO.equals(pending) || pendingSlice != null || pendingPause != null;
        }
    }

    private final Clock clock;
    private final YoutubeQuotaStateRepository repository;
    // IO is serialized separately so a slow DB never holds the monitor used by quota admission.
    private final ReentrantLock writes = new ReentrantLock();
    private final NavigableMap<LocalDate, Day> days = new TreeMap<>();
    private LocalDate restoredDay;
    private Instant pausedUntil;
    private volatile Status status = new Status(false, null, 0);
    private LocalDate refreshDay;

    public record Status(boolean restored, Instant lastSavedAt, int saveFailures) {}

    public YoutubeQuotaLedger(Clock clock, YoutubeQuotaStateRepository repository) {
        this.clock = clock;
        this.repository = repository;
    }

    @PostConstruct
    void restore() {
        LocalDate today = day(clock.instant());
        try {
            for (Row row : repository.loadSince(today.minusDays(RETENTION_DAYS))) {
                observe(row);
                if (row.day().equals(today)) {
                    restoredDay = today;
                    status = new Status(true, row.updatedAt(), 0);
                }
            }
        } catch (RuntimeException error) {
            log.warn("YouTube quota state restore failed ({})", error.getClass().getSimpleName());
        }
    }

    public Status status() {
        return status;
    }

    synchronized boolean restored(LocalDate day) {
        return day.equals(restoredDay);
    }

    synchronized Counts counts(LocalDate date) {
        Day day = days.get(date);
        return day == null ? Counts.ZERO : day.saved.plus(day.pending);
    }

    synchronized void charge(LocalDate date, String endpoint, int units, boolean liveView) {
        Counts counts = new Counts(
                "search.list".equals(endpoint) ? units : 0,
                "videos.list".equals(endpoint) ? units : 0,
                "channels.list".equals(endpoint) ? units : 0,
                "playlistItems.list".equals(endpoint) ? units : 0,
                "unknown".equals(endpoint) ? units : 0,
                liveView ? units : 0, 0);
        Day day = state(date);
        day.pending = day.pending.plus(counts);
    }

    public synchronized void completeSlice(Instant slot) {
        Day day = state(day(slot));
        day.pending = day.pending.plus(new Counts(0, 0, 0, 0, 0, 0, 1));
    }

    public int completedSlices(Instant now) {
        return counts(day(now)).slices();
    }

    synchronized Instant pausedUntil() {
        return pausedUntil;
    }

    void pause(Instant now, Instant until) {
        LocalDate date = day(now);
        synchronized (this) {
            if (pausedUntil != null && !until.isAfter(pausedUntil)) return;
            pausedUntil = until;
            if (repository == null) return;
            state(date).pendingPause = until;
        }
        writes.lock();
        try {
            Instant pause;
            synchronized (this) {
                pause = state(date).pendingPause;
            }
            if (pause != null) save(new Row(date, Counts.ZERO, null, pause, clock.instant()));
        } finally {
            writes.unlock();
        }
    }

    public boolean claimSlice(Instant slot, Instant now) {
        // KST slots can straddle Pacific midnight. Their identity belongs to the day they start.
        LocalDate date = day(slot);
        synchronized (this) {
            Day day = state(date);
            if (day.lastSlice != null && !slot.isAfter(day.lastSlice)) return false;
            day.lastSlice = slot;
        }
        if (repository == null) return true;
        writes.lock();
        try {
            boolean claimed = repository.claimSlice(date, slot, now);
            if (claimed) savedAt(now);
            return claimed;
        } catch (RuntimeException error) {
            synchronized (this) {
                Day day = state(date);
                day.pendingSlice = later(day.pendingSlice, slot);
            }
            saveFailed(error);
            return true;
        } finally {
            writes.unlock();
        }
    }

    @Scheduled(fixedDelayString = "${media.sync.state-flush-ms:60000}",
            initialDelayString = "${media.sync.state-flush-ms:60000}")
    public void flush() {
        if (repository == null) return;
        writes.lock();
        try {
            LocalDate[] dirty;
            synchronized (this) {
                dirty = days.entrySet().stream().filter(entry -> entry.getValue().dirty())
                        .map(Map.Entry::getKey).toArray(LocalDate[]::new);
            }
            if (dirty.length != 0) {
                for (LocalDate date : dirty) flushDay(date);
            } else {
                refresh(refreshDay != null ? refreshDay : day(clock.instant()));
            }
        } finally {
            writes.unlock();
        }
    }

    @PreDestroy
    void flushOnShutdown() {
        writes.lock();
        try {
            LocalDate[] dates;
            synchronized (this) {
                dates = days.navigableKeySet().toArray(LocalDate[]::new);
            }
            for (LocalDate date : dates) flushDay(date);
        } finally {
            writes.unlock();
        }
    }

    private void flushDay(LocalDate date) {
        Row delta;
        synchronized (this) {
            Day day = state(date);
            if (!day.dirty()) return;
            delta = new Row(date, day.pending, day.pendingSlice, day.pendingPause, clock.instant());
        }
        save(delta);
    }

    private void save(Row delta) {
        if (repository == null) return;
        try {
            repository.add(delta);
        } catch (RuntimeException error) {
            saveFailed(error);
            return;
        }
        synchronized (this) {
            Day day = state(delta.day());
            day.pending = day.pending.minus(delta.counts());
            day.saved = day.saved.plus(delta.counts());
            if (delta.lastSlice() != null && delta.lastSlice().equals(day.pendingSlice)) day.pendingSlice = null;
            if (delta.pausedUntil() != null && delta.pausedUntil().equals(day.pendingPause)) day.pendingPause = null;
        }
        savedAt(delta.updatedAt());
        // Fetch committed totals after acknowledging the delta. A failed read must not replay a write.
        refresh(delta.day());
    }

    private void refresh(LocalDate date) {
        if (repository == null) return;
        try {
            Row row = repository.find(date);
            if (row != null) observe(row);
            refreshDay = null;
        } catch (RuntimeException error) {
            refreshDay = date;
            log.warn("YouTube quota state refresh failed ({})", error.getClass().getSimpleName());
        }
    }

    @Scheduled(cron = "0 5 0 * * *", zone = "America/Los_Angeles")
    public void prune() {
        if (repository == null) return;
        LocalDate cutoff = day(clock.instant()).minusDays(RETENTION_DAYS);
        writes.lock();
        try {
            synchronized (this) {
                days.headMap(cutoff, false).clear();
            }
            repository.deleteBefore(cutoff);
        } catch (RuntimeException error) {
            log.warn("YouTube quota state cleanup failed ({})", error.getClass().getSimpleName());
        } finally {
            writes.unlock();
        }
    }

    private synchronized void observe(Row row) {
        Day day = state(row.day());
        day.saved = row.counts();
        day.lastSlice = later(day.lastSlice, row.lastSlice());
        pausedUntil = later(pausedUntil, row.pausedUntil());
    }

    private Day state(LocalDate day) {
        return days.computeIfAbsent(day, ignored -> new Day());
    }

    private void savedAt(Instant now) {
        status = new Status(status.restored(), now, 0);
    }

    private void saveFailed(RuntimeException error) {
        status = new Status(status.restored(), status.lastSavedAt(), status.saveFailures() + 1);
        log.warn("YouTube quota state save failed ({})", error.getClass().getSimpleName());
    }

    private static Instant later(Instant first, Instant second) {
        return first == null || (second != null && second.isAfter(first)) ? second : first;
    }

    static LocalDate day(Instant now) {
        return now.atZone(YoutubeDataApiClient.PACIFIC).toLocalDate();
    }
}
