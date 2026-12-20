package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeQuotaBudget.Work;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.text.NumberFormat;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediaViewCountServiceTest {
    @Mock
    private MediaRepository mediaRepository;
    @Mock
    private YoutubeDataApiClient youtube;
    @Mock
    private PlatformTransactionManager transactionManager;
    @Mock
    private MediaCatalogCache mediaCatalogCache;

    @Test
    void socialStorageKeysNeverReachLiveOrPublishedYoutubeLookups() {
        var service = new MediaViewCountService(mediaRepository, youtube, transactionManager,
                mediaCatalogCache, activeWindow(), activeClock());
        String key = "tt:1234567890123456789";
        var social = MediaDto.builder().youtubeId(key).providerPostId("1234567890123456789").build();
        assertThat(service.published(List.of(key))).isEmpty();
        service.apply(List.of(social));
        assertThat(social.getViews()).isNull();
        verifyNoInteractions(youtube, mediaRepository, transactionManager, mediaCatalogCache);
    }

    @Test
    void refreshNeverSendsSocialStorageKeysToYoutube() {
        when(youtube.viewRefreshAllowed()).thenReturn(true);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(mediaRepository.findAllYoutubeIds()).thenReturn(List.of("tt:1234567890123456789", "abcdefghijk"));
        when(youtube.fetchLive(any(), eq(Work.REFRESH))).thenReturn(Map.of());
        MediaViewCountService service = new MediaViewCountService(mediaRepository, youtube, transactionManager,
                mediaCatalogCache, activeWindow(), activeClock());
        ReflectionTestUtils.setField(service, "refreshMs", 60_000L);
        ReflectionTestUtils.setField(service, "batchSize", 50);

        service.refreshIfDue();

        verify(youtube).fetchLive(eq(List.of("abcdefghijk")), eq(Work.REFRESH));
    }

    @Test
    void applyDoesNotWriteSocialRowsEvenIfTheyAreReturned() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        Media social = Media.builder().youtubeId("tt:1234567890123456789").providerPostId("1234567890123456789")
                .tab("shorts").mediaTitle("틱톡").mediaDur("").viewCount(0L).build();
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(social));
        MediaViewCountService service = new MediaViewCountService(mediaRepository, youtube, transactionManager,
                mediaCatalogCache, activeWindow(), activeClock());

        ReflectionTestUtils.invokeMethod(service, "apply", Map.of("tt:1234567890123456789",
                new YoutubeDataApiClient.LiveVideo(99L, "2026-12-20", "0:15")));

        assertThat(social.getViewCount()).isZero();
        verify(mediaCatalogCache, never()).applyViewCounts(any());
    }

    @Test
    void replacesStoredCountAndSkipsAnotherCallInsideTheInterval() {
        when(youtube.viewRefreshAllowed()).thenReturn(true);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        Media media = Media.builder()
                .youtubeId("abcdefghijk")
                .tab("mv")
                .mediaTitle("제목")
                .mediaDur("3:00")
                .viewCount(10L)
                .build();
        when(mediaRepository.findAllYoutubeIds()).thenReturn(List.of("abcdefghijk"));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(media));
        when(youtube.fetchLive(any(), eq(Work.REFRESH))).thenReturn(Map.of(
                "abcdefghijk", new YoutubeDataApiClient.LiveVideo(3456L, "2024-05-06", "4:02")));

        MediaViewCountService service = new MediaViewCountService(mediaRepository, youtube, transactionManager, mediaCatalogCache, activeWindow(), activeClock());
        ReflectionTestUtils.setField(service, "refreshMs", 60_000L);
        ReflectionTestUtils.setField(service, "batchSize", 50);

        service.refreshIfDue();
        service.refreshIfDue();

        assertThat(media.getViewCount()).isEqualTo(3456L);
        assertThat(media.getPublishedOn()).isNull();
        assertThat(media.getMediaDur()).isEqualTo("3:00");
        verify(youtube, times(1)).fetchLive(any(), eq(Work.REFRESH));
        verify(mediaCatalogCache).refreshAllInBackground();
    }

    @Test
    void keepsStoredCountWhenYoutubeHasNoNumber() {
        when(youtube.viewRefreshAllowed()).thenReturn(true);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        Media media = Media.builder()
                .youtubeId("abcdefghijk")
                .tab("signal")
                .mediaTitle("제목")
                .mediaDur("1:00")
                .viewCount(10L)
                .build();
        when(mediaRepository.findAllYoutubeIds()).thenReturn(List.of("abcdefghijk"));
        when(youtube.fetchLive(any(), eq(Work.REFRESH))).thenReturn(Map.of());

        MediaViewCountService service = new MediaViewCountService(mediaRepository, youtube, transactionManager, mediaCatalogCache, activeWindow(), activeClock());
        ReflectionTestUtils.setField(service, "refreshMs", 60_000L);
        ReflectionTestUtils.setField(service, "batchSize", 50);

        service.refreshIfDue();

        assertThat(media.getViewCount()).isEqualTo(10L);
    }

    @Test
    void refreshesAtMostFiftyIdsPerCycle() {
        when(youtube.viewRefreshAllowed()).thenReturn(true);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 51; i++) ids.add(String.format("%011d", i));
        when(mediaRepository.findAllYoutubeIds()).thenReturn(ids);
        when(youtube.fetchLive(any(), eq(Work.REFRESH))).thenReturn(Map.of());

        MediaViewCountService service = new MediaViewCountService(mediaRepository, youtube, transactionManager, mediaCatalogCache, activeWindow(), activeClock());
        ReflectionTestUtils.setField(service, "refreshMs", 0L);
        ReflectionTestUtils.setField(service, "batchSize", 50);

        service.refreshIfDue();
        service.refreshIfDue();

        ArgumentCaptor<Collection<String>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(youtube, times(2)).fetchLive(captor.capture(), eq(Work.REFRESH));
        assertThat(captor.getAllValues().get(0)).hasSize(50).contains(ids.get(0)).doesNotContain(ids.get(50));
        assertThat(captor.getAllValues().get(1)).hasSize(50).contains(ids.get(50));
    }

    @Test
    void paintsVisibleCardsFromYoutubeAndReusesThatRead() {
        when(youtube.liveViewAllowed()).thenReturn(true);
        Media media = Media.builder()
                .youtubeId("abcdefghijk")
                .tab("mv")
                .mediaTitle("제목")
                .mediaDur("3:11")
                .viewCount(10L)
                .build();
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(media));
        when(youtube.fetchLive(any(), any())).thenReturn(Map.of(
                "abcdefghijk", new YoutubeDataApiClient.LiveVideo(3456L, null, null)));

        MediaViewCountService service = new MediaViewCountService(mediaRepository, youtube, transactionManager, mediaCatalogCache, activeWindow(), activeClock());
        ReflectionTestUtils.setField(service, "liveMs", 120_000L);
        MediaDto card = MediaDto.builder().youtubeId("abcdefghijk").views(10L).viewCountFmt("10").build();

        service.apply(List.of(card));
        service.apply(List.of(card));
        assertThat(service.published(List.of("abcdefghijk"))).extracting(MediaViewCountService.ViewCount::views)
                .containsExactly(3456L);

        assertThat(card.getViews()).isEqualTo(3456L);
        assertThat(card.getViewCountFmt()).isEqualTo(NumberFormat.getInstance().format(3456L));
        assertThat(media.getViewCount()).isEqualTo(10L);
        verify(youtube, times(1)).fetchLive(any(), any());
        verifyNoInteractions(mediaCatalogCache, transactionManager);
    }

    @Test
    void doesNotAskYoutubeForIdsThatAreNotStored() {
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        MediaViewCountService service = new MediaViewCountService(mediaRepository, youtube, transactionManager, mediaCatalogCache, activeWindow(), activeClock());

        assertThat(service.published(List.of("not-an-id", "abcdefghijk"))).isEmpty();

        verify(youtube, never()).fetchLive(any(), any());
    }

    @Test
    void skipsYoutubeReadsWhileQuotaIsPaused() {
        MediaViewCountService service = new MediaViewCountService(mediaRepository, youtube, transactionManager, mediaCatalogCache, activeWindow(), activeClock());
        ReflectionTestUtils.setField(service, "refreshMs", 0L);
        ReflectionTestUtils.setField(service, "batchSize", 50);

        service.refreshIfDue();

        verify(youtube, never()).fetchLive(any(), any());
        verify(mediaRepository, never()).findAllYoutubeIds();
    }

    @Test
    void liveRequestsUseStoredCountsDuringQuietTimeOrQuotaPause() {
        Media stored = Media.builder().youtubeId("abcdefghijk").viewCount(10L).build();
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(stored));
        Clock quiet = Clock.fixed(Instant.parse("2026-12-19T16:00:00Z"), ZoneOffset.UTC);
        MediaViewCountService quietService = new MediaViewCountService(
                mediaRepository, youtube, transactionManager, mediaCatalogCache, new MediaSyncWindow(quiet), quiet);
        assertThat(quietService.published(List.of("abcdefghijk"))).extracting(MediaViewCountService.ViewCount::views)
                .containsExactly(10L);
        verifyNoInteractions(youtube);

        when(youtube.dataQuotaPaused()).thenReturn(true);
        MediaViewCountService pausedService = new MediaViewCountService(
                mediaRepository, youtube, transactionManager, mediaCatalogCache, activeWindow(), activeClock());
        assertThat(pausedService.published(List.of("abcdefghijk"))).extracting(MediaViewCountService.ViewCount::views)
                .containsExactly(10L);
        verify(youtube, never()).fetchLive(any(), any());
    }

    @Test
    void liveBudgetLimitReturnsCachedThenStoredCounts() {
        Media stored = Media.builder().youtubeId("abcdefghijk").viewCount(10L).build();
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(stored));
        when(youtube.liveViewAllowed()).thenReturn(true, false);
        when(youtube.fetchLive(any(), eq(Work.LIVE_VIEW))).thenReturn(Map.of(
                "abcdefghijk", new YoutubeDataApiClient.LiveVideo(3456L, null, null)));
        var now = new java.util.concurrent.atomic.AtomicLong(activeClock().millis());
        Clock clock = new Clock() {
            @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
            @Override public Clock withZone(java.time.ZoneId zone) { return Clock.fixed(instant(), zone); }
            @Override public Instant instant() { return Instant.ofEpochMilli(now.get()); }
            @Override public long millis() { return now.get(); }
        };
        MediaViewCountService service = new MediaViewCountService(
                mediaRepository, youtube, transactionManager, mediaCatalogCache, new MediaSyncWindow(clock), clock);

        assertThat(service.published(List.of("abcdefghijk"))).extracting(MediaViewCountService.ViewCount::views)
                .containsExactly(3456L);
        now.addAndGet(120_000L);
        assertThat(service.published(List.of("abcdefghijk"))).extracting(MediaViewCountService.ViewCount::views)
                .containsExactly(3456L);
        verify(youtube, times(1)).fetchLive(any(), eq(Work.LIVE_VIEW));
        verifyNoInteractions(mediaCatalogCache, transactionManager);

        YoutubeDataApiClient denied = org.mockito.Mockito.mock(YoutubeDataApiClient.class);
        when(denied.liveViewAllowed()).thenReturn(false);
        MediaViewCountService storedOnly = new MediaViewCountService(
                mediaRepository, denied, transactionManager, mediaCatalogCache, activeWindow(), activeClock());
        assertThat(storedOnly.published(List.of("abcdefghijk"))).extracting(MediaViewCountService.ViewCount::views)
                .containsExactly(10L);
        verify(denied, never()).fetchLive(any(), any());
    }

    @Test
    void concurrentRequestsShareOneLiveLookup() throws Exception {
        when(youtube.liveViewAllowed()).thenReturn(true);
        when(youtube.fetchLive(any(), eq(Work.LIVE_VIEW))).thenReturn(Map.of(
                "abcdefghijk", new YoutubeDataApiClient.LiveVideo(3456L, null, null)));
        MediaViewCountService service = new MediaViewCountService(
                mediaRepository, youtube, transactionManager, mediaCatalogCache, activeWindow(), activeClock());
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        var start = new java.util.concurrent.CountDownLatch(1);
        var first = MediaDto.builder().youtubeId("abcdefghijk").build();
        var second = MediaDto.builder().youtubeId("abcdefghijk").build();
        try {
            var a = executor.submit(() -> { start.await(); service.apply(List.of(first)); return first.getViews(); });
            var b = executor.submit(() -> { start.await(); service.apply(List.of(second)); return second.getViews(); });
            start.countDown();
            assertThat(a.get(5, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(3456L);
            assertThat(b.get(5, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(3456L);
            verify(youtube).fetchLive(any(), eq(Work.LIVE_VIEW));
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void skipsScheduledRefreshDuringQuietWindow() {
        MediaViewCountService service = new MediaViewCountService(
                mediaRepository, youtube, transactionManager, mediaCatalogCache,
                new MediaSyncWindow(Clock.fixed(Instant.parse("2026-12-19T16:00:00Z"), ZoneOffset.UTC)), activeClock());
        service.scheduledRefresh();
        verifyNoInteractions(youtube);
        verifyNoInteractions(mediaRepository);
    }

    private static MediaSyncWindow activeWindow() {
        return new MediaSyncWindow(activeClock());
    }

    private static Clock activeClock() {
        return Clock.fixed(Instant.parse("2026-12-20T03:00:00Z"), ZoneOffset.UTC);
    }
}
