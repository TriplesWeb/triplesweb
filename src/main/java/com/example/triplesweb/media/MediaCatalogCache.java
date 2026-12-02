package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.LongSupplier;
import java.util.function.Supplier;

/**
 * Stores the full catalog and the bounded set of official tabs.
 *
 * <p>TTL이 지난 항목은 이전 값을 바로 돌려주고 백그라운드에서 다시 계산한다(stale-while-revalidate).
 * 이전 값은 {@link #MAX_STALE_MS}까지만 쓰며, 그보다 오래되면 요청 스레드가 직접 다시 계산한다.
 * 데이터를 바꾸는 쓰기는 {@link #evict()} 또는 {@link #evictAndWarm()}으로 스냅샷을 즉시 버리므로
 * 관리자 수정은 stale 값 없이 바로 반영된다.
 */
@Component
public class MediaCatalogCache {
    private static final Logger log = LoggerFactory.getLogger(MediaCatalogCache.class);
    static final long TTL_MS = 60_000L;
    static final long MAX_STALE_MS = 15 * 60_000L;

    private final LongSupplier clock;
    private final Executor refresher;
    /** 마지막으로 쓰인 로더. 무효화 뒤 미리 다시 채울 때 쓴다. */
    private final ConcurrentHashMap<String, Supplier<List<MediaDto>>> loaders = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, Supplier<String>> textLoaders = new ConcurrentHashMap<>();
    private volatile Generation generation = new Generation();

    public MediaCatalogCache() {
        this(System::currentTimeMillis, backgroundExecutor());
    }

    MediaCatalogCache(LongSupplier clock, Executor refresher) {
        this.clock = clock;
        this.refresher = refresher;
    }

    public List<MediaDto> getOrLoad(String key, Supplier<List<MediaDto>> loader) {
        loaders.put(key, loader);
        Generation current = generation;
        Entry entry = current.entries.get(key);
        long now = clock.getAsLong();
        if (entry != null) {
            if (now < entry.expiresAt()) return entry.videos();
            if (now < entry.expiresAt() + MAX_STALE_MS) {
                refreshInBackground(current, key, loader);
                return entry.videos();
            }
        }
        return load(current, key, loader);
    }

    /** 재생목록처럼 만들어 둔 문자열을 목록 스냅샷과 같이 버린다. */
    public String getOrLoadText(String key, Supplier<String> loader) {
        textLoaders.put(key, loader);
        Generation current = generation;
        TextEntry entry = current.texts.get(key);
        long now = clock.getAsLong();
        if (entry != null) {
            if (now < entry.expiresAt()) return entry.value();
            if (now < entry.expiresAt() + MAX_STALE_MS) {
                refreshText(current, key, loader);
                return entry.value();
            }
        }
        return current.texts.compute(key, (ignored, cached) -> fresh(cached)
                ? cached : new TextEntry(loader.get(), clock.getAsLong() + TTL_MS)).value();
    }

    /** 스냅샷을 즉시 버린다. 다음 읽기는 새로 계산한다. */
    public void evict() {
        generation = new Generation();
    }

    /** 스냅샷을 즉시 버리고, 방금까지 쓰이던 항목을 백그라운드에서 다시 채운다. 커밋 뒤에 호출한다. */
    public void evictAndWarm() {
        Generation next = new Generation();
        generation = next;
        for (var item : loaders.entrySet()) {
            refreshInBackground(next, item.getKey(), item.getValue());
        }
        for (var item : textLoaders.entrySet()) {
            refreshText(next, item.getKey(), item.getValue());
        }
    }

    public void evictAfterCommit() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evictAndWarm();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                evictAndWarm();
            }
        });
    }

    private List<MediaDto> load(Generation target, String key, Supplier<List<MediaDto>> loader) {
        return target.entries.compute(key, (ignored, cached) -> fresh(cached) ? cached
                : new Entry(List.copyOf(loader.get()), clock.getAsLong() + TTL_MS)).videos();
    }

    private void refreshInBackground(Generation target, String key, Supplier<List<MediaDto>> loader) {
        if (!target.refreshing.add(key)) return;
        try {
            refresher.execute(() -> {
                try {
                    // 만료된 항목만 다시 계산한다. 그 사이 다른 스레드가 채웠다면 그대로 둔다.
                    Entry cached = target.entries.get(key);
                    if (!fresh(cached)) {
                        target.entries.compute(key, (ignored, current) -> fresh(current) ? current
                                : new Entry(List.copyOf(loader.get()), clock.getAsLong() + TTL_MS));
                    }
                } catch (RuntimeException ex) {
                    log.warn("미디어 카탈로그 백그라운드 갱신 실패: {}", key, ex);
                } finally {
                    target.refreshing.remove(key);
                }
            });
        } catch (RuntimeException rejected) {
            target.refreshing.remove(key);
        }
    }

    private void refreshText(Generation target, String key, Supplier<String> loader) {
        String token = "text:" + key;
        if (!target.refreshing.add(token)) return;
        try {
            refresher.execute(() -> {
                try {
                    TextEntry cached = target.texts.get(key);
                    if (!fresh(cached)) {
                        target.texts.compute(key, (ignored, current) -> fresh(current) ? current
                                : new TextEntry(loader.get(), clock.getAsLong() + TTL_MS));
                    }
                } catch (RuntimeException ex) {
                    log.warn("미디어 카탈로그 백그라운드 갱신 실패: {}", key, ex);
                } finally {
                    target.refreshing.remove(token);
                }
            });
        } catch (RuntimeException rejected) {
            target.refreshing.remove(token);
        }
    }

    private boolean fresh(Entry entry) {
        return entry != null && clock.getAsLong() < entry.expiresAt();
    }

    private boolean fresh(TextEntry entry) {
        return entry != null && clock.getAsLong() < entry.expiresAt();
    }

    private static Executor backgroundExecutor() {
        var executor = new ThreadPoolExecutor(0, 1, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), runnable -> {
            Thread thread = new Thread(runnable, "media-catalog-refresh");
            thread.setDaemon(true);
            thread.setPriority(Thread.MIN_PRIORITY);
            return thread;
        });
        return executor;
    }

    private static final class Generation {
        final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
        final ConcurrentHashMap<String, TextEntry> texts = new ConcurrentHashMap<>();
        final Set<String> refreshing = ConcurrentHashMap.newKeySet();
    }

    private record Entry(List<MediaDto> videos, long expiresAt) {}

    private record TextEntry(String value, long expiresAt) {}
}
