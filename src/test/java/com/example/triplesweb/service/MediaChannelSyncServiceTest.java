package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.NamuWikiYoutubeClient;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaStoredCast;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.MediaKeywordPlacement.Sub;
import com.example.triplesweb.media.MediaKeywordPlacement.Tab;
import com.example.triplesweb.media.MediaUploadPlacement;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRepository;
import com.example.triplesweb.repository.MediaRemovalRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MediaChannelSyncServiceTest {
    @Mock private YoutubeDataApiClient youtube;
    @Mock private NamuWikiYoutubeClient namu;
    @Mock private MediaRepository mediaRepository;
    @Mock private MediaRemovalRepository removals;
    @Mock private com.example.triplesweb.repository.MediaFancamChannelRepository fancamChannels;
    @Mock private ArtistRepository artistRepository;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private MediaNavService mediaNav;
    @Mock private MediaGroupCast groups;
    private MediaChannelSyncService service;
    private final java.util.concurrent.atomic.AtomicReference<Instant> time =
            new java.util.concurrent.atomic.AtomicReference<>(Instant.parse("2026-12-19T23:00:00Z"));
    private final Clock clock = new Clock() {
        @Override public java.time.ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(java.time.ZoneId zone) { return Clock.fixed(instant(), zone); }
        @Override public Instant instant() { return time.get(); }
    };

    @Test
    void feedsSkipStoredAndRemovedIdsAndRetryWhileShortsMembershipIsPending() {
        String official = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        String mbc = MediaSubsection.MUSIC_CORE_CHANNEL;
        String fresh = "newshort111";
        var existing = new Media();
        existing.setYoutubeId("existing001");
        when(youtube.resolveChannelId("KBSKpop")).thenReturn(mbc);
        when(youtube.latestChannelFeeds(any())).thenAnswer(call -> {
            Map<String, List<String>> feeds = new LinkedHashMap<>();
            for (String channel : call.<Set<String>>getArgument(0)) feeds.put(channel, List.of("existing001"));
            feeds.put(official, List.of("existing001", "removed0001"));
            feeds.put(mbc, List.of(fresh));
            return feeds;
        });
        when(mediaRepository.findByYoutubeIdIn(any())).thenAnswer(call ->
                call.<java.util.Collection<String>>getArgument(0).contains("existing001") ? List.of(existing) : List.of());
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of("removed0001"));
        when(youtube.fetchChannelVideos(Set.of(fresh))).thenReturn(List.of(
                clip(fresh, "트리플에스 tripleS 윤서연 챌린지", "", mbc, "MBCkpop", true, 300L)));
        when(youtube.listUploadFormatVideoIds(mbc, true, 1)).thenReturn(List.of(), List.of(fresh));
        when(artistRepository.findAll()).thenReturn(List.of(artist("서연", "SeoYeon")));
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        assertThat(pollFeeds().inserted()).isZero();
        assertThat(pollFeeds().inserted()).isEqualTo(1);
        assertThat(pollFeeds().inserted()).isZero();
        verify(youtube, times(2)).fetchChannelVideos(Set.of(fresh));
        verify(youtube, times(1)).listUploadFormatVideoIds(mbc, false, 1);
        verify(youtube, never()).listUploadedVideoIds(any(), anyInt());
        verify(youtube, never()).searchVideoIds(any(), any(), anyInt());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Media::getYoutubeId, Media::getTab)
                .containsExactly(tuple(fresh, "shorts"));
    }

    @Test
    void feedSavesNewUploadsWithChannelExceptionsAndKeepsStoredUploads() {
        String official = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        String hayeon = MediaSubsection.HAYEON_CHANNEL;
        String chaeyeon = MediaSubsection.CHAEYEON_CHANNEL;
        String mbc = MediaSubsection.MUSIC_CORE_CHANNEL;
        String oldId = "chaeOldVid1";
        String removed = "chaeRemoved";
        String brian = "brian000001";
        String chaeyeonShort = "chaeShort01";
        Media existing = org.mockito.Mockito.spy(Media.builder().youtubeId(oldId).tab("external")
                .subsection("chaeyeon").mediaTitle("기존 제목").build());
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, List.of(
                new MediaNavService.TabDef("external", "외부 콘텐츠", "", "", "",
                        List.of(new MediaNavService.SubDef("chaeyeon", "13년 차 신인 김채연"),
                                new MediaNavService.SubDef("hayeon", "마법소녀 정하연"),
                                new MediaNavService.SubDef("other", "기타"))),
                new MediaNavService.TabDef("shorts", "Shorts & 릴스", "", "", "",
                        List.of(new MediaNavService.SubDef("preview", "미리보기"),
                                new MediaNavService.SubDef("challenge", "챌린지"),
                                new MediaNavService.SubDef("collaboration", "품앗이"))))));
        when(youtube.resolveChannelId("KBSKpop")).thenReturn(mbc);
        when(youtube.latestChannelFeeds(any())).thenAnswer(call -> {
            assertThat(call.<Set<String>>getArgument(0)).contains(official, hayeon, chaeyeon, mbc);
            return Map.of(official, List.of("CoXlsuSL2O4", "zl6s32aKSuU"),
                    hayeon, List.of("hayeonNew01", brian),
                    chaeyeon, List.of(chaeyeonShort, "_7stSons8gQ", oldId, removed),
                    mbc, List.of("3R_KICqYctw"));
        });
        when(mediaRepository.findByYoutubeIdIn(any())).thenAnswer(call ->
                call.<java.util.Collection<String>>getArgument(0).contains(oldId) ? List.of(existing) : List.of());
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of(removed));
        when(youtube.fetchChannelVideos(any())).thenAnswer(call -> {
            assertThat(call.<Set<String>>getArgument(0)).doesNotContain(oldId, removed);
            return List.of(
                    clip("CoXlsuSL2O4", "Christmas with 카코마린🎅", "", official, "tripleS", true, 100),
                    clip("zl6s32aKSuU", "once bitten, twice shy ฅ^•ﻌ•^ฅ", "", official, "tripleS", true, 100),
                    clip("hayeonNew01", "난 여기서 이런 선택을 해버려",
                            "🪄여러분의 반짝임을 수거할게요 🪄 #트리플에스 #tripleS #정하연 #아이돌 #idol #마법소녀 #마법소녀정하연",
                            hayeon, "럭키 팩토리", true, 100),
                    clip(brian, "회사원 브라이언", "", hayeon, "럭키 팩토리", true, 100),
                    clip(chaeyeonShort, "오늘의 팬캠", "", chaeyeon, "김채연", true, 100),
                    clip("_7stSons8gQ", "[ENG] 나랑 크리스마스에 데이트 할래요?", "크리스마스 기념 김채연의 첫 소개팅🎄",
                            chaeyeon, "김채연", false, 100),
                    clip("3R_KICqYctw", "트리플에스는 아련발라드도 잘합니다 #tripleS_Aura #트리플에스 #tripleS #shorts",
                            "", mbc, "MBCkpop", true, 100));
        });
        when(youtube.listUploadFormatVideoIds(official, true, 1)).thenReturn(List.of("CoXlsuSL2O4", "zl6s32aKSuU"));
        when(youtube.listUploadFormatVideoIds(hayeon, true, 1)).thenReturn(List.of("hayeonNew01", brian));
        when(youtube.listUploadFormatVideoIds(chaeyeon, true, 1)).thenReturn(List.of(chaeyeonShort, oldId, removed));
        when(youtube.listUploadFormatVideoIds(chaeyeon, false, 1)).thenReturn(List.of("_7stSons8gQ"));
        when(youtube.listUploadFormatVideoIds(mbc, true, 1)).thenReturn(List.of("3R_KICqYctw"));
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        assertThat(pollFeeds().inserted()).isEqualTo(6);
        verify(youtube).fetchChannelAudiences(List.of(official, hayeon, mbc));
        verify(youtube).listUploadFormatVideoIds(chaeyeon, true, 1);
        verify(youtube).listUploadFormatVideoIds(chaeyeon, false, 1);
        verify(fancamChannels, never()).saveAll(any());
        verify(existing).getYoutubeId();
        org.mockito.Mockito.verifyNoMoreInteractions(existing);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Media::getYoutubeId, Media::getTab, Media::getSubsection)
                .containsExactlyInAnyOrder(
                        tuple("CoXlsuSL2O4", "shorts", "challenge"),
                        tuple("zl6s32aKSuU", "shorts", "challenge"),
                        tuple("hayeonNew01", "shorts", "preview"),
                        tuple(chaeyeonShort, "shorts", "preview"),
                        tuple("_7stSons8gQ", "external", "chaeyeon"),
                        tuple("3R_KICqYctw", "shorts", "preview"));
    }

    @Test
    void feedCollectsChaeyeonEvenWhenSubsectionIsRenamedAndSavesShortAppearingAfterTwentyMinutes() {
        String chaeyeon = MediaSubsection.CHAEYEON_CHANNEL;
        String delayedShort = "chaeShort02";
        Instant start = time.get();
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, List.of(
                new MediaNavService.TabDef("external", "외부 콘텐츠", "", "", "",
                        List.of(new MediaNavService.SubDef("renamed", "이름이 바뀐 하위 탭"))),
                new MediaNavService.TabDef("shorts", "Shorts & 릴스", "", "", "",
                        List.of(new MediaNavService.SubDef("preview", "미리보기"))))));
        when(youtube.latestChannelFeeds(any())).thenReturn(Map.of(chaeyeon, List.of("_7stSons8gQ", delayedShort)));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of());
        when(youtube.fetchChannelVideos(any())).thenAnswer(call -> {
            Set<String> ids = call.getArgument(0);
            List<YoutubeDataApiClient.ChannelVideo> result = new java.util.ArrayList<>();
            if (ids.contains("_7stSons8gQ")) {
                result.add(clip("_7stSons8gQ", "[ENG] 나랑 크리스마스에 데이트 할래요?", "크리스마스 기념 김채연의 첫 소개팅🎄",
                        chaeyeon, "김채연", false, 100));
            }
            if (ids.contains(delayedShort)) result.add(clip(delayedShort, "늦게 반영된 쇼츠", "", chaeyeon, "김채연", true, 100));
            return result;
        });
        when(youtube.listUploadFormatVideoIds(chaeyeon, true, 1)).thenAnswer(call ->
                time.get().isBefore(start.plusSeconds(20 * 60)) ? List.of() : List.of(delayedShort));
        when(youtube.listUploadFormatVideoIds(chaeyeon, false, 1)).thenReturn(List.of("_7stSons8gQ"));
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        assertThat(pollFeeds().inserted()).isEqualTo(1);
        for (int minute : List.of(1, 2, 3, 4, 14)) {
            time.set(start.plusSeconds(minute * 60L));
            assertThat(pollFeeds().inserted()).isZero();
        }
        // 업로드 후 20분 뒤 UUSH에 반영되면 다음 확인(24분)에서 바로 저장된다.
        time.set(start.plusSeconds(24 * 60L));
        assertThat(pollFeeds().inserted()).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository, times(2)).saveAll(saved.capture());
        List<Media> allSaved = saved.getAllValues().stream().flatMap(List::stream).toList();
        assertThat(allSaved).extracting(Media::getYoutubeId, Media::getTab, Media::getSubsection)
                .containsExactlyInAnyOrder(
                        tuple("_7stSons8gQ", "external", ""),
                        tuple(delayedShort, "shorts", "preview"));
    }

    @Test
    void feedSettlesPersistentFormatMissingReplayForOneHourAfterThresholdAttempts() {
        String chaeyeon = MediaSubsection.CHAEYEON_CHANNEL;
        String replay = "chaeReplay1";
        Instant start = time.get();
        when(youtube.latestChannelFeeds(any())).thenReturn(Map.of(chaeyeon, List.of(replay)));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of());
        when(youtube.fetchChannelVideos(Set.of(replay)))
                .thenReturn(List.of(clip(replay, "라이브 다시보기", "", chaeyeon, "김채연", false, 100)));
        when(youtube.listUploadFormatVideoIds(chaeyeon, true, 1)).thenReturn(List.of());
        when(youtube.listUploadFormatVideoIds(chaeyeon, false, 1)).thenReturn(List.of());

        // 1분 5회(0~4분) + 10분 간격 4회(14·24·34·44분): 대기열 시도 8회에 도달한 44분 확인에서 1시간 보류한다.
        for (int minute : List.of(0, 1, 2, 3, 4, 14, 24, 34, 44)) {
            time.set(start.plusSeconds(minute * 60L));
            assertThat(pollFeeds().inserted()).isZero();
        }
        verify(youtube, times(9)).fetchChannelVideos(Set.of(replay));

        for (int minute : List.of(45, 74, 103)) {
            time.set(start.plusSeconds(minute * 60L));
            assertThat(pollFeeds().inserted()).isZero();
        }
        verify(youtube, times(9)).fetchChannelVideos(Set.of(replay));

        time.set(start.plusSeconds(104 * 60L));
        assertThat(pollFeeds().inserted()).isZero();
        verify(youtube, times(10)).fetchChannelVideos(Set.of(replay));
    }

    @Test
    void feedDoesNotSettleWhenUploadFormatLookupsFailWithNull() {
        String chaeyeon = MediaSubsection.CHAEYEON_CHANNEL;
        String delayedShort = "chaeShort03";
        Instant start = time.get();
        when(youtube.latestChannelFeeds(any())).thenReturn(Map.of(chaeyeon, List.of(delayedShort)));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of());
        when(youtube.fetchChannelVideos(Set.of(delayedShort)))
                .thenReturn(List.of(clip(delayedShort, "장애 중 올라온 쇼츠", "", chaeyeon, "김채연", true, 100)));
        when(youtube.listUploadFormatVideoIds(chaeyeon, true, 1)).thenAnswer(call ->
                time.get().isBefore(start.plusSeconds(54 * 60L)) ? null : List.of(delayedShort));
        when(youtube.listUploadFormatVideoIds(chaeyeon, false, 1)).thenReturn(null);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        for (int minute : List.of(0, 1, 2, 3, 4, 14, 24, 34, 44)) {
            time.set(start.plusSeconds(minute * 60L));
            assertThat(pollFeeds().inserted()).isZero();
        }
        verify(youtube, times(9)).fetchChannelVideos(Set.of(delayedShort));

        // 44분 시점까지 실패(null)만 했으므로 1시간 보류되지 않고 다음 10분 확인(54분)에서 복구 즉시 저장된다.
        time.set(start.plusSeconds(54 * 60L));
        assertThat(pollFeeds().inserted()).isEqualTo(1);
        verify(youtube, times(10)).fetchChannelVideos(Set.of(delayedShort));
    }

    @Test
    void officialUploadQueuedOverOneHourDuringQuotaPauseSavesImmediatelyAfterRecovery() {
        String official = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        String fresh = "officialQ01";
        Instant start = time.get();
        var paused = new java.util.concurrent.atomic.AtomicBoolean(true);
        when(youtube.dataQuotaPaused()).thenAnswer(call -> paused.get());
        when(youtube.latestChannelFeeds(any())).thenReturn(Map.of(official, List.of(fresh)));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of());
        when(youtube.fetchChannelVideos(Set.of(fresh)))
                .thenReturn(List.of(clip(fresh, "Christmas with 카코마린🎅", "", official, "tripleS", true, 100)));
        when(youtube.listUploadFormatVideoIds(official, true, 1)).thenReturn(List.of(fresh));
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        assertThat(pollFeeds().inserted()).isZero();
        assertThat(service.status().pendingFeedIds()).isEqualTo(1);
        verify(youtube, never()).fetchChannelVideos(any());

        paused.set(false);
        time.set(start.plusSeconds(61 * 60L));
        assertThat(pollFeeds().inserted()).isEqualTo(1);
        verify(youtube, times(1)).fetchChannelVideos(Set.of(fresh));
    }

    @Test
    void feedSettlesVideosFromChannelsOutsideTheAllowList() {
        String official = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        String foreign = "UCzzzzzzzzzzzzzzzzzzzzzz";
        String stray = "strayvideo1";
        when(youtube.latestChannelFeeds(any())).thenAnswer(call -> {
            Map<String, List<String>> feeds = new LinkedHashMap<>();
            for (String channel : call.<Set<String>>getArgument(0)) feeds.put(channel, List.of());
            feeds.put(official, List.of(stray));
            return feeds;
        });
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of());
        when(youtube.fetchChannelVideos(Set.of(stray))).thenReturn(List.of(
                clip(stray, "다른 채널 영상", "", foreign, "foreign", false, 20_000L)));
        assertThat(pollFeeds().inserted()).isZero();
        assertThat(pollFeeds().inserted()).isZero();
        verify(youtube, times(1)).fetchChannelVideos(Set.of(stray));
        verify(mediaRepository, never()).saveAll(any());
    }

    @Test
    void emptyFeedsFallBackToOneUploadsPagePerTick() {
        when(youtube.resolveUploadsPlaylist(any(), any())).thenAnswer(call -> {
            String channel = call.getArgument(1);
            return call.getArgument(0) == null && !MediaSubsection.isMemberChannel(channel) ? "fallback" : null;
        });
        when(youtube.listUploadedVideoIds("fallback", 1)).thenReturn(List.of("missing0001"));
        when(youtube.fetchChannelVideos(Set.of("missing0001"))).thenReturn(List.of());
        assertThat(pollFeeds().scanned()).isEqualTo(1);
        verify(youtube, times(1)).listUploadedVideoIds(any(), anyInt());
        verify(youtube).fetchChannelVideos(Set.of("missing0001"));
    }

    @Test
    void pausedQuotaStillReadsRssAndQueuesNewIdsWithoutApiCalls() {
        String official = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        when(youtube.dataQuotaPaused()).thenReturn(true);
        when(youtube.latestChannelFeeds(any())).thenAnswer(call -> {
            Map<String, List<String>> feeds = new LinkedHashMap<>();
            for (String channel : call.<Set<String>>getArgument(0)) feeds.put(channel, List.of());
            feeds.put(official, List.of("queued00001"));
            return feeds;
        });
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of());

        assertThat(pollFeeds().inserted()).isZero();
        verify(youtube).latestChannelFeeds(any());
        verify(youtube, never()).fetchChannelVideos(any());
        verify(youtube, never()).listUploadedVideoIds(any(), anyInt());
        verify(youtube, never()).resolveUploadsPlaylist(any(), any());
        assertThat(service.status().pendingFeedIds()).isEqualTo(1);
    }

    @Test
    void feedQueueDropsOldestIdsWhenOverTheLimit() {
        when(youtube.dataQuotaPaused()).thenReturn(true);
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of());
        when(youtube.latestChannelFeeds(any())).thenAnswer(call -> {
            Map<String, List<String>> feeds = new LinkedHashMap<>();
            List<String> ids = new java.util.ArrayList<>();
            for (int i = 0; i < 201; i++) ids.add(String.format("q%010d", i));
            for (String channel : call.<Set<String>>getArgument(0)) feeds.put(channel, List.of());
            feeds.put("UCJnL-TBcsYrF2SLs7tmiC8Q", ids);
            return feeds;
        });

        pollFeeds();
        assertThat(service.status().pendingFeedIds()).isEqualTo(200);
    }

    @Test
    void feedTickCompletesWhileSearchIsBlockedOnNamu() throws Exception {
        String official = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        String fresh = "newshort111";
        when(youtube.hasApiKey()).thenReturn(true);
        stubEmptySliceSearch();
        var entered = new java.util.concurrent.CountDownLatch(1);
        var finish = new java.util.concurrent.CountDownLatch(1);
        when(namu.videoIds()).thenAnswer(call -> {
            entered.countDown();
            assertThat(finish.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            return List.of();
        });
        when(youtube.latestChannelFeeds(any())).thenAnswer(call -> {
            Map<String, List<String>> feeds = new LinkedHashMap<>();
            for (String channel : call.<Set<String>>getArgument(0)) feeds.put(channel, List.of(fresh));
            return feeds;
        });
        when(youtube.fetchChannelVideos(Set.of(fresh))).thenReturn(List.of());
        var executor = java.util.concurrent.Executors.newSingleThreadExecutor();
        try {
            var search = executor.submit(service::scheduledSearch);
            assertThat(entered.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            ReflectionTestUtils.setField(service, "feedEnabled", true);
            service.scheduledLatest();
            verify(youtube).fetchChannelVideos(Set.of(fresh));
            assertThat(search.isDone()).isFalse();
            finish.countDown();
            search.get(5, java.util.concurrent.TimeUnit.SECONDS);
        } finally {
            finish.countDown();
            executor.shutdownNow();
        }
    }

    @Test
    void keywordFeedUsesUploadFormatsAndSavesOnlyNewNonLiveRows() {
        String channel = MediaSubsection.NASEOJIYU_CHANNEL;
        String regular = "naseojiyu01";
        String shortId = "naseojiyu02";
        String live = "naseojiyu03";
        String removed = "naseojiyu04";
        Media existing = org.mockito.Mockito.spy(Media.builder().youtubeId("9Req_-sWqZU")
                .tab("external").subsection("tab4").mediaTitle("기존 제목").mediaDur("4:00").build());
        Media existingToo = org.mockito.Mockito.spy(Media.builder().youtubeId("bMNF7FhxAek")
                .tab("external").subsection("tab4").mediaTitle("기존 제목 2").mediaDur("3:20").build());
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, List.of(
                new MediaNavService.TabDef("external", "외부 콘텐츠", "", "", "",
                        List.of(new MediaNavService.SubDef("tab4", "나 서 지 유 브이로그"))),
                new MediaNavService.TabDef("shorts", "Shorts & 릴스", "", "", "",
                        List.of(new MediaNavService.SubDef("preview", "미리보기"))))));
        when(youtube.latestChannelFeeds(any())).thenAnswer(call -> {
            assertThat(call.<Set<String>>getArgument(0)).contains(channel);
            return Map.of(channel, List.of(regular, shortId, live, removed, "9Req_-sWqZU", "bMNF7FhxAek"));
        });
        when(mediaRepository.findByYoutubeIdIn(any())).thenAnswer(call -> {
            java.util.Collection<String> ids = call.getArgument(0);
            List<Media> found = new java.util.ArrayList<>();
            if (ids.contains("9Req_-sWqZU")) found.add(existing);
            if (ids.contains("bMNF7FhxAek")) found.add(existingToo);
            return found;
        });
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of(removed));
        when(youtube.fetchChannelVideos(any())).thenAnswer(call -> {
            assertThat(call.<Set<String>>getArgument(0)).containsExactlyInAnyOrder(regular, shortId, live);
            return List.of(clip(regular, "일상 팬캠", "", channel, "나서지유", false, 100),
                    clip(shortId, "주말 팬캠", "", channel, "나서지유", true, 100),
                    new YoutubeDataApiClient.ChannelVideo(live, "생방송", "2026-12-01", "0:00", "PT0S",
                            100L, "live", channel, "나서지유", ""));
        });
        when(youtube.listUploadFormatVideoIds(channel, true, 1)).thenReturn(List.of(shortId, live));
        when(youtube.listUploadFormatVideoIds(channel, false, 1)).thenReturn(List.of(regular));
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        assertThat(pollFeeds().inserted()).isEqualTo(2);
        verify(youtube).resolveUploadsPlaylist(null, channel);
        verify(youtube, never()).fetchChannelAudiences(any());
        verify(fancamChannels, never()).saveAll(any());
        verify(existing, never()).setTab(any());
        verify(existing, never()).setSubsection(any());
        verify(existing, never()).setArtists(any());
        verify(existing, never()).setMediaTitle(any());
        verify(existingToo, never()).setTab(any());
        verify(existingToo, never()).setSubsection(any());
        verify(existingToo, never()).setArtists(any());
        verify(existingToo, never()).setMediaTitle(any());
        assertThat(existing.getMediaTitle()).isEqualTo("기존 제목");
        assertThat(existingToo.getMediaTitle()).isEqualTo("기존 제목 2");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Media::getYoutubeId, Media::getTab, Media::getSubsection)
                .containsExactlyInAnyOrder(tuple(regular, "external", "tab4"), tuple(shortId, "shorts", "preview"));
        assertThat(saved.getValue()).noneMatch(row -> "9Req_-sWqZU".equals(row.getYoutubeId())
                || "bMNF7FhxAek".equals(row.getYoutubeId()));
    }

    @Test
    void fullSyncUsesDesignatedUploadsAndFormatsWithLowSubscriberCount() {
        String channel = MediaSubsection.NASEOJIYU_CHANNEL;
        String fresh = "naseojiyu01";
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, List.of(
                new MediaNavService.TabDef("vlog", "나서지유 브이로그", "", "", "", List.of()))));
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist("triplescosmos", "UCJnL-TBcsYrF2SLs7tmiC8Q")).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 0)).thenReturn(List.of());
        lenient().when(youtube.resolveUploadsPlaylist(null, channel)).thenReturn("UU-naseojiyu");
        when(youtube.listUploadedVideoIds("UU-naseojiyu", 0)).thenReturn(List.of(fresh));
        lenient().when(youtube.listUploadFormatVideoIds(channel, false, 0)).thenReturn(List.of(fresh));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                clip(fresh, "브이로그", "", channel, "나서지유", true, 100)));
        lenient().when(youtube.fetchChannelAudiences(eq(List.of(channel))))
                .thenReturn(Map.of(channel, new YoutubeDataApiClient.ChannelAudience(9_820L, "")));
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        assertThat(service.syncFull().inserted()).isEqualTo(1);
        verify(youtube).resolveUploadsPlaylist(null, channel);
        verify(youtube).listUploadFormatVideoIds(channel, true, 0);
        verify(youtube).listUploadFormatVideoIds(channel, false, 0);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Media::getYoutubeId, Media::getTab, Media::getSubsection)
                .containsExactly(tuple(fresh, "vlog", ""));
    }

    @Test
    void keywordChannelIsAbsentFromFeedAndPlaylistRequestsWithoutAMatchingTab() {
        String channel = MediaSubsection.NASEOJIYU_CHANNEL;
        when(youtube.latestChannelFeeds(any())).thenAnswer(call -> {
            assertThat(call.<Set<String>>getArgument(0)).doesNotContain(channel);
            return Map.of();
        });

        assertThat(pollFeeds().inserted()).isZero();
        verify(youtube, never()).resolveUploadsPlaylist(isNull(), eq(channel));
        verify(youtube, never()).listUploadFormatVideoIds(eq(channel), anyBoolean(), anyInt());
        verify(mediaRepository, never()).saveAll(any());
    }

    @Test
    void inactiveKeywordChannelFromNamuOrHashtagIsNotSaved() {
        String channel = MediaSubsection.NASEOJIYU_CHANNEL;
        String namuId = "namunaseo01";
        String hashId = "hashnaseo01";
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist("triplescosmos", "UCJnL-TBcsYrF2SLs7tmiC8Q")).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 0)).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of(namuId));
        when(youtube.searchHashtagVideoIds(any(), anyInt())).thenReturn(List.of(hashId));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                clip(namuId, "나무위키에서 온 일상", "", channel, "나서지유", false, 100),
                clip(hashId, "해시태그 일상 #트리플에스 #tripleS", "#트리플에스 #tripleS", channel, "나서지유", true, 100)));
        lenient().when(youtube.fetchChannelAudiences(any()))
                .thenReturn(Map.of(channel, new YoutubeDataApiClient.ChannelAudience(9_820L, "")));
        lenient().when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        assertThat(service.syncFull().inserted()).isZero();
        verify(youtube, never()).resolveUploadsPlaylist(isNull(), eq(channel));
        verify(youtube, never()).listUploadFormatVideoIds(eq(channel), anyBoolean(), anyInt());
        verify(mediaRepository, never()).saveAll(any());
    }

    private MediaChannelSyncService.Result pollFeeds() {
        return ReflectionTestUtils.invokeMethod(service, "syncFeeds");
    }

    @Test
    void importsOnlyNewQualifiedHashtagVideosAndPreservesStoredFanUploads() {
        String publisher = "UCqq-ovGE01ErlXakPihhKDA";
        String smallPublisher = "UCEIi7zFR_wE23jFncVtd6-A";
        String fanPublisher = "UCHztIyDNlLlZ6JA85a6BdCw";
        String freshId = "Xrb5m74vT4o";
        String existingId = "HuD6ph0-ju0";
        String lowViewsId = "gOQ315I5yPs";
        String lowSubscribersId = "Yb0GtMc9Axc";
        String fanId = "PR6mJ59QMNc";
        String removedId = "ErasedVid01";
        Media existing = Media.builder().youtubeId(existingId).tab("shorts").build();
        Media fan = Media.builder().youtubeId(fanId).tab("contents").build();
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of(removedId.toLowerCase(java.util.Locale.ROOT)));
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(youtube.searchHashtagVideoIds(eq("#트리플에스|#tripleS"), eq(2)))
                .thenReturn(List.of(freshId, existingId, lowViewsId, lowSubscribersId, fanId, removedId));
        when(youtube.fetchChannelAudiences(any())).thenReturn(java.util.Map.of(
                publisher, new YoutubeDataApiClient.ChannelAudience(10_001L, ""),
                smallPublisher, new YoutubeDataApiClient.ChannelAudience(9_999L, "")));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                taggedVideo(freshId, publisher, "방송사", 10_000L),
                taggedVideo(existingId, publisher, "방송사", 10_000L),
                taggedVideo(lowViewsId, publisher, "방송사", 9_999L),
                taggedVideo(lowSubscribersId, smallPublisher, "방송사", 10_000L),
                taggedVideo(removedId, publisher, "방송사", 10_000L),
                taggedVideo(fanId, fanPublisher, "팬편집 채널", 50_000L)));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(existing, fan));
        when(artistRepository.findAll()).thenReturn(List.of(artist("윤서연", "seoyeon")));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isEqualTo(1);
        assertThat(existing.getTab()).isEqualTo("shorts");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> inserted = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(inserted.capture());
        assertThat(inserted.getValue()).extracting(Media::getYoutubeId, Media::getTab, Media::isCuratedTab)
                .containsExactly(tuple(freshId, "external", true));
        verify(mediaRepository, never()).deleteAll(any());
    }

    @Test
    void artistCollaborationsUseVerifiedShortsFormatAndPreserveExistingVideos() {
        String channel = "UChhKBlh_wvspTh5n4mL0b5g";
        String movedId = "lpSwGjGg1v8";
        String newId = "q6OFcMlAUuY";
        String regularId = "regularAA01";
        String noGroupTag = "otherShort1";
        String impersonator = "otherShort2";
        when(youtube.fetchChannelAudiences(any())).thenReturn(
                java.util.Map.of(channel, new YoutubeDataApiClient.ChannelAudience(12_000L, "")));
        Media existing = Media.builder().youtubeId(movedId).tab("external").curatedTab(true)
                .mediaTitle("직접 수정한 제목").description("보존할 상세 설명").build();
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus(), new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadFormatVideoIds(any(), anyBoolean(), anyInt())).thenAnswer(call ->
                channel.equals(call.getArgument(0)) && Boolean.TRUE.equals(call.getArgument(1))
                        ? List.of(movedId, newId, noGroupTag) : List.of());
        when(youtube.searchHashtagVideoIds(any(), anyInt())).thenAnswer(call ->
                "#트리플에스|#tripleS".equals(call.getArgument(0)) ? List.of(regularId, impersonator) : List.of());
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                collaborationVideo(movedId, channel, "with #tripleS #트리플에스 #나경"),
                collaborationVideo(newId, channel, "with #트리플에스 #tripleS #연지"),
                collaborationVideo(regularId, channel, "#shorts 일반 영상 #tripleS"),
                collaborationVideo(noGroupTag, channel, "다른 가수 #shorts"),
                collaborationVideo(impersonator, "UC1234567890123456789012", "#tripleS #shorts 팬 채널")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(existing));
        when(artistRepository.findAll()).thenReturn(List.of(artist("곽연지", "YeonJi")));

        var first = service.syncFull();
        assertThat(first.inserted()).isEqualTo(1);
        assertThat(first.updated()).isZero();
        assertThat(existing.getTab()).isEqualTo("external");
        assertThat(existing.getMediaTitle()).isEqualTo("직접 수정한 제목");
        assertThat(existing.getDescription()).isEqualTo("보존할 상세 설명");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> inserted = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(inserted.capture());
        assertThat(inserted.getValue()).extracting(Media::getYoutubeId, Media::getTab, Media::isCuratedTab)
                .containsExactly(tuple(newId, "shorts", true));

        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(existing, inserted.getValue().get(0)));
        var second = service.syncFull();
        assertThat(second.inserted()).isZero();
        assertThat(second.updated()).isZero();
        verify(mediaRepository, never()).deleteAll(any());
    }

    @Test
    void importsKoreanMemberHashtagVideosAboveTenThousandSubscribers() {
        String channel = "UCbroadchannel0123456789";
        String small = "UCsmallchannel0123456789";
        String kept = "korTag00001";
        String lowViews = "lowView0001";
        String lowSubs = "lowSub00001";
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(youtube.searchVideoPage(any(), isNull(), isNull(), eq("viewCount"))).thenReturn(
                new YoutubeDataApiClient.SearchPage(List.of(kept, lowViews, lowSubs), ""));
        when(youtube.fetchChannelAudiences(any())).thenReturn(java.util.Map.of(
                channel, new YoutubeDataApiClient.ChannelAudience(10_001L, ""),
                small, new YoutubeDataApiClient.ChannelAudience(10_000L, "")));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                described(kept, channel, "방송 채널", 10_000L, "자세히\n#윤서연 #서연 #트리플에스 #tripleS"),
                described(lowViews, channel, "방송 채널", 9_999L, "자세히\n#혜린 #정혜린"),
                described(lowSubs, small, "작은 채널", 10_000L, "자세히\n#지우 #지연")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of(artist("윤서연", "seoyeon")));
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncSearch();

        assertThat(result.inserted()).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> inserted = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository, atLeastOnce()).saveAll(inserted.capture());
        assertThat(inserted.getValue()).extracting(Media::getYoutubeId, Media::getTab, Media::isCuratedTab)
                .containsExactly(tuple(kept, "external", true));
        assertThat(inserted.getValue().get(0).getArtists()).extracting(Artist::getName).containsExactly("윤서연");
        verify(youtube).searchVideoPage(eq("#트리플에스"), isNull(), isNull(), eq("viewCount"));
        verify(youtube, times(11)).searchVideoPage(any(), isNull(), isNull(), eq("viewCount"));
        verify(youtube, times(7)).searchHashtagVideoIds(any(), eq(1));
    }

    @Test
    void repeatedSearchKeepsGroupVideosAndDropsUnrelatedNames() {
        String big = "UCbigchannel00000000000001";
        String low = "UClowchannel00000000000001";
        String exact = "UCexactchannel000000000001";
        String hidden = "UChiddenchannel00000000001";
        String show = "UCqq-ovGE01ErlXakPihhKDA";
        String official = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        String fancamChannel = "UCfancamchannel0000000001";
        List<YoutubeDataApiClient.ChannelVideo> videos = List.of(
                clip("okshort0001", "코토네 챌린지 #트리플에스 #tripleS", "무대", show, "1theK", true, 12_000),
                clip("okplainsh1", "코토네 트리플에스 tripleS 챌린지", "본문 표기", show, "1theK", true, 12_000),
                clip("oklong00001", "방송 무대", "#트리플에스 #tripleS #서연", big, "방송", false, 20_000),
                clip("okplain0001", "트리플에스 코토네 tripleS 무대", "#코토네", big, "방송", false, 20_000),
                clip("okofficial1", "논란이 생긴 Fanmade", "공식 채널", official, "tripleS", false, 20_000),
                clip("badopen0001", "코토네 챌린지 #트리플에스 #tripleS", "무대", big, "방송", true, 12_000),
                clip("badsexy0001", "코토네 섹시 무대", "#트리플에스 #tripleS #코토네", big, "방송", false, 20_000),
                clip("badidol0001", "IVE와 코토네 무대", "#트리플에스 #tripleS #코토네", big, "방송", false, 20_000),
                clip("badcamhist1", "코토네 fancam", "#트리플에스 #tripleS #코토네", fancamChannel, "팬", false, 20_000),
                clip("badclean001", "코토네 무대", "#트리플에스 #tripleS #코토네", fancamChannel, "팬", false, 20_000),
                clip("okstyled001", "tripleS 코토네 Fantastic challenge", "", big, "방송", true, 12_000),
                clip("okhash00001", "코토네", "#tripleS", big, "방송", true, 12_000),
                clip("okkorean001", "코토네의 챌린지", "트리플에스의 코토네", big, "방송", true, 12_000),
                clip("okattach001", "코토네", "tripleS와 함께", big, "방송", true, 12_000),
                clip("okcaps00001", "TRIPLES 코토네 stage", "", big, "방송", true, 12_000),
                clip("badtwice001", "트와이스 다현 모음", "#다현 #TWICE", big, "TWICE", false, 80_000),
                clip("badssera001", "르세라핌 김채원 직캠", "#채원", big, "LE SSERAFIM", false, 50_000),
                clip("badomg00001", "오마이걸 유빈 예능", "#유빈", big, "OH MY GIRL", false, 30_000),
                clip("badomglong1", "오마이걸 유빈 직캠", "#트리플에스 #유빈", big, "OH MY GIRL", false, 30_000),
                clip("badtaralong", "티아라 지연 직캠", "#트리플에스 #지연", big, "티아라", false, 20_000),
                clip("badonlymem1", "멤버 출연 영상", "#다현 #채원 #유빈 #서연", big, "이름 모음", false, 40_000),
                clip("badmath0001", "Lynn explains Pythagorean triples", "number theory", big, "Numberphile", true, 100_000),
                clip("badverb0001", "Dahyun triples her score", "gaming", big, "Game Channel", true, 20_000),
                clip("badvlog0001", "지연 브이로그", "this triples my day", big, "일상", true, 15_000),
                clip("badlower001", "코토네", "triples와 함께", big, "방송", true, 12_000),
                clip("badcapT0001", "코토네 Triples challenge", "", big, "방송", true, 12_000),
                clip("badfancam01", "코토네 팬캠", "#트리플에스", fancamChannel, "팬", true, 12_000),
                clip("badfanhash1", "코토네", "#트리플에스 #fancam", fancamChannel, "팬", true, 12_000),
                clip("badneg00001", "코토네 열애설", "#트리플에스", big, "방송", true, 12_000),
                clip("badneglong1", "코토네 논란 정리", "#트리플에스 #코토네", big, "방송", false, 20_000),
                clip("badtara0001", "티아라 지연 컴백", "#트리플에스 #지연", big, "티아라", true, 20_000),
                clip("badhomlong1", "아나운서 김수민 인터뷰", "#트리플에스 #수민", big, "뉴스", false, 20_000),
                clip("badnomem001", "tripleS 챌린지", "#코토네", big, "방송", true, 12_000),
                clip("badpyth0001", "The beauty of Pythagorean triples", "a math lecture", big, "Numberphile", false, 200_000),
                clip("badlowsub01", "tripleS 코토네", "#트리플에스", low, "작은 채널", true, 50_000),
                clip("badexact001", "tripleS 코토네", "#트리플에스", exact, "만 명 채널", true, 50_000),
                clip("badhidden01", "tripleS 코토네", "#트리플에스", hidden, "비공개 구독자", true, 50_000),
                clip("badviews001", "방송 무대", "#트리플에스 #서연", big, "방송", false, 9_999));
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of("okofficial1"));
        when(removals.findRemovedYoutubeIds()).thenReturn(Set.of());
        when(transactionManager.getTransaction(any())).thenAnswer(invocation -> new SimpleTransactionStatus());
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(artistRepository.findAll()).thenReturn(List.of(artist("윤서연", "seoyeon"), artist("김채연", "chaeyeon")));
        when(youtube.fetchChannelVideos(any())).thenReturn(videos);
        when(youtube.searchVideoPage(any(), any(), any(), any())).thenReturn(
                new YoutubeDataApiClient.SearchPage(videos.stream().map(YoutubeDataApiClient.ChannelVideo::id).toList(), ""));
        when(youtube.hasUploadFormat(any(), any(), anyBoolean())).thenAnswer(call -> {
            boolean shorts = call.getArgument(2);
            boolean isShort = "PT30S".equals(videoIso(videos, call.getArgument(1)));
            return shorts == isShort;
        });
        when(youtube.fetchChannelAudiences(anyCollection())).thenAnswer(call -> {
            Map<String, YoutubeDataApiClient.ChannelAudience> audiences = new LinkedHashMap<>();
            for (String channel : call.<java.util.Collection<String>>getArgument(0)) {
                if (low.equals(channel)) audiences.put(channel, new YoutubeDataApiClient.ChannelAudience(9_999, ""));
                else if (exact.equals(channel)) audiences.put(channel, new YoutubeDataApiClient.ChannelAudience(10_000, ""));
                else if (hidden.equals(channel)) audiences.put(channel, new YoutubeDataApiClient.ChannelAudience(0, "", false));
                else audiences.put(channel, new YoutubeDataApiClient.ChannelAudience(20_000, ""));
            }
            return audiences;
        });
        Set<String> expected = Set.of("okshort0001", "okplainsh1", "oklong00001", "okplain0001");

        for (int run = 1; run <= 3; run++) {
            clearInvocations(mediaRepository);
            service.syncSearch();
            @SuppressWarnings("unchecked")
            ArgumentCaptor<List<Media>> inserted = ArgumentCaptor.forClass(List.class);
            verify(mediaRepository, atLeastOnce()).saveAll(inserted.capture());
            Set<String> saved = inserted.getAllValues().stream().flatMap(List::stream)
                    .map(Media::getYoutubeId).collect(java.util.stream.Collectors.toSet());
            assertThat(saved).as("run %s", run).containsExactlyInAnyOrderElementsOf(expected);
        }
    }

    @Test
    void searchSchedulerChecksForDueSlices() throws Exception {
        Scheduled scheduled = MediaChannelSyncService.class.getMethod("scheduledSearch").getAnnotation(Scheduled.class);
        assertThat(scheduled.fixedDelay()).isEqualTo(15_000);
        assertThat(scheduled.initialDelay()).isEqualTo(10_000);
        assertThat(scheduled.cron()).isEmpty();
        assertThat(scheduled.scheduler()).isEqualTo("mediaSyncScheduler");
    }

    @Test
    void officialLongFormRepeatsEveryMinuteAndExternalLongFormEverySixHours() throws Exception {
        Scheduled latest = MediaChannelSyncService.class.getMethod("scheduledLatest").getAnnotation(Scheduled.class);
        assertThat(latest.fixedDelayString()).isEqualTo("${media.sync.latest-ms:60000}");
        assertThat(latest.scheduler()).isEqualTo("mediaSyncScheduler");
        assertThat(latest.initialDelayString()).isEqualTo("${media.sync.initial-delay-ms:5000}");
        assertThat(Long.parseLong(latest.fixedDelayString().substring(latest.fixedDelayString().lastIndexOf(':') + 1,
                latest.fixedDelayString().length() - 1))).isEqualTo(60_000L);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 3)).thenReturn(List.of("longform001"));
        YoutubeDataApiClient.ChannelVideo officialLong = clip(
                "longform001", "tripleS 연습실", "", "UCJnL-TBcsYrF2SLs7tmiC8Q", "tripleS official", false, 1_000L);
        YoutubeDataApiClient.ChannelVideo externalLong = new YoutubeDataApiClient.ChannelVideo(
                "externallong", "Girls Never Die - tripleS - Music Bank", "2024-05-17", "8:00", "PT8M",
                20_000L, "none", "UCKBSkpopxxxxxxxxxxxxx", "KBS Kpop", "Music Bank #트리플에스 #tripleS");
        when(youtube.fetchChannelVideos(any())).thenAnswer(call -> {
            java.util.Collection<String> ids = call.getArgument(0);
            java.util.List<YoutubeDataApiClient.ChannelVideo> found = new java.util.ArrayList<>();
            if (ids.contains("longform001")) found.add(officialLong);
            if (ids.contains("externallong")) found.add(externalLong);
            return found;
        });
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result minute = service.syncLatest();

        assertThat(minute.inserted()).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> first = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(first.capture());
        assertThat(first.getValue()).extracting(Media::getYoutubeId, Media::getTab)
                .containsExactly(tuple("longform001", "contents"));
        verify(namu, never()).videoIds();

        when(namu.videoIds()).thenReturn(List.of("externallong"));
        clearInvocations(mediaRepository);
        MediaChannelSyncService.Result hourly = service.syncSearch();

        assertThat(hourly.inserted()).isEqualTo(2);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> second = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(second.capture());
        assertThat(second.getValue()).extracting(Media::getYoutubeId, Media::getTab)
                .containsExactlyInAnyOrder(tuple("longform001", "contents"), tuple("externallong", "music"));
        assertThat(second.getValue()).noneMatch(row -> "shorts".equals(row.getTab()));
    }

    private static YoutubeDataApiClient.ChannelVideo clip(String id, String title, String description, String channel,
                                                           String channelTitle, boolean shorts, long views) {
        String clock = shorts ? "0:30" : "8:00";
        String iso = shorts ? "PT30S" : "PT8M";
        return new YoutubeDataApiClient.ChannelVideo(id, title, "2026-12-01", clock, iso, views, "none",
                channel, channelTitle, description);
    }

    private static String videoIso(List<YoutubeDataApiClient.ChannelVideo> videos, String id) {
        return videos.stream().filter(video -> video.id().equals(id)).map(YoutubeDataApiClient.ChannelVideo::isoDuration)
                .findFirst().orElse("");
    }

    private static YoutubeDataApiClient.ChannelVideo described(String id, String channel, String name, long views, String description) {
        return new YoutubeDataApiClient.ChannelVideo(id, "멤버 출연 영상", "2026-11-26",
                "3:15", "PT3M15S", views, "none", channel, name, description);
    }

    private static YoutubeDataApiClient.ChannelVideo collaborationVideo(String id, String channel, String title) {
        return new YoutubeDataApiClient.ChannelVideo(id, title, "2026-11-26",
                "0:30", "PT30S", title.startsWith("with ") ? 12_000L : 781L, "none", channel, "BOYNEXTDOOR", "");
    }

    private static YoutubeDataApiClient.ChannelVideo taggedVideo(String id, String channel, String name, long views) {
        return new YoutubeDataApiClient.ChannelVideo(id, "외부 영상 #TripleS #트리플에스 #서연", "2026-11-26",
                "3:15", "PT3M15S", views, "none", channel, name, "");
    }

    @BeforeEach
    void setUp() {
        MediaShortsPolicy policy = new MediaShortsPolicy(youtube);
        ReflectionTestUtils.setField(policy, "officialChannelId", "UCJnL-TBcsYrF2SLs7tmiC8Q");
        service = new MediaChannelSyncService(youtube, namu, mediaRepository, artistRepository, transactionManager,
                new com.example.triplesweb.media.MediaCatalogCache(), removals, policy, fancamChannels, mediaNav, groups,
                org.mockito.Mockito.mock(MediaService.class), new MediaSyncWindow(clock), clock,
                new com.example.triplesweb.infra.YoutubeQuotaLedger(clock, null));
        var tabs = new java.util.ArrayList<>(MediaNavService.defaults());
        tabs.set(0, new MediaNavService.TabDef("mv", "MV", "", "", "",
                List.of(new MediaNavService.SubDef("video", "뮤비"))));
        tabs.set(tabs.size() - 1, new MediaNavService.TabDef("external", "외부 콘텐츠", "", "", "",
                List.of(new MediaNavService.SubDef("chaeyeon", "13년차 신인 김채연"))));
        lenient().when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, tabs));
        ReflectionTestUtils.setField(service, "handle", "triplescosmos");
        ReflectionTestUtils.setField(service, "channelId", "UCJnL-TBcsYrF2SLs7tmiC8Q");
        ReflectionTestUtils.setField(service, "latestPages", 3);
        ReflectionTestUtils.setField(service, "externalLatestPages", 1);
        ReflectionTestUtils.setField(service, "externalFullPages", 2);
        ReflectionTestUtils.setField(service, "externalHandles", "1theKOriginals,SBSKPOP,SBSKPOP_ZOOM,KBSKpop,Mnet,MnetM2");
        ReflectionTestUtils.setField(service, "mvPlaylistId", "PLZlIsCBsz6M2cLA3F93I-snMa0sjAjAeY");
        ReflectionTestUtils.setField(service, "enabled", true);
        lenient().when(namu.videoIds()).thenReturn(List.of());
        lenient().when(namu.externalVideoIds()).thenReturn(List.of());
        lenient().when(youtube.searchVideoIds(any(), any(), anyInt())).thenReturn(List.of());
        lenient().when(youtube.resolveChannelId(any())).thenReturn(null);
        lenient().when(youtube.fetchChannelAudiences(anyCollection())).thenAnswer(call -> {
            Map<String, YoutubeDataApiClient.ChannelAudience> audiences = new LinkedHashMap<>();
            for (String channel : call.<java.util.Collection<String>>getArgument(0)) {
                audiences.put(channel, new YoutubeDataApiClient.ChannelAudience(20_000L, ""));
            }
            return audiences;
        });
        lenient().when(youtube.listUploadedVideoIds(eq("PLZlIsCBsz6M2cLA3F93I-snMa0sjAjAeY"), anyInt()))
                .thenReturn(List.of("abcdefghijk"));
    }

    @Test
    void insertsNewVideosAndSkipsLive() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist("triplescosmos", "UCJnL-TBcsYrF2SLs7tmiC8Q")).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 0)).thenReturn(List.of("abcdefghijk", "livevideo00"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                video("abcdefghijk", "tripleS 'Andless' Official MV", "PT3M11S", "none"),
                video("livevideo00", "Live now", "PT0S", "live")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        Artist seoyeon = artist("서연", "SeoYeon");
        when(artistRepository.findAll()).thenReturn(List.of(seoyeon));
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.scanned()).isEqualTo(2);
        assertThat(result.inserted()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        Media saved = captor.getValue().get(0);
        assertThat(saved.getYoutubeId()).isEqualTo("abcdefghijk");
        assertThat(saved.getTab()).isEqualTo("mv");
        assertThat(saved.getMediaTitle()).isEqualTo("tripleS 'Andless' Official MV");
        assertThat(saved.getDescription()).isEmpty();
        assertThat(saved.getViewCount()).isEqualTo(10L);
        assertThat(saved.getMediaDur()).isEqualTo("3:11");
        assertThat(saved.getPublishedOn()).isEqualTo(LocalDate.of(2024, 5, 6));
    }

    @Test
    void automaticImportsRejectSmallAndHiddenChannelsAcrossBothFormats() {
        String official = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        String small = "UCchannelBelowThreshold";
        String hidden = "UCchannelWithHiddenSubs";
        String confirmed = "official001";
        String smallShort = "smallshort1";
        String smallLong = "smalllong01";
        String hiddenLong = "hiddenlong1";
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 3)).thenReturn(List.of(confirmed, smallShort, smallLong, hiddenLong));
        when(youtube.listUploadFormatVideoIds(official, true, 3)).thenReturn(List.of(confirmed, smallShort));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                described(confirmed, official, "tripleS official", 10_000L, "#윤서연"),
                described(smallShort, small, "tripleS official", 30_000L, "#트리플에스"),
                described(smallLong, small, "Publisher Official", 30_000L, "#트리플에스"),
                described(hiddenLong, hidden, "Publisher Official", 30_000L, "#트리플에스")));
        when(youtube.fetchChannelAudiences(any())).thenReturn(Map.of(
                official, new YoutubeDataApiClient.ChannelAudience(10_001, ""),
                small, new YoutubeDataApiClient.ChannelAudience(10_000, ""),
                hidden, new YoutubeDataApiClient.ChannelAudience(50_000, "", false)));

        var result = service.syncLatest();

        assertThat(result.inserted()).isEqualTo(1);
        assertThat(result.skipped()).isEqualTo(3);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> inserted = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(inserted.capture());
        assertThat(inserted.getValue()).extracting(Media::getYoutubeId, Media::getTab)
                .containsExactly(tuple(confirmed, "shorts"));
    }

    @Test
    void keepsAdminMetadataOnExistingRows() {
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of("abcdefghijk"));
        Artist tagged = artist("서연", "SeoYeon");
        Media existing = Media.builder()
                .youtubeId("abcdefghijk")
                .tab("signal")
                .mediaTitle("관리자 제목")
                .mediaDur("3:11")
                .viewCount(99L)
                .description("\u200b관리자 설명")
                .publishedOn(LocalDate.of(2024, 1, 1))
                .build();
        existing.setArtists(Set.of(tagged));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(existing));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isZero();
        assertThat(result.updated()).isZero();
        assertThat(existing.getChannelId()).isNull();
        assertThat(existing.getViewCount()).isEqualTo(99L);
        assertThat(existing.getPublishedOn()).isEqualTo(LocalDate.of(2024, 1, 1));
        assertThat(existing.getMediaTitle()).isEqualTo("관리자 제목");
        assertThat(existing.getTab()).isEqualTo("signal");
        assertThat(existing.getDescription()).isEqualTo("\u200b관리자 설명");
        assertThat(existing.getArtists()).containsExactly(tagged);
        verify(mediaRepository, never()).saveAll(any());
    }

    @Test
    void matchesMemberNamesOnNewRows() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 0)).thenReturn(List.of("membervid01"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                video("membervid01", "서연 SIGNAL", "PT0M40S", "none")));
        Artist seoyeon = artist("서연", "SeoYeon");
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of(seoyeon));
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.syncFull();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        assertThat(captor.getValue().get(0).getArtists()).containsExactly(seoyeon);
        assertThat(captor.getValue().get(0).getTab()).isEqualTo("signal");
    }

    @Test
    void insertsOnlyNamuLinkedVideosAsExternalAndFancam() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of("externvideo1", "fancamvideo"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "externvideo1", "GAP CRUSH #tripleS", "2024-05-06", "4:12", "PT4M12S",
                        10L, "none", "UC1thekxxxxxxxxxxxxxxx", "1theK Originals", "#트리플에스 #tripleS"),
                new YoutubeDataApiClient.ChannelVideo(
                        "fancamvideo", "트리플에스 직캠 Rising", "2024-05-06", "3:11", "PT3M11S",
                        10L, "none", "UCSBSkpopxxxxxxxxxxxxx", "SBS KPOP ZOOM", "직캠 #트리플에스 #tripleS")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isEqualTo(2);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(Media::getTab).containsExactlyInAnyOrder("external", "fancam");
        verify(mediaRepository, never()).deleteAll(any());
    }

    @Test
    void missingNamuSourcesUseVerifiedPublisherUploadsAndKeepFiltering() {
        String officialChannel = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        String publisherChannel = "UCMnetxxxxxxxxxxxxxxxxxx";
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist("triplescosmos", officialChannel)).thenReturn("UU1");
        when(youtube.resolveUploadsPlaylist(null, publisherChannel)).thenReturn("UU-Mnet");
        when(youtube.resolveChannelId("Mnet")).thenReturn(publisherChannel);
        when(youtube.listUploadedVideoIds("UU1", 3)).thenReturn(List.of());
        when(youtube.listUploadedVideoIds("UU-Mnet", 1))
                .thenReturn(List.of("musicbank01", "thirdparty1", "otherartist", "fanmadevid1", "unknownvid1"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo("musicbank01", "tripleS - Rising Music Bank", "2024-05-06",
                        "3:10", "PT3M10S", 10L, "none", publisherChannel, "Mnet K-POP", "#트리플에스 #tripleS"),
                new YoutubeDataApiClient.ChannelVideo("thirdparty1", "tripleS 인터뷰", "2024-05-06",
                        "5:30", "PT5M30S", 10L, "none", publisherChannel, "Mnet K-POP", "#트리플에스 #tripleS"),
                new YoutubeDataApiClient.ChannelVideo("otherartist", "LE SSERAFIM - EASY Music Bank #tripleS", "2024-05-06",
                        "3:50", "PT3M50S", 10L, "none", publisherChannel, "Mnet K-POP", "#트리플에스 #tripleS"),
                new YoutubeDataApiClient.ChannelVideo("fanmadevid1", "tripleS Rising fan edit", "2024-05-06",
                        "3:14", "PT3M14S", 10L, "none", publisherChannel, "Mnet K-POP", "fanmade"),
                new YoutubeDataApiClient.ChannelVideo("unknownvid1", "tripleS 직캠 Rising", "2024-05-06",
                        "3:20", "PT3M20S", 10L, "none", "UCunknown", "Unrelated", "#tripleS")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());

        assertThat(service.syncSearch().inserted()).isEqualTo(2);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Media::getYoutubeId, Media::getTab)
                .containsExactlyInAnyOrder(tuple("musicbank01", "music"), tuple("thirdparty1", "external"));
    }

    @Test
    void skipsHashtagVideosThatAreNotOnNamu() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of("fanedit00001"));
        when(namu.videoIds()).thenReturn(List.of());
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "fanedit00001", "내가 좋아하는 #tripleS 모음", "2024-05-06", "3:00", "PT3M0S",
                        1L, "none", "UCfanxxxxxxxxxxxxxxx", "랜덤 팬 계정", "팬메이드 #tripleS")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isZero();
        verify(mediaRepository, never()).saveAll(any());
    }

    @Test
    void preservesExistingFanMadeAndUnknownSources() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of("externvideo1"));
        Media junk = Media.builder()
                .youtubeId("fanedit00001")
                .tab("contents")
                .mediaTitle("내가 좋아하는 #tripleS 모음")
                .mediaDur("3:00")
                .viewCount(1L)
                .description("")
                .channelId("UCfanxxxxxxxxxxxxxxx")
                .build();
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "externvideo1", "GAP CRUSH #tripleS", "2024-05-06", "4:12", "PT4M12S",
                        10L, "none", "UC1thekxxxxxxxxxxxxxxx", "1theK Originals", "#트리플에스 #tripleS"),
                new YoutubeDataApiClient.ChannelVideo(
                        "fanedit00001", "내가 좋아하는 #tripleS 모음", "2024-05-06", "3:00", "PT3M0S",
                        1L, "none", "UCfanxxxxxxxxxxxxxxx", "랜덤 팬 계정", "팬메이드 #tripleS")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(junk));
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Media::getYoutubeId).containsExactly("externvideo1");
        verify(mediaRepository, never()).deleteAll(any());
    }

    @Test
    void keepsExistingAllowedSourceWhenNotOnNamu() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of("namuonly001"));
        Media kept = Media.builder()
                .youtubeId("keptsource01")
                .tab("external")
                .mediaTitle("GAP CRUSH #tripleS")
                .mediaDur("4:12")
                .viewCount(10L)
                .description("")
                .channelId("UC1thekxxxxxxxxxxxxxxx")
                .build();
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "namuonly001", "ASSEMBLE24 뮤직뱅크", "2024-05-17", "3:12", "PT3M12S",
                        10L, "none", "UCKBSkpopxxxxxxxxxxxxx", "KBS Kpop", "Music Bank #트리플에스 #tripleS"),
                new YoutubeDataApiClient.ChannelVideo(
                        "keptsource01", "GAP CRUSH #tripleS", "2024-05-06", "4:12", "PT4M12S",
                        10L, "none", "UC1thekxxxxxxxxxxxxxxx", "1theK Originals", "#트리플에스 #tripleS")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(kept));
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isEqualTo(1);
        verify(mediaRepository, never()).deleteAll(any());
    }




    @Test
    void skipsUnknownUploaderEvenWhenListedOnNamu() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of("0RtEjnwfnPI"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "0RtEjnwfnPI",
                        "tripleS - Baby Flower 260614 @ INKIGAYO",
                        "2026-06-14", "3:24", "PT3M24S",
                        234L, "none", "UCfanxxxxxxxxxxxxxxx", "팬 업로드 계정", "Inkigayo")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isZero();
        verify(mediaRepository, never()).saveAll(any());
    }


    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({
            "namuclip001,contents", "fanedit00001,contents", "i-JD4xdrld0,fancam",
            "_iKACnyXSWI,music", "0RtEjnwfnPI,music", "ald1clip001,music"
    })
    void emptyWikiNeverRemovesPreviouslyStoredUploads(String id, String tab) {
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of(id));
        Media existing = Media.builder().youtubeId(id).tab(tab).mediaTitle("저장된 제목").viewCount(42L).build();
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(existing));

        assertThat(service.syncFull().updated()).isZero();
        assertThat(existing.getTab()).isEqualTo(tab);
        assertThat(existing.getViewCount()).isEqualTo(42L);
        assertThat(existing.getMediaTitle()).isEqualTo("저장된 제목");
        verify(youtube, never()).fetchChannelVideos(any());
        verify(mediaRepository, never()).deleteAll(any());
        verify(mediaRepository, never()).saveAll(any());
    }

    @Test
    void verifiedShortsAndRegularVideosStayInPlace() {
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.externalVideoIds()).thenReturn(List.of("0hNuXQ0-FZM", "DRB_vCLbu7A", "tenminutes1"));
        when(youtube.resolveChannelId("1theKOriginals")).thenReturn("UC1thekxxxxxxxxxxxxxxx");
        Media shortClip = Media.builder().youtubeId("0hNuXQ0-FZM").tab("external").curatedTab(true).build();
        Media vlog = Media.builder().youtubeId("DRB_vCLbu7A").tab("external").curatedTab(true).build();
        Media tenMinutes = Media.builder().youtubeId("tenminutes1").tab("external").curatedTab(true).build();
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(shortClip, vlog, tenMinutes));

        service.syncFull();

        assertThat(shortClip.getTab()).isEqualTo("external");
        assertThat(shortClip.isCuratedTab()).isTrue();
        assertThat(vlog.getTab()).isEqualTo("external");
        assertThat(tenMinutes.getTab()).isEqualTo("external");
        verify(mediaRepository, never()).deleteAll(any());
    }

    @Test
    void newMemberShortsUseFormatAndStoredVideosStayInPlace() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UUofficial");
        when(youtube.resolveUploadsPlaylist(isNull(), eq(MediaSubsection.CHAEYEON_CHANNEL))).thenReturn("UUchae");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(youtube.listUploadedVideoIds(eq("UUchae"), eq(0)))
                .thenReturn(List.of("Gf0GALvv4k0", "longform011", "longshort12"));
        lenient().when(youtube.listUploadFormatVideoIds(any(), anyBoolean(), anyInt())).thenReturn(List.of());
        when(youtube.listUploadFormatVideoIds(eq(MediaSubsection.CHAEYEON_CHANNEL), eq(true), eq(0)))
                .thenReturn(List.of("Gf0GALvv4k0", "longshort12"));
        when(youtube.listUploadFormatVideoIds(eq(MediaSubsection.CHAEYEON_CHANNEL), eq(false), eq(0)))
                .thenReturn(List.of("longform011"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "Gf0GALvv4k0", "김채연 안정 연하와 햇살 연상", "2026-12-04", "0:11", "PT11S",
                        14923L, "none", MediaSubsection.CHAEYEON_CHANNEL, "김채연", "#tripleS #트리플에스"),
                new YoutubeDataApiClient.ChannelVideo(
                        "longform011", "짧은 롱폼 브이로그", "2026-12-04", "0:40", "PT40S",
                        100L, "none", MediaSubsection.CHAEYEON_CHANNEL, "김채연", ""),
                new YoutubeDataApiClient.ChannelVideo(
                        "longshort12", "김채연 긴 쇼츠", "2026-12-04", "12:00", "PT12M",
                        10_000L, "none", MediaSubsection.CHAEYEON_CHANNEL, "김채연", "#트리플에스 #tripleS")));
        Media portrait = Media.builder().youtubeId("Gf0GALvv4k0").tab("external").subsection("chaeyeon")
                .mediaTitle("안정 연하와 햇살 연상").mediaDur("0:11").build();
        Media longForm = Media.builder().youtubeId("longform011").tab("external").subsection("chaeyeon")
                .mediaTitle("짧은 롱폼 브이로그").mediaDur("0:40").build();
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(portrait, longForm));
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.syncFull();

        assertThat(portrait.getTab()).isEqualTo("external");
        assertThat(portrait.getSubsection()).isEqualTo("chaeyeon");
        assertThat(longForm.getTab()).isEqualTo("external");
        assertThat(longForm.getSubsection()).isEqualTo("chaeyeon");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(Media::getYoutubeId, Media::getTab)
                .containsExactly(tuple("longshort12", "shorts"));
        verify(youtube, never()).hasUploadFormat(eq(MediaSubsection.CHAEYEON_CHANNEL), eq("Gf0GALvv4k0"), anyBoolean());
    }

    @Test
    void insertsAllowedShortFormClipOnShortsTabEvenOverOneMinute() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of("95eQDCrx8jQ"));
        when(youtube.hasUploadFormat("UCmnetm2xxxxxxxxxxxxx", "95eQDCrx8jQ", true)).thenReturn(true);
        when(youtube.resolveChannelId("MnetM2")).thenReturn("UCmnetm2xxxxxxxxxxxxx");
        when(youtube.fetchChannelAudiences(any())).thenReturn(java.util.Map.of(
                "UCmnetm2xxxxxxxxxxxxx", new YoutubeDataApiClient.ChannelAudience(10_001L, "")));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "95eQDCrx8jQ",
                        "tripleS 김유연 폭풍 칼군무 퍼포먼스 #MCOUNTDOWN #엠카운트다운",
                        "2026-10-24", "1:39", "PT1M39S",
                        10_000L, "none", "UCmnetm2xxxxxxxxxxxxx", "M2", "#tripleS #트리플에스")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        assertThat(captor.getValue().get(0).getTab()).isEqualTo("shorts");
        verify(mediaRepository, never()).deleteAll(any());
    }

    @Test
    void putsNamuSection3VideosOnExternalTab() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of("externvideo1"));
        when(namu.externalVideoIds()).thenReturn(List.of("externvideo1"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "externvideo1", "GAP CRUSH #tripleS", "2024-05-06", "4:12", "PT4M12S",
                        10L, "none", "UC1thekxxxxxxxxxxxxxxx", "1theK Originals", "#트리플에스 #tripleS")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.syncFull();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(Media::getTab).containsExactly("external");
    }


    @Test
    void insertsOtherArtistOfficialShortsWithMemberHashtag() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(youtube.searchVideoIds(any(), any(), anyInt())).thenReturn(List.of("iveshorts01"));
        when(youtube.hasUploadFormat("UCiveofficialxxxxxxxx", "iveshorts01", true)).thenReturn(true);
        when(youtube.fetchChannelAudiences(any())).thenReturn(java.util.Map.of(
                "UCiveofficialxxxxxxxx", new YoutubeDataApiClient.ChannelAudience(10_001L, "")));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "iveshorts01", "stage clip #tripleS #서연", "2026-03-01", "0:28", "PT0M28S",
                        10_000L, "none", "UCiveofficialxxxxxxxx", "IVE Official", "#트리플에스 #tripleS")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of(artist("서연", "SeoYeon")));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isZero();
        verify(mediaRepository, never()).saveAll(any());
    }

    @Test
    void officialMvTitleCanClassifyAnUploadOutsideThePlaylist() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 0)).thenReturn(List.of("notonthepl1"));
        when(youtube.listUploadedVideoIds(eq("PLZlIsCBsz6M2cLA3F93I-snMa0sjAjAeY"), anyInt()))
                .thenReturn(List.of("abcdefghijk"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                video("notonthepl1", "tripleS 'Andless' Official MV", "PT3M11S", "none")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.syncFull();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        assertThat(captor.getValue().get(0).getTab()).isEqualTo("mv");
        assertThat(captor.getValue().get(0).getSubsection()).isEqualTo("video");
    }

    @Test
    void latestSyncDoesNotReadNamuOrSearchYoutube() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 3)).thenReturn(List.of("abcdefghijk"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                video("abcdefghijk", "tripleS 'Andless' Official MV", "PT3M11S", "none")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncLatest();

        assertThat(result.inserted()).isEqualTo(1);
        verify(namu, never()).videoIds();
        verify(youtube, never()).searchVideoIds(any(), any(), anyInt());
        verify(youtube, never()).resolveChannelId(any());
    }

    @Test
    void shortsTabInsertsANewOfficialShortAndLeavesStoredRowsAlone() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.listUploadFormatVideoIds("UCJnL-TBcsYrF2SLs7tmiC8Q", true, 1))
                .thenReturn(List.of("newshort111", "oldshort111"));
        Media existing = Media.builder().youtubeId("oldshort111").tab("mv").mediaTitle("기존 제목")
                .mediaDur("0:11").viewCount(42L).subsection("challenge").build();
        when(mediaRepository.findByYoutubeIdIn(any())).thenAnswer(call -> {
            java.util.Collection<String> requested = call.getArgument(0);
            return requested.contains("oldshort111") ? List.of(existing) : List.of();
        });
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                video("newshort111", "서아 새 쇼츠", "PT30S", "none")));
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.importFreshShorts();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<String>> requested = ArgumentCaptor.forClass(List.class);
        verify(youtube).fetchChannelVideos(requested.capture());
        assertThat(requested.getValue()).containsExactly("newshort111");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Media::getYoutubeId, Media::getTab)
                .containsExactly(tuple("newshort111", "shorts"));
        assertThat(existing.getMediaTitle()).isEqualTo("기존 제목");
        assertThat(existing.getTab()).isEqualTo("mv");
        assertThat(existing.getViewCount()).isEqualTo(42L);
        assertThat(existing.getSubsection()).isEqualTo("challenge");
        verify(mediaRepository, never()).findAllWithArtists();
    }

    @Test
    void searchSyncPutsNamuMusicBankOnMusicTab() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 3)).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of("musicshow01"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "musicshow01", "Girls Never Die - tripleS - Music Bank", "2024-05-17", "3:12", "PT3M12S",
                        10L, "none", "UCKBSkpopxxxxxxxxxxxxx", "KBS Kpop", "Music Bank #트리플에스 #tripleS")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncSearch();

        assertThat(result.inserted()).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(Media::getTab).containsExactly("music");
    }

    @Test
    void latestPlaylistDoesNotCacheAnUnconfirmedShortAsARejection() {
        String official = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        String id = "newshort111";
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist("triplescosmos", official)).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 3)).thenReturn(List.of(id));
        when(youtube.fetchChannelVideos(Set.of(id))).thenReturn(List.of(
                clip(id, "윤서연 챌린지", "", official, "tripleS official", true, 300L)));
        when(youtube.listUploadFormatVideoIds(official, true, 3)).thenReturn(List.of(), List.of(id));
        when(artistRepository.findAll()).thenReturn(List.of(artist("서연", "SeoYeon")));
        when(transactionManager.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());
        assertThat(service.syncLatest().inserted()).isZero();
        assertThat(service.syncLatest().inserted()).isEqualTo(1);
        verify(youtube, times(2)).fetchChannelVideos(Set.of(id));
    }

    @Test
    void minuteTicksSkipPreviouslyCheckedShortsButFetchFreshIds() {
        String channel = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 3)).thenReturn(
                List.of("oldshort111"), List.of("oldshort111"), List.of("oldshort111", "newshort111"));
        when(youtube.listUploadFormatVideoIds(channel, true, 3)).thenReturn(List.of("oldshort111", "newshort111"));
        when(youtube.listUploadFormatVideoIds(channel, false, 3)).thenReturn(List.of());
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(video("oldshort111", "일반 직캠 쇼츠", "PT30S", "none")),
                List.of(video("newshort111", "윤서연 쇼츠", "PT30S", "none")));
        when(transactionManager.getTransaction(any())).thenAnswer(call -> new SimpleTransactionStatus());

        assertThat(service.syncLatest().inserted()).isZero();
        assertThat(service.syncLatest().inserted()).isZero();
        assertThat(service.syncLatest().inserted()).isEqualTo(1);
        verify(youtube, times(2)).fetchChannelVideos(any());
        verify(youtube).fetchChannelVideos(Set.of("newshort111"));
    }

    @Test
    void officialPlaylistRunsEveryMinuteAlongsideRssAndSkipsStoredIds() {
        String official = "UCJnL-TBcsYrF2SLs7tmiC8Q";
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist("triplescosmos", official)).thenReturn("official");
        when(youtube.listUploadedVideoIds("official", 1, 10)).thenReturn(List.of("existing001"));
        when(youtube.latestChannelFeeds(any())).thenReturn(Map.of(official, List.of("existing001")));
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(
                List.of(Media.builder().youtubeId("existing001").build()));
        ReflectionTestUtils.setField(service, "feedEnabled", true);
        service.scheduledLatest();
        time.updateAndGet(instant -> instant.plusSeconds(60));
        service.scheduledLatest();
        verify(youtube, times(2)).latestChannelFeeds(any());
        verify(youtube, times(2)).listUploadedVideoIds("official", 1, 10);
        verify(youtube, never()).fetchChannelVideos(any());
        assertThat(service.status().lastOfficialPlaylistCheckAt()).isEqualTo(time.get());
        assertThat(service.externalSearchReady()).isTrue();
    }

    @Test
    void slicesRunFiveQueriesAtATimeAndRepeatTheDailyRotation() {
        stubEmptySliceSearch();
        for (int slice = 0; slice < 8; slice++) {
            service.scheduledSearch();
            service.scheduledSearch();
            verify(youtube, times((slice + 1) * 5)).searchVideoPage(any(), any(), any(), any());
            if (slice == 4) {
                Instant current = time.get();
                time.set(current.plusSeconds(3600));
                assertThat(service.status().searchSlicesDoneToday()).isZero();
                time.set(current);
            }
            time.updateAndGet(instant -> instant.plusSeconds(7200));
        }
        ArgumentCaptor<String> queries = ArgumentCaptor.forClass(String.class);
        verify(youtube, times(40)).searchVideoPage(queries.capture(), isNull(), isNull(), any());
        assertThat(queries.getAllValues().subList(0, 20))
                .containsExactlyElementsOf(queries.getAllValues().subList(20, 40));
        verify(namu).videoIds();
        verify(namu).externalVideoIds();
        assertThat(service.status().searchSlicesDoneToday()).isEqualTo(3);
    }

    @Test
    void eightAmSlotStillReadsNamuWhenSearchIsDenied() {
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.searchAllowed()).thenReturn(false);
        service.scheduledSearch();
        verify(youtube, never()).searchVideoPage(any(), any(), any(), any());
        verify(namu).videoIds();
        verify(namu).externalVideoIds();
        assertThat(service.status().searchSlicesDoneToday()).isZero();
    }

    @Test
    void eightAmSlotStillReadsNamuWhenEverySearchPageFails() {
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.searchAllowed()).thenReturn(true);
        when(youtube.searchVideoPage(any(), any(), any(), any())).thenReturn(null);
        service.scheduledSearch();
        verify(youtube, times(5)).searchVideoPage(any(), any(), any(), any());
        verify(namu).videoIds();
        verify(namu).externalVideoIds();
        assertThat(service.status().searchSlicesDoneToday()).isZero();
    }

    @Test
    void missedSliceIsDroppedAndStartupRunsOnlyTheCurrentSlice() {
        time.set(Instant.parse("2026-12-20T05:40:00Z"));
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.searchAllowed()).thenReturn(false, true);
        service.scheduledSearch();
        service.scheduledSearch();
        verify(youtube, never()).searchVideoPage(any(), any(), any(), any());
        time.set(Instant.parse("2026-12-20T07:00:00Z"));
        when(youtube.searchVideoPage(any(), any(), any(), any())).thenReturn(
                new YoutubeDataApiClient.SearchPage(List.of(), ""));
        service.scheduledSearch();
        service.scheduledSearch();
        verify(youtube, times(5)).searchVideoPage(any(), any(), any(), any());
        verifyNoInteractions(namu);
        assertThat(service.externalSearchReady()).isTrue();
    }

    @Test
    void scheduledLatestSwallowsMissingKey() {
        when(youtube.hasApiKey()).thenReturn(false);
        service.scheduledLatest();
        verify(youtube, never()).listUploadedVideoIds(any(), anyInt());
    }

    @Test
    void failsWhenKeyIsMissing() {
        when(youtube.hasApiKey()).thenReturn(false);
        assertThatThrownBy(service::syncFull)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("API 키");
    }

    @Test
    void assignsOnlyNewChaeyeonUploadsToHerSubsection() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UUofficial");
        when(youtube.resolveUploadsPlaylist(org.mockito.ArgumentMatchers.isNull(), eq(com.example.triplesweb.media.MediaSubsection.CHAEYEON_CHANNEL)))
                .thenReturn("UUchae");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(youtube.listUploadedVideoIds(eq("UUchae"), eq(0))).thenReturn(List.of("chaeNewVid1", "chaeOldVid1", "chaeNoTag01"));
        when(youtube.searchVideoIds(any(), any(), anyInt())).thenReturn(List.of());
        when(youtube.searchHashtagVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of());
        when(namu.externalVideoIds()).thenReturn(List.of());
        lenient().when(youtube.listUploadFormatVideoIds(any(), anyBoolean(), anyInt())).thenReturn(List.of());
        when(youtube.listUploadFormatVideoIds(MediaSubsection.CHAEYEON_CHANNEL, true, 0))
                .thenReturn(List.of("chaeOldVid1"));
        when(youtube.listUploadFormatVideoIds(MediaSubsection.CHAEYEON_CHANNEL, false, 0))
                .thenReturn(List.of("chaeNewVid1"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "chaeNewVid1", "오늘도 빛나는 김채연", "2026-11-29", "1:14", "PT1M14S",
                        26000L, "none", com.example.triplesweb.media.MediaSubsection.CHAEYEON_CHANNEL, "김채연", ""),
                new YoutubeDataApiClient.ChannelVideo(
                        "chaeNoTag01", "다른 김채연 영상", "2026-11-29", "1:14", "PT1M14S",
                        26000L, "none", com.example.triplesweb.media.MediaSubsection.CHAEYEON_CHANNEL, "김채연", ""),
                new YoutubeDataApiClient.ChannelVideo(
                        "chaeOldVid1", "채연 쇼츠", "2026-10-03", "0:27", "PT27S",
                        80000L, "none", com.example.triplesweb.media.MediaSubsection.CHAEYEON_CHANNEL, "김채연", "#tripleS #트리플에스")));
        Media existing = Media.builder().youtubeId("chaeOldVid1").tab("external").subsection("chaeyeon").mediaTitle("채연 쇼츠").mediaDur("0:27").build();
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(existing));
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isEqualTo(1);
        assertThat(result.updated()).isZero();
        assertThat(existing.getTab()).isEqualTo("external");
        assertThat(existing.getSubsection()).isEqualTo("chaeyeon");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(Media::getYoutubeId, Media::getTab, Media::getSubsection)
                .containsExactly(tuple("chaeNewVid1", "external", "chaeyeon"));
    }

    @Test
    void storedThumbnailShortsAndRegularVideosKeepTheirTabs() {
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UUofficial");
        when(youtube.resolveUploadsPlaylist(isNull(), eq(MediaSubsection.CHAEYEON_CHANNEL))).thenReturn("UUchae");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(youtube.listUploadedVideoIds(eq("UUchae"), eq(0)))
                .thenReturn(List.of("Gf0GALvv4k0", "c00s9INkQ44", "longform011"));
        lenient().when(youtube.listUploadFormatVideoIds(any(), anyBoolean(), anyInt())).thenReturn(List.of());
        Media portrait = Media.builder().youtubeId("Gf0GALvv4k0").tab("external").subsection("chaeyeon")
                .mediaTitle("안정 연하와 햇살 연상").mediaDur("0:11").build();
        Media kept = Media.builder().youtubeId("c00s9INkQ44").tab("shorts").mediaTitle("누가 언니지").mediaDur("0:16").build();
        Media longForm = Media.builder().youtubeId("longform011").tab("external").subsection("chaeyeon")
                .mediaTitle("짧은 롱폼 브이로그").mediaDur("0:40").build();
        when(mediaRepository.findByYoutubeIdIn(any())).thenReturn(List.of(portrait, kept, longForm));

        service.syncFull();

        assertThat(portrait.getTab()).isEqualTo("external");
        assertThat(portrait.getSubsection()).isEqualTo("chaeyeon");
        assertThat(kept.getTab()).isEqualTo("shorts");
        assertThat(longForm.getTab()).isEqualTo("external");
        assertThat(longForm.getSubsection()).isEqualTo("chaeyeon");
    }

    @Test
    void mbcShortsAreDiscoveredWithBothWikiListsPopulatedDespitePriorFancams() {
        String mbc = MediaSubsection.MUSIC_CORE_CHANNEL;
        String a = "ZIq4VUTEIqM";
        String b = "lLzeJCH09BQ";
        ReflectionTestUtils.setField(service, "externalHandles", "MBCkpop");
        when(mediaNav.state()).thenReturn(new MediaNavService.NavState(true, List.of(
                new MediaNavService.TabDef("music", "음방", "", "", "", List.of(new MediaNavService.SubDef("musiccore", "음중"))),
                new MediaNavService.TabDef("shorts", "Shorts & 릴스", "", "", "", List.of()))));
        when(youtube.hasApiKey()).thenReturn(true);
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(namu.videoIds()).thenReturn(List.of("wiki0000001"));
        when(namu.externalVideoIds()).thenReturn(List.of("wiki0000002"));
        when(youtube.resolveUploadsPlaylist("triplescosmos", "UCJnL-TBcsYrF2SLs7tmiC8Q")).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 3)).thenReturn(List.of());
        when(youtube.resolveUploadsPlaylist(null, MediaSubsection.CHAEYEON_CHANNEL)).thenReturn(null);
        when(youtube.resolveChannelId("MBCkpop")).thenReturn(mbc);
        when(youtube.resolveUploadsPlaylist(null, mbc)).thenReturn("UU-mbc");
        when(youtube.listUploadedVideoIds("UU-mbc", 1)).thenReturn(List.of(a, b));
        when(fancamChannels.findAll()).thenReturn(List.of(new com.example.triplesweb.entity.MediaFancamChannel(mbc)));
        when(youtube.fetchChannelVideos(any())).thenAnswer(call -> {
            java.util.Collection<String> ids = call.getArgument(0);
            assertThat(ids).contains(a, b);
            return List.of(
                    new YoutubeDataApiClient.ChannelVideo(a, "[쇼! 음악중심] 이렇게 해야 노래 능룰이 올라가는 편 #tripleS #트리플에스 #서아 #tripleS_Aura #shorts",
                            "2026-12-18", "0:53", "PT53S", 50L, "none", mbc, "MBCkpop", ""),
                    new YoutubeDataApiClient.ChannelVideo(b, "[쇼! 음악중심] 윤서연의 눈에는 감동이 있다 #tripleS #트리플에스 #윤서연 #shorts",
                            "2026-12-18", "0:59", "PT59S", 60L, "none", mbc, "MBCkpop", ""));
        });
        when(youtube.hasUploadFormat(eq(mbc), any(), eq(true))).thenReturn(true);

        assertThat(service.syncSearch().inserted()).isEqualTo(2);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Media::getYoutubeId, Media::getTab)
                .containsExactly(tuple(a, "shorts"), tuple(b, "shorts"));
        verify(mediaRepository, never()).deleteAll(any());
    }

    private void stubEmptySliceSearch() {
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.searchAllowed()).thenReturn(true);
        when(youtube.searchVideoPage(any(), any(), any(), any())).thenReturn(
                new YoutubeDataApiClient.SearchPage(List.of(), ""));
    }

    @Test
    void fancamPlacementUsesTheNamedIndividualWithoutChangingTheStoredUnitCast() {
        Artist seoah = artist("서아", "SeoAh");
        Artist jiyeon = artist("지연", "JiYeon");
        Artist shion = artist("박시온", "ShiOn");
        List<Artist> artists = List.of(seoah, jiyeon, artist("김채원", "ChaeWon"), artist("설린", "Sullin"));
        List<Artist> withShion = List.of(seoah, jiyeon, shion, artist("김채원", "ChaeWon"), artist("설린", "Sullin"));
        var placement = new MediaUploadPlacement(
                List.of(new Tab("fancam", "직캠", List.of(new Sub("solo", "개인"), new Sub("group", "단체")))),
                List.of(), LocalDate.of(2026, 12, 20));
        var solo = video("solo", "[#최애직캠] tripleS Aura SEOAH (트리플에스 아우라 서아) – Dream Drip | 쇼! 음악중심 | MBC261212",
                "PT3M11S", "none");
        var tagged = video("tagged", "[#최애직캠] #tripleS_Aura SEOAH (트리플에스 아우라 서아) 직캠",
                "PT3M11S", "none");
        var shionSolo = video("shion", "[#최애직캠] tripleS PARK SHION (트리플에스 박시온) – Dream Drip | 쇼! 음악중심",
                "PT3M11S", "none");
        var group = video("group", "[#음중풀캠] tripleS Aura (트리플에스 아우라) – Dream Drip FullCam | 쇼! 음악중심",
                "PT3M11S", "none");
        var duet = video("duet", "서아 지연 직캠", "PT3M11S", "none");
        var interview = video("interview", "서아 인터뷰", "PT3M11S", "none");
        var unitCast = MediaChannelSyncService.resolveCast(solo, artists, artists.stream().map(Artist::getName).toList());
        assertThat(unitCast).containsExactlyInAnyOrderElementsOf(artists);
        assertThat(MediaStoredCast.match(solo.title(), "", artists)).containsExactly(seoah);
        assertThat(MediaStoredCast.match(tagged.title(), "", artists)).containsExactly(seoah);
        assertThat(MediaStoredCast.match(shionSolo.title(), "", withShion)).containsExactly(shion);

        int soloSize = MediaChannelSyncService.placementCastSize(solo, artists, unitCast, List.of());
        int groupSize = MediaChannelSyncService.placementCastSize(group, artists, unitCast, List.of("서아", "지연"));
        int duetSize = MediaChannelSyncService.placementCastSize(duet, artists, Set.of(seoah, jiyeon), List.of());
        assertThat(soloSize).isEqualTo(1);
        assertThat(MediaChannelSyncService.placementCastSize(tagged, artists, unitCast, List.of())).isEqualTo(1);
        assertThat(MediaChannelSyncService.placementCastSize(shionSolo, withShion, unitCast, List.of())).isEqualTo(1);
        assertThat(groupSize).isEqualTo(2);
        assertThat(duetSize).isEqualTo(2);
        assertThat(MediaChannelSyncService.placementCastSize(interview, artists, unitCast, List.of())).isEqualTo(4);
        assertThat(unitCast).hasSize(4);
        assertThat(placement.place(new MediaUploadPlacement.Upload(solo.title(), "", "", false, false, false,
                soloSize)).subsection()).isEqualTo("solo");
        assertThat(placement.place(new MediaUploadPlacement.Upload(group.title(), "", "", false, false, false,
                groupSize)).subsection()).isEqualTo("group");
        assertThat(placement.place(new MediaUploadPlacement.Upload(duet.title(), "", "", false, false, false,
                duetSize)).subsection()).isEqualTo("group");
    }

    @org.junit.jupiter.params.ParameterizedTest(name = "{0} / {1} → {2}")
    @org.junit.jupiter.params.provider.MethodSource("fancamScenarios")
    void classifiesNewFancams(String title, String description, String expected) {
        List<Artist> artists = List.of(artist("서아", "SeoAh"), artist("지연", "JiYeon"),
                artist("박시온", "ShiOn"), artist("김채원", "ChaeWon"), artist("김유연", "YooYeon"));
        var groups = List.of(new com.example.triplesweb.media.MediaGroupMentions.Group(
                "Aura", List.of("서아", "지연", "박시온", "김채원")));
        var video = new YoutubeDataApiClient.ChannelVideo("new-fancam", title, "2026-12-20",
                "3:00", "PT3M", 0L, "none", "", "", description);
        var groupMembers = com.example.triplesweb.media.MediaGroupMentions.membersIn(title, description, groups);
        var cast = MediaChannelSyncService.resolveCast(video, artists, groupMembers);
        var placement = new MediaUploadPlacement(
                List.of(new Tab("fancam", "직캠", List.of(new Sub("solo", "개인"), new Sub("group", "단체")))),
                List.of(), LocalDate.of(2026, 12, 20));
        var destination = placement.place(new MediaUploadPlacement.Upload(title, description, "", false, false,
                false, MediaChannelSyncService.placementCastSize(video, artists, cast, groupMembers)));
        assertThat(destination.tab()).isEqualTo("fancam");
        assertThat(destination.subsection()).isEqualTo(expected);
    }

    private static java.util.stream.Stream<org.junit.jupiter.params.provider.Arguments> fancamScenarios() {
        return java.util.stream.Stream.of(
                fancam("PARK SHION 직캠", "", "solo"),
                fancam("서아 지연 직캠", "", "group"),
                fancam("무대 직캠", "#tripleS_SeoAh #Aura", "solo"),
                fancam("무대 직캠", "#SeoAh #JiYeon", "group"),
                fancam("무대 직캠", "이 영상의 주인공은 서아입니다. (서아)", "solo"),
                fancam("무대 직캠", "출연: 서아, 박시온", "group"),
                fancam("Aura 직캠", "", "group"),
                fancam("트리플에스 직캠", "", "group"),
                fancam("단체 직캠", "", "group"),
                fancam("서아 직캠", "#Aura", "solo"),
                fancam("서아 직캠", "출연: 지연, 박시온, 김채원", "solo"),
                fancam("서아 SeoAh 직캠", "#SeoAh", "solo"),
                fancam("무대 직캠", "", null),
                fancam("공연 시작 지연 안내 | 직캠", "예정 시각보다 지연됐습니다.", null),
                fancam("무대 직캠", "#tripleS", "group"),
                fancam("지연 직캠", "", "solo"),
                fancam("직캠 #SeoAh", "", "solo"),
                fancam("서아 직캠 | 쇼! 음악중심", "", "solo"),
                fancam("서아 SeoAh 직캠", "서아 SeoAh", "solo"),
                fancam("무대 직캠", "유연한 무대였습니다.", null),
                fancam("유연 직캠", "", "solo"));
    }

    @Test
    void leavesNonFancamAndDormantFancamFallbackUnchanged() {
        List<Artist> artists = List.of(artist("서아", "SeoAh"), artist("지연", "JiYeon"),
                artist("김유연", "YooYeon"));
        var interview = new YoutubeDataApiClient.ChannelVideo("interview", "서아 인터뷰", "2026-12-20",
                "3:00", "PT3M", 0L, "none", "", "", "");
        var interviewCast = MediaChannelSyncService.resolveCast(interview, artists, List.of());
        assertThat(MediaChannelSyncService.placementCastSize(interview, artists, interviewCast, List.of()))
                .isEqualTo(interviewCast.size());
        var interviewDest = new MediaUploadPlacement(
                List.of(new Tab("fancam", "직캠", List.of(new Sub("solo", "개인"), new Sub("group", "단체")))),
                List.of(), LocalDate.of(2026, 12, 20))
                .place(new MediaUploadPlacement.Upload(interview.title(), "", "", false, false, false,
                        MediaChannelSyncService.placementCastSize(interview, artists, interviewCast, List.of())));
        assertThat(interviewDest.tab()).isNotEqualTo("fancam");

        var fancam = new YoutubeDataApiClient.ChannelVideo("dormant", "서아 직캠", "2026-12-20",
                "3:00", "PT3M", 0L, "none", "", "", "");
        var fancamCast = MediaChannelSyncService.resolveCast(fancam, artists, List.of());
        int size = MediaChannelSyncService.placementCastSize(fancam, artists, fancamCast, List.of());
        var dormant = new MediaUploadPlacement(
                List.of(new Tab("fancam", "직캠", List.of(new Sub("solo", "개인"), new Sub("group", "단체"))),
                        new Tab("music", "음방", List.of(new Sub("music-core", "음중")))),
                List.of(new Object[]{"fancam", null, "2020-01-01"}, new Object[]{"music", null, "2026-12-01"}),
                LocalDate.of(2026, 12, 20));
        var dormantDest = dormant.place(new MediaUploadPlacement.Upload(
                "서아 직캠 | 쇼! 음악중심", "", "", false, false, false, size));
        assertThat(dormantDest.tab()).isEqualTo("music");
        var missing = new MediaUploadPlacement(
                List.of(new Tab("music", "음방", List.of(new Sub("music-core", "음중")))),
                List.of(), LocalDate.of(2026, 12, 20));
        assertThat(missing.place(new MediaUploadPlacement.Upload(
                "서아 직캠 | 쇼! 음악중심", "", "", false, false, false, size)).tab()).isEqualTo("music");
    }

    private static org.junit.jupiter.params.provider.Arguments fancam(String title, String description, String expected) {
        return org.junit.jupiter.params.provider.Arguments.of(title, description, expected);
    }

    private static YoutubeDataApiClient.ChannelVideo video(String id, String title, String iso, String live) {
        String clock = "PT0S".equals(iso) ? null : "3:11";
        if ("PT0M40S".equals(iso)) clock = "0:40";
        return new YoutubeDataApiClient.ChannelVideo(id, title, "2024-05-06", clock, iso, 10L, live,
                "UCJnL-TBcsYrF2SLs7tmiC8Q", "tripleS official", "");
    }

    private static Artist artist(String name, String eng) {
        Artist artist = new Artist();
        artist.setName(name);
        artist.setEngName(eng);
        return artist;
    }

    private static MediaSyncWindow windowAt(String instant) {
        return new MediaSyncWindow(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC));
    }

    @Test
    void quietWindowSkipsBackgroundYoutubeCalls() {
        ReflectionTestUtils.setField(service, "feedEnabled", true);
        time.set(Instant.parse("2026-12-19T16:00:00Z"));
        service.scheduledLatest();
        service.scheduledSearch();
        service.importFreshShorts();
        verifyNoInteractions(youtube);
        verifyNoInteractions(namu);
    }

    @Test
    void searchUsesKstBoundariesWithUtcClock() {
        time.set(Instant.parse("2026-12-19T22:59:59Z"));
        service.scheduledSearch();
        verifyNoInteractions(youtube);
        assertThat(service.status().searchSliceNextAt()).isEqualTo(Instant.parse("2026-12-19T23:00:00Z"));
        stubEmptySliceSearch();
        time.set(Instant.parse("2026-12-19T23:00:00Z"));
        service.scheduledSearch();
        verify(youtube, times(5)).searchVideoPage(any(), any(), any(), any());
        assertThat(service.status().searchSliceNextAt()).isEqualTo(Instant.parse("2026-12-20T01:00:00Z"));
    }

    @Test
    void searchSliceUsesOneRequestPerFormatForChaeyeonWithoutGroupMarks() {
        String channel = MediaSubsection.CHAEYEON_CHANNEL;
        String shortId = "chaeShort01";
        String longId = "_7stSons8gQ";
        String unknown = "chaeUnknown";
        stubEmptySliceSearch();
        when(youtube.searchVideoPage("#tripleS", null, null, "date")).thenReturn(
                new YoutubeDataApiClient.SearchPage(List.of(shortId, longId, unknown), ""));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                clip(shortId, "오늘의 팬캠", "", channel, "김채연", true, 100),
                clip(longId, "[ENG] 나랑 크리스마스에 데이트 할래요?", "크리스마스 기념 김채연의 첫 소개팅🎄", channel, "김채연", false, 100),
                clip(unknown, "형식 미확인 영상", "", channel, "김채연", false, 100)));
        when(youtube.listUploadFormatVideoIds(channel, true, 1)).thenReturn(List.of(shortId));
        when(youtube.listUploadFormatVideoIds(channel, false, 1)).thenReturn(List.of(longId));
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());

        service.scheduledSearch();

        verify(youtube).listUploadFormatVideoIds(channel, true, 1);
        verify(youtube).listUploadFormatVideoIds(channel, false, 1);
        verify(youtube, never()).hasUploadFormat(eq(channel), any(), anyBoolean());
        verify(youtube, never()).fetchChannelAudiences(any());
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Media::getYoutubeId, Media::getTab, Media::getSubsection)
                .containsExactly(tuple(shortId, "shorts", "signal-preview"), tuple(longId, "external", "chaeyeon"));
    }

    @Test
    void restoredSlotClaimPreventsASecondSearchAfterRestart() {
        Instant slot = Instant.parse("2026-12-19T23:00:00Z");
        var repository = mock(com.example.triplesweb.repository.YoutubeQuotaStateRepository.class);
        when(repository.loadSince(any())).thenReturn(List.of(
                new com.example.triplesweb.repository.YoutubeQuotaStateRepository.Row(
                        LocalDate.of(2026, 12, 19),
                        com.example.triplesweb.repository.YoutubeQuotaStateRepository.Counts.ZERO,
                        slot, null, slot)));
        var ledger = new com.example.triplesweb.infra.YoutubeQuotaLedger(clock, repository);
        ReflectionTestUtils.invokeMethod(ledger, "restore");
        ReflectionTestUtils.setField(service, "quotaLedger", ledger);
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.searchAllowed()).thenReturn(true);
        service.scheduledSearch();
        verify(youtube, never()).searchVideoPage(any(), any(), any(), any());
        verify(repository, never()).claimSlice(any(), any(), any());
    }

    @Test
    void adminSyncFullStillRunsDuringQuietWindow() {
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of());
        when(namu.externalVideoIds()).thenReturn(List.of());
        ReflectionTestUtils.setField(service, "syncWindow", windowAt("2026-12-19T16:00:00Z"));
        assertThat(service.syncFull().scanned()).isGreaterThanOrEqualTo(0);
        verify(youtube, atLeastOnce()).hasApiKey();
        verify(youtube, atLeastOnce()).resolveUploadsPlaylist(any(), any());
    }
}
