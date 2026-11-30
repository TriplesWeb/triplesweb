package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;

class MediaCatalogCacheTest {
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
}
