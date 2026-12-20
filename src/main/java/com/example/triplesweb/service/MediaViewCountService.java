package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeQuotaBudget.Work;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.repository.MediaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.text.NumberFormat;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * 유튜브 statistics의 조회수를 사이트 표시에 반영한다.
 * 화면에 나온 영상은 짧은 간격으로 다시 읽고, 나머지 목록은 50개씩 이어서 맞춘다.
 */
@Service
@RequiredArgsConstructor
public class MediaViewCountService {
    private static final int LIVE_LIMIT = 50;
    private static final long MIN_LIVE_MS = 120_000;
    private final MediaRepository mediaRepository;
    private final YoutubeDataApiClient youtube;
    private final PlatformTransactionManager transactionManager;
    private final MediaCatalogCache mediaCatalogCache;
    private final MediaSyncWindow syncWindow;
    private final Clock clock;
    private final ReentrantLock lock = new ReentrantLock();
    private final ConcurrentHashMap<String, Stamp> liveReads = new ConcurrentHashMap<>();
    private volatile long lastAttemptAt;
    private volatile int cursor;

    @Value("${media.views.refresh-ms:40000}")
    private long refreshMs;

    @Value("${media.views.batch-size:50}")
    private int batchSize;

    @Value("${media.views.live-ms:120000}")
    private long liveMs = MIN_LIVE_MS;

    @Scheduled(fixedDelayString = "${media.views.refresh-ms:40000}", initialDelayString = "${media.views.initial-delay-ms:20000}")
    public void scheduledRefresh() {
        refreshIfDue();
    }

    public void refreshIfDue() {
        if (syncWindow.isQuiet()) return;
        lock.lock();
        try {
            long now = clock.millis();
            if (refreshMs > 0 && now - lastAttemptAt < refreshMs) return;
            if (!youtube.viewRefreshAllowed()) {
                lastAttemptAt = clock.millis();
                return;
            }
            List<String> ids = nextBatch();
            if (ids.isEmpty()) {
                lastAttemptAt = clock.millis();
                return;
            }
            Map<String, YoutubeDataApiClient.LiveVideo> live = youtube.fetchLive(ids, Work.REFRESH);
            if (!live.isEmpty()) remember(live);
            if (!live.isEmpty()) apply(live);
            lastAttemptAt = clock.millis();
        } finally {
            lock.unlock();
        }
    }

    /** 지금 그릴 카드의 조회수를 유튜브 값으로 맞춘다. 같은 영상은 {@code liveMs} 안에서는 다시 부르지 않는다. */
    public void apply(Collection<MediaDto> videos) {
        if (videos == null || videos.isEmpty()) return;
        Map<String, Long> counts = readLive(idsOf(videos));
        paint(videos, counts);
    }

    /** 열려 있는 화면이 묻는 조회수. 저장된 영상만 유튜브에 묻고, 한 번에 50개까지다. */
    public List<ViewCount> published(Collection<String> requested) {
        List<String> ids = validIds(requested);
        if (ids.isEmpty()) return List.of();
        List<Media> stored = mediaRepository.findByYoutubeIdIn(ids);
        if (stored == null || stored.isEmpty()) return List.of();
        Map<String, Media> byId = new LinkedHashMap<>();
        for (Media media : stored) {
            if (!media.isSocial() && media.getYoutubeId() != null) byId.put(media.getYoutubeId(), media);
        }
        Map<String, Long> counts = readLive(byId.keySet());
        NumberFormat format = NumberFormat.getInstance();
        List<ViewCount> rows = new ArrayList<>();
        for (String id : ids) {
            Media media = byId.get(id);
            if (media == null) continue;
            Long views = counts.getOrDefault(id, media.getViewCount() == null ? 0L : media.getViewCount());
            rows.add(new ViewCount(id, views, format.format(views)));
        }
        return rows;
    }

    private Map<String, Long> readLive(Collection<String> youtubeIds) {
        List<String> ids = validIds(youtubeIds);
        if (ids.isEmpty() || syncWindow.isQuiet()) return Map.of();
        lock.lock();
        try {
            if (syncWindow.isQuiet() || youtube.dataQuotaPaused()) return Map.of();
            long now = clock.millis();
            List<String> stale = new ArrayList<>();
            for (String id : ids) {
                Stamp stamp = liveReads.get(id);
                if (stamp == null || now - stamp.at() >= Math.max(MIN_LIVE_MS, liveMs)) stale.add(id);
            }
            if (!stale.isEmpty() && youtube.liveViewAllowed()) {
                Map<String, YoutubeDataApiClient.LiveVideo> live = youtube.fetchLive(stale, Work.LIVE_VIEW);
                remember(live);
                long fetchedAt = clock.millis();
                for (String id : stale) {
                    if (live.containsKey(id) && live.get(id).viewCount() != null) continue;
                    Stamp previous = liveReads.get(id);
                    liveReads.put(id, new Stamp(previous == null ? null : previous.views(), fetchedAt));
                }
            }
            Map<String, Long> counts = new LinkedHashMap<>();
            for (String id : ids) {
                Stamp stamp = liveReads.get(id);
                if (stamp != null && stamp.views() != null) counts.put(id, stamp.views());
            }
            return counts;
        } finally {
            lock.unlock();
        }
    }

    private void remember(Map<String, YoutubeDataApiClient.LiveVideo> live) {
        long now = clock.millis();
        for (Map.Entry<String, YoutubeDataApiClient.LiveVideo> entry : live.entrySet()) {
            YoutubeDataApiClient.LiveVideo video = entry.getValue();
            if (entry.getKey() == null || video == null || video.viewCount() == null) continue;
            liveReads.put(entry.getKey(), new Stamp(video.viewCount(), now));
        }
    }

    private static List<String> idsOf(Collection<MediaDto> videos) {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (MediaDto video : videos) {
            if (video != null && !video.isSocial() && video.getYoutubeId() != null) ids.add(video.getYoutubeId());
        }
        return validIds(ids);
    }

    private static List<String> validIds(Collection<String> raw) {
        if (raw == null || raw.isEmpty()) return List.of();
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (String value : raw) {
            if (value == null) continue;
            String id = value.trim();
            if (id.matches("^[A-Za-z0-9_-]{11}$")) ids.add(id);
            if (ids.size() >= LIVE_LIMIT) break;
        }
        return List.copyOf(ids);
    }

    private static void paint(Collection<MediaDto> videos, Map<String, Long> counts) {
        if (counts.isEmpty()) return;
        NumberFormat format = NumberFormat.getInstance();
        for (MediaDto video : videos) {
            if (video == null || video.isSocial() || video.getYoutubeId() == null) continue;
            Long views = counts.get(video.getYoutubeId());
            if (views == null || views.equals(video.getViews())) continue;
            video.setViews(views);
            video.setViewCountFmt(format.format(views));
        }
    }

    private List<String> nextBatch() {
        List<String> stored = new TransactionTemplate(transactionManager).execute(status ->
                mediaRepository.findAllYoutubeIds());
        if (stored == null || stored.isEmpty()) return List.of();
        List<String> all = stored.stream().filter(id -> id != null && id.matches("^[A-Za-z0-9_-]{11}$")).toList();
        if (all.isEmpty()) return List.of();
        int size = all.size();
        int take = Math.min(Math.max(1, Math.min(batchSize, LIVE_LIMIT)), size);
        int start = Math.floorMod(cursor, size);
        List<String> batch = new ArrayList<>(take);
        for (int i = 0; i < take; i++) batch.add(all.get((start + i) % size));
        cursor = start + take;
        return batch;
    }

    private void apply(Map<String, YoutubeDataApiClient.LiveVideo> live) {
        Map<String, Long> counts = new LinkedHashMap<>();
        Boolean changed = new TransactionTemplate(transactionManager).execute(status -> {
            boolean updated = false;
            for (Media media : mediaRepository.findByYoutubeIdIn(live.keySet())) {
                if (media.isSocial()) continue;
                YoutubeDataApiClient.LiveVideo next = live.get(media.getYoutubeId());
                if (next == null) continue;
                if (next.viewCount() != null && !next.viewCount().equals(media.getViewCount())) {
                    media.setViewCount(next.viewCount());
                    counts.put(media.getYoutubeId(), next.viewCount());
                    updated = true;
                }
            }
            return updated;
        });
        if (!counts.isEmpty()) mediaCatalogCache.applyViewCounts(counts);
        if (Boolean.TRUE.equals(changed)) mediaCatalogCache.refreshAllInBackground();
    }

    public record ViewCount(String youtubeId, long views, String viewCountFmt) {}

    private record Stamp(Long views, long at) {}
}
