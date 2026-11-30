package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** Stores the full catalog and the bounded set of official tabs. */
@Component
public class MediaCatalogCache {
    private static final long TTL_MS = 60_000L;
    private volatile ConcurrentHashMap<String, Entry> entries = new ConcurrentHashMap<>();

    public List<MediaDto> getOrLoad(String key, Supplier<List<MediaDto>> loader) {
        var current = entries;
        Entry entry = current.get(key);
        if (fresh(entry)) return entry.videos();
        return current.compute(key, (ignored, cached) -> fresh(cached) ? cached
                : new Entry(List.copyOf(loader.get()), System.currentTimeMillis() + TTL_MS)).videos();
    }

    public void evict() {
        entries = new ConcurrentHashMap<>();
    }

    public void evictAfterCommit() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            evict();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                evict();
            }
        });
    }

    private static boolean fresh(Entry entry) {
        return entry != null && System.currentTimeMillis() < entry.expiresAt();
    }

    private record Entry(List<MediaDto> videos, long expiresAt) {}
}
