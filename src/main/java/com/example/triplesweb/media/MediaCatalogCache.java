package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.text.NumberFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
 * <p>{@code getOrLoad}는 TTL이 지난 항목을 바로 돌려주고 백그라운드에서 다시 계산한다(stale-while-revalidate).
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

    public String revision() {
        return generation.revision;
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

    /** Returns the current entry while refreshing missing, empty or expired data in the background. */
    public List<MediaDto> getAndRefresh(String key, Supplier<List<MediaDto>> loader) {
        loaders.put(key, loader);
        Generation current = generation;
        Entry entry = current.entries.get(key);
        if (entry == null || entry.videos().isEmpty() || !fresh(entry)) {
            refreshInBackground(current, key, loader, entry != null && entry.videos().isEmpty());
        }
        return entry == null ? List.of() : entry.videos();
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
        Supplier<List<MediaDto>> allLoader = loaders.get("all");
        if (allLoader != null) {
            refreshInBackground(next, "all", allLoader, false);
        }
        for (var item : loaders.entrySet()) {
            if ("all".equals(item.getKey())) continue;
            refreshInBackground(next, item.getKey(), item.getValue(), false);
        }
        for (var item : textLoaders.entrySet()) {
            refreshText(next, item.getKey(), item.getValue());
        }
    }

    /** 캐시에 올라와 있는 목록의 조회수만 바로 바꾼다. 다음 화면이 전체 재조회를 기다리지 않는다. */
    public void applyViewCounts(Map<String, Long> counts) {
        if (counts == null || counts.isEmpty()) return;
        NumberFormat format = NumberFormat.getInstance();
        Generation current = generation;
        for (Entry entry : current.entries.values()) {
            for (MediaDto video : entry.videos()) {
                if (video.isSocial() || video.getYoutubeId() == null) continue;
                Long views = counts.get(video.getYoutubeId());
                if (views == null || views.equals(video.getViews())) continue;
                video.setViews(views);
                video.setViewCountFmt(format.format(views));
            }
        }
    }

    /**
     * 조회수·외부 동기화 등 백그라운드 갱신용.
     * 기존 스냅샷을 비우지 않고 백그라운드에서 새 값을 계산해 교체하므로,
     * 갱신 중 들어오는 요청도 콜드 미스 없이 즉시 응답한다.
     * 갱신 도중 관리자 쓰기로 {@link #evict()}가 일어나면 이전 세대의 결과는 버린다.
     */
    public void refreshAllInBackground() {
        Generation current = generation;
        Supplier<List<MediaDto>> allLoader = loaders.get("all");
        if (allLoader != null) {
            refreshInBackground(current, "all", allLoader, true);
        }
        for (var item : loaders.entrySet()) {
            if ("all".equals(item.getKey())) continue;
            refreshInBackground(current, item.getKey(), item.getValue(), true);
        }
        for (var item : textLoaders.entrySet()) {
            refreshText(current, item.getKey(), item.getValue());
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
        java.util.concurrent.CompletableFuture<List<MediaDto>> existing = target.inFlight.get(key);
        if (existing != null) {
            try {
                return existing.join();
            } catch (RuntimeException ignored) {
                // 백그라운드 적재가 실패했으면 요청 스레드가 직접 다시 적재한다.
            }
        }
        return target.entries.compute(key, (ignored, cached) -> fresh(cached) ? cached
                : new Entry(List.copyOf(loader.get()), clock.getAsLong() + TTL_MS)).videos();
    }

    private void refreshInBackground(Generation target, String key, Supplier<List<MediaDto>> loader) {
        refreshInBackground(target, key, loader, false);
    }

    private void refreshInBackground(Generation target, String key, Supplier<List<MediaDto>> loader, boolean force) {
        if (!target.refreshing.add(key)) return;
        try {
            refresher.execute(() -> {
                java.util.concurrent.CompletableFuture<List<MediaDto>> future = null;
                try {
                    if (generation != target) return;
                    Entry cached = target.entries.get(key);
                    if (force || !fresh(cached)) {
                        future = new java.util.concurrent.CompletableFuture<>();
                        target.inFlight.put(key, future);
                        // DB 조회는 맵 버킷 락 밖에서 수행해 읽기 요청이 블로킹되지 않게 한다.
                        List<MediaDto> loaded = List.copyOf(loader.get());
                        long expiresAt = clock.getAsLong() + TTL_MS;
                        if (generation == target) {
                            target.entries.put(key, new Entry(loaded, expiresAt));
                        }
                        future.complete(loaded);
                    }
                } catch (RuntimeException ex) {
                    log.warn("미디어 카탈로그 백그라운드 갱신 실패: {}", key, ex);
                    if (future != null) future.completeExceptionally(ex);
                } finally {
                    if (future != null) target.inFlight.remove(key, future);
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
        final String revision = UUID.randomUUID().toString();
        final ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();
        final ConcurrentHashMap<String, java.util.concurrent.CompletableFuture<List<MediaDto>>> inFlight = new ConcurrentHashMap<>();
        final ConcurrentHashMap<String, TextEntry> texts = new ConcurrentHashMap<>();
        final Set<String> refreshing = ConcurrentHashMap.newKeySet();
    }

    private record Entry(List<MediaDto> videos, long expiresAt) {}

    private record TextEntry(String value, long expiresAt) {}
}
