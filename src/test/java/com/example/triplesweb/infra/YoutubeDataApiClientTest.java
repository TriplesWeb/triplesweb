package com.example.triplesweb.infra;

import com.example.triplesweb.service.MediaYoutubeCastService;
import com.example.triplesweb.service.MediaSyncWindow;
import com.example.triplesweb.infra.YoutubeQuotaBudget.Work;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.hamcrest.Matchers.containsString;

class YoutubeDataApiClientTest {
    private RestTemplate restTemplate;
    private MockRestServiceServer server;
    private YoutubeDataApiClient client;

    @BeforeEach
    void setUp() {
        restTemplate = new RestTemplate();
        server = MockRestServiceServer.bindTo(restTemplate).build();
        client = new YoutubeDataApiClient(restTemplate);
        ReflectionTestUtils.setField(client, "apiKey", "test-key");
    }

    @Test
    void limitsSearchAndLiveViewsIndependentlyAndResetsBothAtPacificMidnight() {
        Clock first = Clock.fixed(Instant.parse("2026-01-15T08:00:00Z"), ZoneOffset.UTC);
        client.configureQuota(first, new YoutubeQuotaBudget(first, new MediaSyncWindow(first), 101, 100, 1),
                new YoutubeQuotaLedger(first, null));
        server.expect(requestTo(containsString("/search")))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/videos")))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("maxResults=10")))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        assertThat(client.searchVideoPage("tripleS", null, null, "date")).isNotNull();
        assertThat(client.searchVideoPage("tripleS", null, null, "date")).isNull();
        client.fetchLive(List.of("abcdefghijk"), Work.LIVE_VIEW);
        assertThat(client.liveViewUnitsToday()).isEqualTo(1);
        assertThat(client.estimatedQuotaByEndpoint()).containsEntry("search.list", 100L).containsEntry("videos.list", 1L);
        assertThat(client.quotaGovernorState()).isEqualTo(YoutubeQuotaBudget.State.SEARCH_AND_VIEWS_PAUSED);
        assertThat(client.viewRefreshAllowed()).isFalse();
        client.fetchLive(List.of("abcdefghijk"), Work.LIVE_VIEW);
        assertThat(client.listUploadedVideoIds("uploads", 1, 10)).isEmpty();

        ReflectionTestUtils.setField(client, "clock", Clock.fixed(Instant.parse("2026-01-16T08:00:00Z"), ZoneOffset.UTC));
        assertThat(client.liveViewUnitsToday()).isZero();
        assertThat(client.estimatedQuotaByEndpoint()).isEmpty();
        assertThat(client.quotaGovernorState()).isEqualTo(YoutubeQuotaBudget.State.OK);
        server.verify();
    }

    @Test
    void resetsSearchAndLiveViewCountersTogetherAtDaylightSavingMidnight() {
        Clock before = Clock.fixed(Instant.parse("2026-03-09T06:59:00Z"), ZoneOffset.UTC);
        client.configureQuota(before, new YoutubeQuotaBudget(before, new MediaSyncWindow(before), 8500, 4000, 1500),
                new YoutubeQuotaLedger(before, null));
        server.expect(requestTo(containsString("/search")))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/videos")))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        assertThat(client.searchVideoPage("tripleS", null, null, "date")).isNotNull();
        client.fetchLive(List.of("abcdefghijk"), Work.LIVE_VIEW);
        assertThat(client.estimatedQuotaByEndpoint()).containsEntry("search.list", 100L);
        assertThat(client.liveViewUnitsToday()).isEqualTo(1);

        Clock after = Clock.fixed(Instant.parse("2026-03-09T07:00:00Z"), ZoneOffset.UTC);
        ReflectionTestUtils.setField(client, "clock", after);
        client.configureQuota(after, new YoutubeQuotaBudget(after, new MediaSyncWindow(after), 8500, 4000, 1500),
                new YoutubeQuotaLedger(after, null));
        assertThat(client.liveViewUnitsToday()).isZero();
        assertThat(client.estimatedQuotaByEndpoint()).isEmpty();
        server.verify();
    }

    @Test
    void concurrentLiveViewAdmitsDoNotExceedTheDailyCap() throws Exception {
        Clock clock = Clock.fixed(Instant.parse("2026-12-20T03:00:00Z"), ZoneOffset.UTC);
        client.configureQuota(clock, new YoutubeQuotaBudget(clock, new MediaSyncWindow(clock), 8500, 4000, 1),
                new YoutubeQuotaLedger(clock, null));
        var start = new java.util.concurrent.CountDownLatch(1);
        var admitted = new java.util.concurrent.atomic.AtomicInteger();
        var executor = java.util.concurrent.Executors.newFixedThreadPool(8);
        try {
            var tasks = new java.util.ArrayList<java.util.concurrent.Future<?>>();
            for (int i = 0; i < 8; i++) {
                tasks.add(executor.submit(() -> {
                    start.await();
                    if (Boolean.TRUE.equals(ReflectionTestUtils.invokeMethod(
                            client, "admit", "videos.list", 1, Work.LIVE_VIEW))) {
                        admitted.incrementAndGet();
                    }
                    return null;
                }));
            }
            start.countDown();
            for (var task : tasks) task.get(5, java.util.concurrent.TimeUnit.SECONDS);
        } finally {
            executor.shutdownNow();
        }
        assertThat(admitted.get()).isEqualTo(1);
        assertThat(client.liveViewUnitsToday()).isEqualTo(1);
    }

    @Test
    void cachesOfficialUploadsPlaylistResolution() {
        server.expect(requestTo(containsString("forHandle=triplescosmos")))
                .andRespond(withSuccess("""
                        {"items":[{"contentDetails":{"relatedPlaylists":{"uploads":"uploads"}}}]}
                        """, MediaType.APPLICATION_JSON));
        for (int poll = 0; poll < 2; poll++) {
            assertThat(client.resolveUploadsPlaylist("triplescosmos", "UCJnL-TBcsYrF2SLs7tmiC8Q"))
                    .isEqualTo("uploads");
        }
        assertThat(client.estimatedQuotaByEndpoint()).containsEntry("channels.list", 1L);
        server.verify();
    }

    @Test
    void restartBaselineCountsOnlyElapsedActiveTimeAndExpiresTheSamePacificDay() {
        Clock clock = Clock.fixed(Instant.parse("2026-01-15T16:00:00Z"), ZoneOffset.UTC);
        var budget = new YoutubeQuotaBudget(clock, new MediaSyncWindow(clock), 8500, 4000, 1500);
        var day = java.time.LocalDate.of(2026, 1, 15);
        // Winter midnight PT is 17:00 KST. Exactly 7h 1m of 16h 1m active time had elapsed at 01:00 KST.
        assertThat(budget.startupUnits(day)).isEqualTo(Math.round(421.0 / 961 * 3200));
        assertThat(budget.startupUnits(day.plusDays(1))).isZero();
        assertThat(budget.state(day, 0, true, false)).isEqualTo(YoutubeQuotaBudget.State.QUOTA_PAUSED);
        assertThat(budget.allow(Work.LIVE_VIEW, 1, day, clock.instant(), 0, 0, 0, false, false)).isFalse();
        assertThat(budget.allow(Work.LIVE_VIEW, 1, day, Instant.parse("2026-01-15T23:00:00Z"), 0, 0, 1500, false, false)).isFalse();
        assertThat(budget.allow(Work.DISCOVERY, 1, day, clock.instant(), 0, 0, 0, true, false)).isFalse();
    }

    @Test
    void castLookupUsesOnlySnippetAndCapsAtTwentyBatches() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 1001; i++) ids.add(String.format("%011d", i));
        for (int i = 0; i < 1000; i += 50) {
            server.expect(requestTo(containsString("part=snippet&")))
                    .andExpect(requestTo(containsString(ids.get(i))))
                    .andExpect(requestTo(containsString(ids.get(i + 49))))
                    .andRespond(withSuccess("""
                            {"items":[{"id":"%s","snippet":{"title":"촬영","description":"오늘","tags":["김나경","하연"]}}]}
                            """.formatted(ids.get(i)), MediaType.APPLICATION_JSON));
        }
        var found = client.castSnippets(ids);
        assertThat(found).hasSize(20);
        assertThat(found.get(ids.get(0))).contains("촬영", "오늘", "#김나경", "#하연");
        server.verify();
    }

    @Test
    void readsViewCountsInBatchesOfFifty() {
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < 51; i++) ids.add(String.format("%011d", i));
        server.expect(requestTo(containsString("part=snippet,contentDetails,statistics")))
                .andExpect(requestTo(containsString(ids.get(0))))
                .andExpect(requestTo(containsString(ids.get(49))))
                .andRespond(withSuccess("""
                        {"items":[{"id":"00000000000","statistics":{"viewCount":"1200"}}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("part=snippet,contentDetails,statistics")))
                .andExpect(requestTo(containsString(ids.get(50))))
                .andRespond(withSuccess("""
                        {"items":[{"id":"00000000050","statistics":{"viewCount":"7"}}]}
                        """, MediaType.APPLICATION_JSON));

        Map<String, Long> counts = client.fetchViewCounts(ids);

        assertThat(counts).containsEntry("00000000000", 1200L).containsEntry("00000000050", 7L);
        server.verify();
    }

    @Test
    void resolvesUploadsPlaylistByHandleAndPagesPlaylistItems() {
        server.expect(requestTo(containsString("/channels")))
                .andExpect(requestTo(containsString("forHandle=triplescosmos")))
                .andRespond(withSuccess("""
                        {"items":[{"id":"UCJnL-TBcsYrF2SLs7tmiC8Q","contentDetails":{"relatedPlaylists":{"uploads":"UUJnL123"}}}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/playlistItems")))
                .andExpect(requestTo(containsString("playlistId=UUJnL123")))
                .andRespond(withSuccess("""
                        {"nextPageToken":"CAUQAA","items":[{"contentDetails":{"videoId":"abcdefghijk"}}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/playlistItems")))
                .andExpect(requestTo(containsString("pageToken=CAUQAA")))
                .andRespond(withSuccess("""
                        {"items":[{"contentDetails":{"videoId":"lmnopqrstuv"}}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.resolveUploadsPlaylist("@triplescosmos", "")).isEqualTo("UUJnL123");
        assertThat(client.listUploadedVideoIds("UUJnL123", 0)).containsExactly("abcdefghijk", "lmnopqrstuv");
        server.verify();
    }

    @Test
    void resolvesAndCachesOnlyExactMemberHashtagsFromTheDescription() {
        server.expect(requestTo(containsString("id=abcdefghijk")))
                .andRespond(withSuccess("""
                        {"items":[{"id":"abcdefghijk","snippet":{
                          "title":"#김유연",
                          "description":"#tripleS #HaYeon #정하연 #서연 #지우팬"
                        }}]}
                        """, MediaType.APPLICATION_JSON));

        MediaYoutubeCastService cast = new MediaYoutubeCastService(client);
        assertThat(cast.findMembers("abcdefghijk")).containsExactly("정하연", "윤서연");
        assertThat(cast.findMembers("abcdefghijk")).containsExactly("정하연", "윤서연");
        server.verify();
    }

    @Test
    void marksLiveVideosFromChannelLookup() {
        server.expect(requestTo(containsString("part=snippet,contentDetails,statistics,status")))
                .andRespond(withSuccess("""
                        {"items":[
                          {"id":"unlisted000","status":{"privacyStatus":"unlisted","uploadStatus":"processed"}},
                          {"id":"deleted0000","status":{"privacyStatus":"public","uploadStatus":"deleted"}},
                          {"id":"nostatus000"},
                          {"id":"abcdefghijk","status":{"privacyStatus":"public","uploadStatus":"processed"},"snippet":{"title":"MV","publishedAt":"2024-05-06T00:00:00Z","liveBroadcastContent":"none"},"contentDetails":{"duration":"PT3M11S"},"statistics":{"viewCount":"9"}},
                          {"id":"lmnopqrstuv","status":{"privacyStatus":"public","uploadStatus":"processed"},"snippet":{"title":"Live","liveBroadcastContent":"live"},"contentDetails":{"duration":"PT0S"}}
                        ]}
                        """, MediaType.APPLICATION_JSON));

        List<YoutubeDataApiClient.ChannelVideo> videos = client.fetchChannelVideos(List.of("abcdefghijk", "lmnopqrstuv"));
        assertThat(videos).hasSize(2);
        assertThat(videos.get(0).liveOrUpcoming()).isFalse();
        assertThat(videos.get(0).duration()).isEqualTo("3:11");
        assertThat(videos.get(1).liveOrUpcoming()).isTrue();
        server.verify();
    }

    @Test
    void searchesVideoIdsAndResolvesHandleToChannelId() {
        server.expect(requestTo(containsString("/search")))
                .andExpect(requestTo(containsString("q=%23tripleS")))
                .andExpect(requestTo(containsString("channelId=UCSBSkpopxxxxxxxxxxxxx")))
                .andRespond(withSuccess("""
                        {"items":[{"id":{"videoId":"abcdefghijk"}}]}
                        """, MediaType.APPLICATION_JSON));
        server.expect(requestTo(containsString("/channels")))
                .andExpect(requestTo(containsString("forHandle=SBSKPOP")))
                .andRespond(withSuccess("""
                        {"items":[{"id":"UCSBSkpopxxxxxxxxxxxxx"}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.searchVideoIds("#tripleS", "UCSBSkpopxxxxxxxxxxxxx", 1)).containsExactly("abcdefghijk");
        assertThat(client.resolveChannelId("@SBSKPOP")).isEqualTo("UCSBSkpopxxxxxxxxxxxxx");
        server.verify();
    }

    @Test
    void pausesFurtherSearchesAfter429WhilePlaylistReadsContinue() {
        Instant before = Instant.now();
        server.expect(requestTo(containsString("/search")))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS).header(HttpHeaders.RETRY_AFTER, "3600"));
        server.expect(requestTo(containsString("/playlistItems")))
                .andRespond(withSuccess("""
                        {"items":[{"contentDetails":{"videoId":"abcdefghijk"}}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.searchVideoIds("#tripleS", null, 1)).isEmpty();
        assertThat(client.searchVideoIds("#트리플에스", null, 1)).isEmpty();
        assertThat(client.listUploadedVideoIds("UUJnL123", 1)).containsExactly("abcdefghijk");
        assertThat((Instant) ReflectionTestUtils.getField(client, "searchRetryAt")).isAfterOrEqualTo(before.plusSeconds(3600));
        server.verify();
    }

    @Test
    void pausesQuotaExceededSearchAndDataCallsUntilPacificMidnight() {
        Instant before = Instant.now();
        server.expect(requestTo(containsString("/search")))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).body("quotaExceeded"));
        assertThat(client.searchVideoIds("#tripleS", null, 1)).isEmpty();
        assertThat(client.searchVideoIds("#트리플에스", null, 1)).isEmpty();
        assertThat(client.listUploadedVideoIds("UUJnL123", 1)).isNull();
        Instant pausedUntil = client.quotaPausedUntil();
        Instant expected = YoutubeDataApiClient.quotaResumeAt(before, before);
        assertThat(pausedUntil).isAfter(before);
        assertThat(pausedUntil).isBetween(expected.minusSeconds(2), expected.plusSeconds(5));
        server.verify();
    }

    @Test
    void computesPacificMidnightAcrossDaylightSaving() {
        Instant winter = Instant.parse("2026-01-15T20:00:00Z");
        assertThat(YoutubeDataApiClient.nextPacificMidnight(winter)).isEqualTo(Instant.parse("2026-01-16T08:00:00Z"));
        assertThat(YoutubeDataApiClient.quotaResumeAt(winter, winter)).isEqualTo(Instant.parse("2026-01-16T08:02:00Z"));

        Instant springForward = Instant.parse("2026-03-08T10:30:00Z");
        assertThat(YoutubeDataApiClient.nextPacificMidnight(springForward)).isEqualTo(Instant.parse("2026-03-09T07:00:00Z"));

        Instant fallBack = Instant.parse("2026-11-01T09:30:00Z");
        assertThat(YoutubeDataApiClient.nextPacificMidnight(fallBack)).isEqualTo(Instant.parse("2026-11-02T08:00:00Z"));

        Instant laterRetry = Instant.parse("2026-01-17T00:00:00Z");
        assertThat(YoutubeDataApiClient.quotaResumeAt(winter, laterRetry)).isEqualTo(laterRetry);
    }

    @Test
    void pausesDataCallsAfterQuotaExceededAndCountsAttempts() {
        server.expect(requestTo(containsString("/videos")))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).body("quotaExceeded"));
        assertThat(client.fetchViewCounts(List.of("abcdefghijk"))).isEmpty();
        assertThat(client.dataQuotaPaused()).isTrue();
        assertThat(client.fetchViewCounts(List.of("abcdefghijk"))).isEmpty();
        assertThat(client.estimatedQuotaByEndpoint()).containsEntry("videos.list", 1L);
        assertThat(client.estimatedQuotaUnitsToday()).isEqualTo(1L);
        server.verify();
    }

    @Test
    void resetsQuotaCountersWhenPacificDateChanges() {
        Clock first = Clock.fixed(Instant.parse("2026-01-15T20:00:00Z"), ZoneOffset.UTC);
        ReflectionTestUtils.setField(client, "clock", first);
        server.expect(requestTo(containsString("/videos")))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));
        client.fetchViewCounts(List.of("abcdefghijk"));
        assertThat(client.estimatedQuotaUnitsToday()).isEqualTo(1L);

        Clock nextDay = Clock.fixed(Instant.parse("2026-01-16T08:00:00Z"), ZoneOffset.UTC);
        ReflectionTestUtils.setField(client, "clock", nextDay);
        assertThat(client.estimatedQuotaUnitsToday()).isZero();
        server.verify();
    }

    @Test
    void resumesDataCallsAfterQuotaPauseExpires() {
        server.expect(requestTo(containsString("/videos")))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).body("quotaExceeded"));
        server.expect(requestTo(containsString("/videos")))
                .andRespond(withSuccess("""
                        {"items":[{"id":"abcdefghijk","statistics":{"viewCount":"4"}}]}
                        """, MediaType.APPLICATION_JSON));
        assertThat(client.fetchViewCounts(List.of("abcdefghijk"))).isEmpty();
        assertThat(client.dataQuotaPaused()).isTrue();
        ReflectionTestUtils.setField(client, "clock", Clock.fixed(client.quotaPausedUntil(), ZoneOffset.UTC));
        assertThat(client.fetchViewCounts(List.of("abcdefghijk"))).containsEntry("abcdefghijk", 4L);
        server.verify();
    }

    @Test
    void returnsNullWhenPlaylistPageFailsOrKeyIsMissing() {
        server.expect(requestTo(containsString("/playlistItems"))).andRespond(withServerError());
        assertThat(client.listUploadedVideoIds("UUJnL123", 0)).isNull();

        ReflectionTestUtils.setField(client, "apiKey", " ");
        assertThat(client.resolveUploadsPlaylist("triplescosmos", "UCJnL-TBcsYrF2SLs7tmiC8Q")).isNull();
        server.verify();
    }

    @Test
    void trimsWhitespaceAroundApiKeyBeforeRequestingVideos() {
        ReflectionTestUtils.setField(client, "apiKey", "test-key \r\n");
        server.expect(requestTo(
                        "https://www.googleapis.com/youtube/v3/videos?part=snippet,contentDetails,statistics&id=abcdefghijk&key=test-key"))
                .andRespond(withSuccess("""
                        {"items":[{"id":"abcdefghijk","statistics":{"viewCount":"3"}}]}
                        """, MediaType.APPLICATION_JSON));

        assertThat(client.fetchViewCounts(List.of("abcdefghijk"))).containsEntry("abcdefghijk", 3L);
        server.verify();
    }

    @Test
    void skipsRequestWhenKeyOrIdIsMissingAndIgnoresFailedCall() {
        ReflectionTestUtils.setField(client, "apiKey", " ");
        assertThat(client.fetchViewCounts(List.of("abcdefghijk"))).isEmpty();

        ReflectionTestUtils.setField(client, "apiKey", "test-key");
        server.expect(requestTo(containsString("part=snippet,contentDetails,statistics"))).andRespond(withServerError());
        assertThat(client.fetchViewCounts(List.of("abcdefghijk", "not-an-id"))).isEmpty();
        server.verify();
    }

    @Test
    void fetchVideoRequestsTheExtractedIdFromALiveUrl() {
        server.expect(requestTo(containsString("id=dQw4w9WgXcQ")))
                .andExpect(requestTo(containsString("key=test-key")))
                .andRespond(withSuccess("{\"items\":[]}", MediaType.APPLICATION_JSON));

        assertThat(client.fetchVideo("https://www.youtube.com/live/dQw4w9WgXcQ?si=abc")).isNotNull();
        server.verify();
    }

    @Test
    void fetchVideoDoesNotCallYoutubeForANonVideoLink() {
        assertThat(client.fetchVideo("https://www.youtube.com/playlist?list=PL1234567890")).isNull();
        assertThat(client.fetchVideo("https://youtu.be/short")).isNull();
        server.verify();
    }
}
