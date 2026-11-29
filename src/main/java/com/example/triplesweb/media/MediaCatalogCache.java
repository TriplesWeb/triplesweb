package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import org.springframework.stereotype.Component;

import java.util.List;

/** 공식 미디어 전체 목록을 잠시 보관한다. 저장·동기화 뒤에는 비운다. */
@Component
public class MediaCatalogCache {
    static final long TTL_MS = 60_000L;

    private volatile List<MediaDto> videos = List.of();
    private volatile long storedAt;
    private volatile boolean present;

    public List<MediaDto> get() {
        if (!present || System.currentTimeMillis() - storedAt > TTL_MS) return null;
        return videos;
    }

    public void put(List<MediaDto> loaded) {
        videos = loaded == null ? List.of() : List.copyOf(loaded);
        storedAt = System.currentTimeMillis();
        present = true;
    }

    public void evict() {
        present = false;
        videos = List.of();
    }
}
