package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class MediaCatalogCacheTest {
    @Test
    void dropsTextSnapshotsWhenTheCatalogChanges() {
        var cache = new MediaCatalogCache();
        assertThat(cache.getOrLoadText("pick", () -> "one")).isEqualTo("one");
        assertThat(cache.getOrLoadText("pick", () -> "two")).isEqualTo("one");
        cache.evict();
        assertThat(cache.getOrLoadText("pick", () -> "two")).isEqualTo("two");
    }

    @Test
    void dropsFullAndPerTabSnapshotsWhenTheCatalogChanges() {
        var cache = new MediaCatalogCache();
        var original = List.of(MediaDto.builder().youtubeId("original").build());
        var updated = List.of(MediaDto.builder().youtubeId("updated").build());

        assertThat(cache.getOrLoad("all", () -> original)).isEqualTo(original);
        assertThat(cache.getOrLoad("signal", () -> original)).isEqualTo(original);
        assertThat(cache.getOrLoad("signal", () -> updated)).isEqualTo(original);

        cache.evict();

        assertThat(cache.getOrLoad("all", () -> updated)).isEqualTo(updated);
        assertThat(cache.getOrLoad("signal", () -> updated)).isEqualTo(updated);
    }

    @Test
    void aReadStartedBeforeEvictionCannotRepopulateTheNewSnapshot() throws Exception {
        var cache = new MediaCatalogCache();
        var oldReadStarted = new CountDownLatch(1);
        var commitFinished = new CountDownLatch(1);
        var executor = Executors.newSingleThreadExecutor();
        try {
            var oldRead = executor.submit(() -> cache.getOrLoad("mv", () -> {
                oldReadStarted.countDown();
                try {
                    assertThat(commitFinished.await(5, TimeUnit.SECONDS)).isTrue();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                }
                return List.of(MediaDto.builder().youtubeId("old").build());
            }));
            assertThat(oldReadStarted.await(5, TimeUnit.SECONDS)).isTrue();
            cache.evict();
            commitFinished.countDown();
            oldRead.get(5, TimeUnit.SECONDS);

            assertThat(cache.getOrLoad("mv", () -> List.of(MediaDto.builder().youtubeId("new").build())))
                    .extracting(MediaDto::getYoutubeId).containsExactly("new");
        } finally {
            executor.shutdownNow();
        }
    }

    /** 백그라운드 작업을 쌓아 두었다가 테스트가 직접 실행한다. */
    private static final class ManualExecutor implements Executor {
        final ArrayDeque<Runnable> tasks = new ArrayDeque<>();

        @Override
        public void execute(Runnable task) {
            tasks.add(task);
        }

        void runAll() {
            Runnable task;
            while ((task = tasks.poll()) != null) task.run();
        }
    }

    private static List<MediaDto> videos(String id) {
        return List.of(MediaDto.builder().youtubeId(id).build());
    }

    @Test
    void nonBlockingReadRefreshesMissesEmptyEntriesAndExpiredEntries() {
        var clock = new AtomicLong(1_000);
        var executor = new ManualExecutor();
        var cache = new MediaCatalogCache(clock::get, executor);
        var loads = new AtomicInteger();
        java.util.function.Supplier<List<MediaDto>> loader = () -> switch (loads.incrementAndGet()) {
            case 1 -> List.of();
            case 2 -> videos("v1");
            default -> videos("v2");
        };
        assertThat(cache.getAndRefresh("all", loader)).isEmpty();
        assertThat(cache.getAndRefresh("all", loader)).isEmpty();
        assertThat(executor.tasks).hasSize(1);
        assertThat(loads).hasValue(0);
        executor.runAll();

        assertThat(cache.getAndRefresh("all", loader)).isEmpty();
        assertThat(executor.tasks).hasSize(1);
        executor.runAll();
        var v1 = cache.getAndRefresh("all", loader);
        assertThat(v1).extracting(MediaDto::getYoutubeId).containsExactly("v1");
        assertThat(executor.tasks).isEmpty();

        clock.addAndGet(MediaCatalogCache.TTL_MS);
        assertThat(cache.getAndRefresh("all", loader)).isSameAs(v1);
        assertThat(executor.tasks).hasSize(1);
        executor.runAll();
        assertThat(cache.getAndRefresh("all", loader)).extracting(MediaDto::getYoutubeId).containsExactly("v2");

        cache.evictAndWarm();
        assertThat(cache.getAndRefresh("all", loader)).isEmpty();
        assertThat(executor.tasks).hasSize(1);
        executor.runAll();
        assertThat(cache.getAndRefresh("all", loader)).extracting(MediaDto::getYoutubeId).containsExactly("v2");
    }

    @Test
    void expiredEntryIsServedImmediatelyWhileRefreshingInBackground() {
        var clock = new AtomicLong(1_000);
        var executor = new ManualExecutor();
        var cache = new MediaCatalogCache(clock::get, executor);
        var loads = new AtomicInteger();
        java.util.function.Supplier<List<MediaDto>> loader = () -> videos("v" + loads.incrementAndGet());

        assertThat(cache.getOrLoad("mv", loader)).extracting(MediaDto::getYoutubeId).containsExactly("v1");
        clock.addAndGet(MediaCatalogCache.TTL_MS + 1);

        assertThat(cache.getOrLoad("mv", loader)).extracting(MediaDto::getYoutubeId).containsExactly("v1");
        assertThat(cache.getOrLoad("mv", loader)).extracting(MediaDto::getYoutubeId).containsExactly("v1");
        assertThat(executor.tasks).hasSize(1);
        assertThat(loads).hasValue(1);

        executor.runAll();

        assertThat(loads).hasValue(2);
        assertThat(cache.getOrLoad("mv", loader)).extracting(MediaDto::getYoutubeId).containsExactly("v2");
        assertThat(executor.tasks).isEmpty();
    }

    @Test
    void entryOlderThanMaxStaleIsReloadedSynchronously() {
        var clock = new AtomicLong(1_000);
        var executor = new ManualExecutor();
        var cache = new MediaCatalogCache(clock::get, executor);
        cache.getOrLoad("mv", () -> videos("old"));
        clock.addAndGet(MediaCatalogCache.TTL_MS + MediaCatalogCache.MAX_STALE_MS + 1);

        assertThat(cache.getOrLoad("mv", () -> videos("new")))
                .extracting(MediaDto::getYoutubeId).containsExactly("new");
        assertThat(executor.tasks).isEmpty();
    }

    @Test
    void evictionNeverServesTheStaleValueEvenWhenTheEntryIsOnlyExpired() {
        var clock = new AtomicLong(1_000);
        var executor = new ManualExecutor();
        var cache = new MediaCatalogCache(clock::get, executor);
        cache.getOrLoad("all", () -> videos("before-edit"));
        clock.addAndGet(MediaCatalogCache.TTL_MS + 1);

        cache.evict();

        assertThat(cache.getOrLoad("all", () -> videos("after-edit")))
                .extracting(MediaDto::getYoutubeId).containsExactly("after-edit");
    }

    @Test
    void evictAndWarmRefillsUsedKeysFromTheNewData() {
        var clock = new AtomicLong(1_000);
        var executor = new ManualExecutor();
        var cache = new MediaCatalogCache(clock::get, executor);
        var source = new java.util.concurrent.atomic.AtomicReference<>("before");
        cache.getOrLoad("signal", () -> videos(source.get()));

        source.set("after");
        cache.evictAndWarm();
        assertThat(executor.tasks).hasSize(1);
        executor.runAll();

        assertThat(cache.getOrLoad("signal", () -> videos("unexpected-reload")))
                .extracting(MediaDto::getYoutubeId).containsExactly("after");
    }

    @Test
    void aRefreshStartedBeforeEvictionCannotRepopulateTheNewSnapshot() {
        var clock = new AtomicLong(1_000);
        var executor = new ManualExecutor();
        var cache = new MediaCatalogCache(clock::get, executor);
        cache.getOrLoad("mv", () -> videos("old"));
        clock.addAndGet(MediaCatalogCache.TTL_MS + 1);
        cache.getOrLoad("mv", () -> videos("stale-refresh"));
        assertThat(executor.tasks).hasSize(1);

        cache.evict();
        executor.runAll();

        assertThat(cache.getOrLoad("mv", () -> videos("fresh")))
                .extracting(MediaDto::getYoutubeId).containsExactly("fresh");
    }

    @Test
    void aFailedBackgroundRefreshKeepsServingTheOldValueAndRetries() {
        var clock = new AtomicLong(1_000);
        var executor = new ManualExecutor();
        var cache = new MediaCatalogCache(clock::get, executor);
        cache.getOrLoad("mv", () -> videos("old"));
        clock.addAndGet(MediaCatalogCache.TTL_MS + 1);

        cache.getOrLoad("mv", () -> { throw new IllegalStateException("db down"); });
        executor.runAll();

        assertThat(cache.getOrLoad("mv", () -> videos("recovered")))
                .extracting(MediaDto::getYoutubeId).containsExactly("old");
        executor.runAll();
        assertThat(cache.getOrLoad("mv", () -> videos("unused")))
                .extracting(MediaDto::getYoutubeId).containsExactly("recovered");
    }

    @Test
    void backgroundRefreshKeepsServingCurrentSnapshotWithoutColdMiss() {
        var clock = new AtomicLong(1_000);
        var executor = new ManualExecutor();
        var cache = new MediaCatalogCache(clock::get, executor);
        var source = new java.util.concurrent.atomic.AtomicReference<>("v1");

        assertThat(cache.getOrLoad("all", () -> videos(source.get())))
                .extracting(MediaDto::getYoutubeId).containsExactly("v1");

        source.set("v2");
        cache.refreshAllInBackground();
        assertThat(executor.tasks).hasSize(1);

        // 백그라운드 갱신이 끝나기 전에도 콜드 미스 없이 기존 스냅샷을 즉시 반환한다.
        assertThat(cache.getOrLoad("all", () -> videos("unexpected-sync-load")))
                .extracting(MediaDto::getYoutubeId).containsExactly("v1");

        executor.runAll();
        assertThat(cache.getOrLoad("all", () -> videos("unexpected-sync-load")))
                .extracting(MediaDto::getYoutubeId).containsExactly("v2");
    }

    @Test
    void backgroundRefreshResultIsDiscardedWhenAdminEvictHappensInFlight() {
        var clock = new AtomicLong(1_000);
        var executor = new ManualExecutor();
        var cache = new MediaCatalogCache(clock::get, executor);
        var source = new java.util.concurrent.atomic.AtomicReference<>("v1");
        cache.getOrLoad("all", () -> videos(source.get()));

        source.set("stale-bg");
        cache.refreshAllInBackground();
        assertThat(executor.tasks).hasSize(1);

        // 관리자 수정으로 즉시 evict
        cache.evict();
        executor.runAll();

        // 이전 세대의 백그라운드 결과는 새 세대에 들어가지 않는다.
        assertThat(cache.getOrLoad("all", () -> videos("admin-edit")))
                .extracting(MediaDto::getYoutubeId).containsExactly("admin-edit");
    }
}
