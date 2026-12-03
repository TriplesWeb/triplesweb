package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.media.MediaCatalogCache;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Modifier;
import java.util.AbstractList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MediaServiceTabIndexTest {
    @Test
    void overlappingRequestsKeepEachTabIndexWithItsCatalog() throws Exception {
        MediaDto removed = MediaDto.builder().tab("signal").youtubeId("old").build();
        MediaDto first = MediaDto.builder().tab("signal").youtubeId("first").build();
        MediaDto second = MediaDto.builder().tab("signal").youtubeId("second").build();
        CountDownLatch buildingOldIndex = new CountDownLatch(1);
        CountDownLatch finishOldIndex = new CountDownLatch(1);
        List<MediaDto> oldCatalog = new AbstractList<>() {
            @Override
            public MediaDto get(int index) {
                buildingOldIndex.countDown();
                try {
                    if (!finishOldIndex.await(10, TimeUnit.SECONDS)) {
                        throw new AssertionError("Timed out waiting to resume the old index build");
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    throw new AssertionError(e);
                }
                return removed;
            }

            @Override
            public int size() {
                return 1;
            }
        };
        List<MediaDto> newCatalog = List.of(first, second);
        MediaCatalogCache cache = mock(MediaCatalogCache.class);
        when(cache.getOrLoad(eq("all"), any())).thenReturn(oldCatalog, newCatalog);
        MediaService media = new MediaService(null, null, null, null, null, cache);
        var executor = Executors.newSingleThreadExecutor();
        try {
            var oldRequest = executor.submit(() -> media.allByTab("signal"));
            assertThat(buildingOldIndex.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(media.allByTab("signal")).containsExactly(first, second);
            finishOldIndex.countDown();
            assertThat(oldRequest.get(10, TimeUnit.SECONDS)).containsExactly(removed);
            assertThat(media.allByTab("signal")).containsExactly(first, second);
            assertThat(media.allByTab("signal")).containsExactly(first, second);
        } finally {
            finishOldIndex.countDown();
            executor.shutdownNow();
        }

        // Guard the publication itself without scheduling between individual field writes.
        assertThat(Arrays.stream(MediaService.class.getDeclaredFields())
                .filter(field -> Modifier.isVolatile(field.getModifiers()))
                .filter(field -> field.getName().startsWith("tabIndex"))
                .toList()).singleElement().satisfies(field -> assertThat(field.getType().isRecord()).isTrue());
    }
}
