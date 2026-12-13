package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.NamuWikiYoutubeClient;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaSubsection;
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

import java.time.LocalDate;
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
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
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
    private MediaChannelSyncService service;

    @Test
    void importsOnlyNewQualifiedHashtagVideosAndRemovesConfirmedFanUploads() {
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(existing, fan));
        when(artistRepository.findAll()).thenReturn(List.of(artist("윤서연", "seoyeon")));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isEqualTo(1);
        assertThat(existing.getTab()).isEqualTo("shorts");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> inserted = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(inserted.capture());
        assertThat(inserted.getValue()).extracting(Media::getYoutubeId, Media::getTab, Media::isCuratedTab)
                .containsExactly(tuple(freshId, "external", true));
        verify(mediaRepository).deleteAll(java.util.List.of(fan));
    }

    @Test
    void artistCollaborationsUseVerifiedShortsFormatAndMoveExistingVideos() {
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
        when(youtube.hasUploadFormat(any(), any(), anyBoolean())).thenAnswer(call ->
                impersonator.equals(call.getArgument(1)) && Boolean.TRUE.equals(call.getArgument(2)));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                collaborationVideo(movedId, channel, "with #tripleS #트리플에스 #나경"),
                collaborationVideo(newId, channel, "with #트리플에스 #tripleS #연지"),
                collaborationVideo(regularId, channel, "#shorts 일반 영상 #tripleS"),
                collaborationVideo(noGroupTag, channel, "다른 가수 #shorts"),
                collaborationVideo(impersonator, "UC1234567890123456789012", "#tripleS #shorts 팬 채널")));
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(existing));
        when(artistRepository.findAll()).thenReturn(List.of(artist("곽연지", "YeonJi")));

        var first = service.syncFull();
        assertThat(first.inserted()).isEqualTo(1);
        assertThat(first.updated()).isEqualTo(1);
        assertThat(existing.getTab()).isEqualTo("shorts");
        assertThat(existing.getMediaTitle()).isEqualTo("직접 수정한 제목");
        assertThat(existing.getDescription()).isEqualTo("보존할 상세 설명");
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> inserted = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(inserted.capture());
        assertThat(inserted.getValue()).extracting(Media::getYoutubeId, Media::getTab, Media::isCuratedTab)
                .containsExactly(tuple(newId, "shorts", true));

        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(existing, inserted.getValue().get(0)));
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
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
        verify(youtube).searchVideoPage(eq("#김유연"), isNull(), isNull(), eq("viewCount"));
        verify(youtube).searchVideoPage(eq("#유연"), isNull(), isNull(), eq("viewCount"));
        verify(youtube).searchVideoPage(eq("#트리플에스"), isNull(), isNull(), eq("viewCount"));
        verify(youtube).searchVideoPage(eq("#지연"), isNull(), isNull(), eq("viewCount"));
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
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
        Set<String> expected = Set.of("okshort0001", "okplainsh1", "oklong00001", "okplain0001", "okofficial1");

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
    void qualifyingHashtagVideosImportOnStartupAndAgainEveryTwelveHours() throws Exception {
        Scheduled scheduled = MediaChannelSyncService.class.getMethod("scheduledSearch").getAnnotation(Scheduled.class);
        assertThat(scheduled.fixedDelayString()).isEqualTo("${media.sync.hashtag-ms:43200000}");
        assertThat(scheduled.initialDelayString()).isEqualTo("${media.sync.hashtag-initial-ms:43200000}");
        assertThat(scheduled.cron()).isEmpty();
    }

    @Test
    void officialLongFormRepeatsEveryMinuteAndExternalLongFormEveryTwelveHours() throws Exception {
        Scheduled latest = MediaChannelSyncService.class.getMethod("scheduledLatest").getAnnotation(Scheduled.class);
        assertThat(latest.fixedDelayString()).isEqualTo("${media.sync.latest-ms:60000}");
        assertThat(latest.initialDelayString()).isEqualTo("${media.sync.initial-delay-ms:5000}");
        assertThat(Long.parseLong(latest.fixedDelayString().substring(latest.fixedDelayString().lastIndexOf(':') + 1,
                latest.fixedDelayString().length() - 1))).isEqualTo(60_000L);
        Scheduled search = MediaChannelSyncService.class.getMethod("scheduledSearch").getAnnotation(Scheduled.class);
        assertThat(Long.parseLong(search.fixedDelayString().substring(search.fixedDelayString().lastIndexOf(':') + 1,
                search.fixedDelayString().length() - 1))).isEqualTo(12L * 60 * 60 * 1000);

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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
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
                new com.example.triplesweb.media.MediaCatalogCache(), removals, policy, fancamChannels);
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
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
                described(confirmed, official, "tripleS official", 10_000L, ""),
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
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of("abcdefghijk"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                video("abcdefghijk", "새 제목 SIGNAL", "PT1M", "none")));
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(existing));
        when(artistRepository.findAll()).thenReturn(List.of(tagged));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isZero();
        assertThat(result.updated()).isEqualTo(1);
        assertThat(existing.getChannelId()).isEqualTo("UCJnL-TBcsYrF2SLs7tmiC8Q");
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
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
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of());
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "fanedit00001", "내가 좋아하는 #tripleS 모음", "2024-05-06", "3:00", "PT3M0S",
                        1L, "none", "UCfanxxxxxxxxxxxxxxx", "랜덤 팬 계정", "팬메이드 #tripleS")));
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isZero();
        verify(mediaRepository, never()).saveAll(any());
    }

    @Test
    void dropsFanMadeAndUnknownSourcesNotOnNamu() {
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(junk));
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isEqualTo(1);
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> saved = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(saved.capture());
        assertThat(saved.getValue()).extracting(Media::getYoutubeId).containsExactly("externvideo1");
        verify(mediaRepository).deleteAll(org.mockito.ArgumentMatchers.argThat(items -> {
            java.util.ArrayList<Media> dropped = new java.util.ArrayList<>();
            items.forEach(dropped::add);
            return dropped.size() == 1 && "fanedit00001".equals(dropped.get(0).getYoutubeId());
        }));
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(kept));
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isEqualTo(1);
        verify(mediaRepository, never()).deleteAll(any());
    }

    @Test
    void emptyNamuStillDropsUnknownUploaders() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of());
        Media previousNamu = Media.builder()
                .youtubeId("namuclip001")
                .tab("contents")
                .mediaTitle("나무위키에 있던 클립")
                .mediaDur("3:11")
                .viewCount(3L)
                .description("")
                .channelId("UCotherxxxxxxxxxxxxx")
                .build();
        Media fan = Media.builder()
                .youtubeId("fanedit00001")
                .tab("contents")
                .mediaTitle("팬메이드 모음")
                .mediaDur("3:00")
                .viewCount(1L)
                .description("")
                .channelId("UCfanxxxxxxxxxxxxxxx")
                .build();
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "namuclip001", "나무위키에 있던 클립", "2024-05-06", "3:11", "PT3M11S",
                        3L, "none", "UCotherxxxxxxxxxxxxx", "방송 클립 채널", "tripleS"),
                new YoutubeDataApiClient.ChannelVideo(
                        "fanedit00001", "팬메이드 모음", "2024-05-06", "3:00", "PT3M0S",
                        1L, "none", "UCfanxxxxxxxxxxxxxxx", "랜덤 팬 계정", "팬메이드 #tripleS")));
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(previousNamu, fan));
        when(artistRepository.findAll()).thenReturn(List.of());

        service.syncFull();

        verify(mediaRepository).deleteAll(org.mockito.ArgumentMatchers.argThat(items -> {
            java.util.ArrayList<Media> dropped = new java.util.ArrayList<>();
            items.forEach(dropped::add);
            return dropped.stream().map(Media::getYoutubeId).toList()
                    .containsAll(java.util.List.of("namuclip001", "fanedit00001"))
                    && dropped.size() == 2;
        }));
    }

    @Test
    void dropsUnofficialMcountdownFancamEvenWhenNamuIsEmpty() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of());
        Media unofficial = Media.builder()
                .youtubeId("i-JD4xdrld0")
                .tab("fancam")
                .mediaTitle("4K tripleS LYNN UNOFFICIAL FANCAM @MCOUNTDOWN")
                .mediaDur("3:05")
                .viewCount(12L)
                .description("")
                .channelId("UCfanxxxxxxxxxxxxxxx")
                .build();
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "i-JD4xdrld0",
                        "4K tripleS (트리플에스) LYNN (린) - 'Andless' UNOFFICIAL FANCAM @MCOUNTDOWN",
                        "2026-10-22", "3:05", "PT3M5S",
                        12L, "none", "UCfanxxxxxxxxxxxxxxx", "랜덤 팬 계정", "UNOFFICIAL FANCAM")));
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(unofficial));
        when(artistRepository.findAll()).thenReturn(List.of());

        service.syncFull();

        verify(mediaRepository).deleteAll(org.mockito.ArgumentMatchers.argThat(items -> {
            java.util.ArrayList<Media> dropped = new java.util.ArrayList<>();
            items.forEach(dropped::add);
            return dropped.size() == 1 && "i-JD4xdrld0".equals(dropped.get(0).getYoutubeId());
        }));
    }

    @Test
    void dropsOtherArtistMusicShowEvenFromAllowedChannel() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of());
        when(youtube.resolveChannelId("MnetM2")).thenReturn("UCmnetm2xxxxxxxxxxxxx");
        Media other = Media.builder()
                .youtubeId("_iKACnyXSWI")
                .tab("music")
                .mediaTitle("NCT WISH가 알려주는 이번 주 엠카운트다운 라인업은? #엠카운트다운 EP.950")
                .mediaDur("1:34")
                .viewCount(58307L)
                .description("")
                .channelId("UCmnetm2xxxxxxxxxxxxx")
                .build();
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "_iKACnyXSWI",
                        "NCT WISH가 알려주는 이번 주 엠카운트다운 라인업은? #엠카운트다운 EP.950",
                        "2026-10-20", "1:34", "PT1M34S",
                        58307L, "none", "UCmnetm2xxxxxxxxxxxxx", "M2", "#엠카운트다운")));
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(other));
        when(artistRepository.findAll()).thenReturn(List.of());

        service.syncFull();

        verify(mediaRepository).deleteAll(org.mockito.ArgumentMatchers.argThat(items -> {
            java.util.ArrayList<Media> dropped = new java.util.ArrayList<>();
            items.forEach(dropped::add);
            return dropped.size() == 1 && "_iKACnyXSWI".equals(dropped.get(0).getYoutubeId());
        }));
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isZero();
        verify(mediaRepository, never()).saveAll(any());
    }

    @Test
    void dropsUnknownUploaderOnEveryTabEvenWhenNamuEmpty() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of());
        Media unofficial = Media.builder()
                .youtubeId("0RtEjnwfnPI")
                .tab("music")
                .mediaTitle("tripleS - Baby Flower 260614 @ INKIGAYO")
                .mediaDur("3:24")
                .viewCount(234L)
                .description("")
                .channelId("UCfanxxxxxxxxxxxxxxx")
                .build();
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "0RtEjnwfnPI",
                        "tripleS - Baby Flower 260614 @ INKIGAYO",
                        "2026-06-14", "3:24", "PT3M24S",
                        234L, "none", "UCfanxxxxxxxxxxxxxxx", "팬 업로드 계정", "Inkigayo")));
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(unofficial));
        when(artistRepository.findAll()).thenReturn(List.of());

        service.syncFull();

        verify(mediaRepository).deleteAll(org.mockito.ArgumentMatchers.argThat(items -> {
            java.util.ArrayList<Media> dropped = new java.util.ArrayList<>();
            items.forEach(dropped::add);
            return dropped.size() == 1 && "0RtEjnwfnPI".equals(dropped.get(0).getYoutubeId());
        }));
    }

    @Test
    void verifiedShortsMoveEvenFromCuratedTabsAndRegularVideosStayInPlace() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.externalVideoIds()).thenReturn(List.of("0hNuXQ0-FZM", "DRB_vCLbu7A", "tenminutes1"));
        when(youtube.hasUploadFormat("UC1thekxxxxxxxxxxxxxxx", "0hNuXQ0-FZM", true)).thenReturn(true);
        when(youtube.resolveChannelId("1theKOriginals")).thenReturn("UC1thekxxxxxxxxxxxxxxx");
        when(youtube.fetchChannelAudiences(any())).thenReturn(java.util.Map.of(
                "UC1thekxxxxxxxxxxxxxxx", new YoutubeDataApiClient.ChannelAudience(10_001L, ""),
                "UCchaeyeonxxxxxxxxxxx", new YoutubeDataApiClient.ChannelAudience(11_000L, "")));
        when(youtube.hasUploadFormat("UCchaeyeonxxxxxxxxxxx", "DRB_vCLbu7A", true)).thenReturn(false);
        when(youtube.hasUploadFormat("UCchaeyeonxxxxxxxxxxx", "DRB_vCLbu7A", false)).thenReturn(true);
        when(youtube.hasUploadFormat("UCchaeyeonxxxxxxxxxxx", "tenminutes1", true)).thenReturn(false);
        when(youtube.hasUploadFormat("UCchaeyeonxxxxxxxxxxx", "tenminutes1", false)).thenReturn(true);
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo("0hNuXQ0-FZM", "김유연 배지전쟁", "2025-06-04", "5:59", "PT5M59S",
                        5L, "none", "UC1thekxxxxxxxxxxxxxxx", "1theK Originals", "#tripleS #트리플에스"),
                new YoutubeDataApiClient.ChannelVideo("DRB_vCLbu7A", "아침 민낯 김채연", "2026-11-01", "7:02", "PT7M2S",
                        20L, "none", "UCchaeyeonxxxxxxxxxxx", "13년 차 신인 김채연", ""),
                new YoutubeDataApiClient.ChannelVideo("tenminutes1", "영상 #shorts", "2026-11-01", "10:00", "PT10M",
                        20L, "none", "UCchaeyeonxxxxxxxxxxx", "13년 차 신인 김채연", "")));
        Media shortClip = Media.builder().youtubeId("0hNuXQ0-FZM").tab("external").curatedTab(true).build();
        Media vlog = Media.builder().youtubeId("DRB_vCLbu7A").tab("external").curatedTab(true).build();
        Media tenMinutes = Media.builder().youtubeId("tenminutes1").tab("external").curatedTab(true).build();
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(shortClip, vlog, tenMinutes));
        when(artistRepository.findAll()).thenReturn(List.of());

        service.syncFull();

        assertThat(shortClip.getTab()).isEqualTo("shorts");
        assertThat(shortClip.isCuratedTab()).isTrue();
        assertThat(vlog.getTab()).isEqualTo("external");
        assertThat(tenMinutes.getTab()).isEqualTo("external");
        verify(mediaRepository, never()).deleteAll(any());
    }

    @Test
    void memberShortsMoveRegardlessOfLengthAndShortLongFormStaysOnItsTab() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UUofficial");
        when(youtube.resolveUploadsPlaylist(isNull(), eq(MediaSubsection.CHAEYEON_CHANNEL))).thenReturn("UUchae");
        stubMemberAudience();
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(portrait, longForm));
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.syncFull();

        assertThat(portrait.getTab()).isEqualTo("shorts");
        assertThat(portrait.getSubsection()).isNull();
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.syncFull();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(Media::getTab).containsExactly("external");
    }

    @Test
    void dropsMusicShowTaggedWithOtherArtist() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of());
        when(youtube.resolveChannelId("MnetM2")).thenReturn("UCmnetm2xxxxxxxxxxxxx");
        Media other = Media.builder()
                .youtubeId("ald1clip001")
                .tab("music")
                .mediaTitle("라인업 #엠카운트다운 #알파드라이브원")
                .mediaDur("1:20")
                .viewCount(10L)
                .description("")
                .channelId("UCmnetm2xxxxxxxxxxxxx")
                .build();
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "ald1clip001", "라인업 #엠카운트다운 #알파드라이브원", "2026-02-01", "1:20", "PT1M20S",
                        10L, "none", "UCmnetm2xxxxxxxxxxxxx", "M2", "#알파드라이브원")));
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(other));
        when(artistRepository.findAll()).thenReturn(List.of());

        service.syncFull();

        verify(mediaRepository).deleteAll(org.mockito.ArgumentMatchers.argThat(items -> {
            java.util.ArrayList<Media> dropped = new java.util.ArrayList<>();
            items.forEach(dropped::add);
            return dropped.size() == 1 && "ald1clip001".equals(dropped.get(0).getYoutubeId());
        }));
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of(artist("서연", "SeoYeon")));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isZero();
        verify(mediaRepository, never()).saveAll(any());
    }

    @Test
    void officialMvOffPlaylistGoesToBehind() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 0)).thenReturn(List.of("notonthepl1"));
        when(youtube.listUploadedVideoIds(eq("PLZlIsCBsz6M2cLA3F93I-snMa0sjAjAeY"), anyInt()))
                .thenReturn(List.of("abcdefghijk"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                video("notonthepl1", "tripleS 'Andless' Official MV", "PT3M11S", "none")));
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        service.syncFull();

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        assertThat(captor.getValue().get(0).getTab()).isEqualTo("behind");
    }

    @Test
    void latestSyncDoesNotReadNamuOrSearchYoutube() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 3)).thenReturn(List.of("abcdefghijk"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                video("abcdefghijk", "tripleS 'Andless' Official MV", "PT3M11S", "none")));
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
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
                video("newshort111", "새 쇼츠", "PT30S", "none")));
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
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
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
    void firstScheduledLatestReadsNamuOnce() {
        stubSearchableNamuMusicBank();

        service.scheduledLatest();
        verify(namu, times(1)).videoIds();
        service.scheduledLatest();
        verify(namu, times(1)).videoIds();
        assertThat(service.externalSearchReady()).isTrue();
    }

    @Test
    void firstSearchFailureRetriesUntilSuccess() {
        when(youtube.hasApiKey()).thenReturn(false);
        service.scheduledLatest();
        verify(namu, never()).videoIds();
        assertThat(service.externalSearchReady()).isFalse();

        stubSearchableNamuMusicBank();
        service.scheduledLatest();
        verify(namu).videoIds();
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
    void movesChaeyeonUploadsOntoHerSubsection() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UUofficial");
        when(youtube.resolveUploadsPlaylist(org.mockito.ArgumentMatchers.isNull(), eq(com.example.triplesweb.media.MediaSubsection.CHAEYEON_CHANNEL)))
                .thenReturn("UUchae");
        stubMemberAudience();
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(youtube.listUploadedVideoIds(eq("UUchae"), eq(0))).thenReturn(List.of("chaeNewVid1", "chaeOldVid1", "chaeNoTag01"));
        when(youtube.searchVideoIds(any(), any(), anyInt())).thenReturn(List.of());
        when(youtube.searchHashtagVideoIds(any(), anyInt())).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of());
        when(namu.externalVideoIds()).thenReturn(List.of());
        when(youtube.hasUploadFormat(any(), any(), anyBoolean())).thenReturn(false);
        when(youtube.hasUploadFormat(eq(com.example.triplesweb.media.MediaSubsection.CHAEYEON_CHANNEL), eq("chaeOldVid1"), eq(true)))
                .thenReturn(true);
        when(youtube.hasUploadFormat(MediaSubsection.CHAEYEON_CHANNEL, "chaeNewVid1", false)).thenReturn(true);
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "chaeNewVid1", "오늘도 빛나는 김채연", "2026-11-29", "1:14", "PT1M14S",
                        26000L, "none", com.example.triplesweb.media.MediaSubsection.CHAEYEON_CHANNEL, "김채연", "#채연 #트리플에스 #tripleS"),
                new YoutubeDataApiClient.ChannelVideo(
                        "chaeNoTag01", "다른 김채연 영상", "2026-11-29", "1:14", "PT1M14S",
                        26000L, "none", com.example.triplesweb.media.MediaSubsection.CHAEYEON_CHANNEL, "김채연", ""),
                new YoutubeDataApiClient.ChannelVideo(
                        "chaeOldVid1", "채연 쇼츠", "2026-10-03", "0:27", "PT27S",
                        80000L, "none", com.example.triplesweb.media.MediaSubsection.CHAEYEON_CHANNEL, "김채연", "#tripleS #트리플에스")));
        Media existing = Media.builder().youtubeId("chaeOldVid1").tab("external").subsection("chaeyeon").mediaTitle("채연 쇼츠").mediaDur("0:27").build();
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(existing));
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));

        MediaChannelSyncService.Result result = service.syncFull();

        assertThat(result.inserted()).isEqualTo(1);
        assertThat(result.updated()).isEqualTo(1);
        assertThat(existing.getTab()).isEqualTo("shorts");
        assertThat(existing.getSubsection()).isNull();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<Media>> captor = ArgumentCaptor.forClass(List.class);
        verify(mediaRepository).saveAll(captor.capture());
        assertThat(captor.getValue()).extracting(Media::getYoutubeId, Media::getTab, Media::getSubsection)
                .containsExactly(tuple("chaeNewVid1", "external", "chaeyeon"));
    }

    @Test
    void thumbnailShortsMoveToShortsAndAStoredShortIsNotSentBackToExternal() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UUofficial");
        when(youtube.resolveUploadsPlaylist(isNull(), eq(MediaSubsection.CHAEYEON_CHANNEL))).thenReturn("UUchae");
        stubMemberAudience();
        when(youtube.listUploadedVideoIds(any(), anyInt())).thenReturn(List.of());
        when(youtube.listUploadedVideoIds(eq("UUchae"), eq(0)))
                .thenReturn(List.of("Gf0GALvv4k0", "c00s9INkQ44", "longform011"));
        lenient().when(youtube.listUploadFormatVideoIds(any(), anyBoolean(), anyInt())).thenReturn(List.of());
        when(youtube.hasUploadFormat(any(), any(), anyBoolean())).thenReturn(false);
        when(youtube.shortsThumbnail(any())).thenReturn(false);
        when(youtube.shortsThumbnail("Gf0GALvv4k0")).thenReturn(true);
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "Gf0GALvv4k0", "김채연 안정 연하와 햇살 연상", "2026-12-04", "0:11", "PT11S",
                        14923L, "none", MediaSubsection.CHAEYEON_CHANNEL, "김채연", "#tripleS #트리플에스"),
                new YoutubeDataApiClient.ChannelVideo(
                        "c00s9INkQ44", "누가 언니지", "2026-12-04", "0:16", "PT16S",
                        100L, "none", MediaSubsection.CHAEYEON_CHANNEL, "김채연", ""),
                new YoutubeDataApiClient.ChannelVideo(
                        "longform011", "짧은 롱폼 브이로그", "2026-12-04", "0:40", "PT40S",
                        100L, "none", MediaSubsection.CHAEYEON_CHANNEL, "김채연", "")));
        Media portrait = Media.builder().youtubeId("Gf0GALvv4k0").tab("external").subsection("chaeyeon")
                .mediaTitle("안정 연하와 햇살 연상").mediaDur("0:11").build();
        Media kept = Media.builder().youtubeId("c00s9INkQ44").tab("shorts").mediaTitle("누가 언니지").mediaDur("0:16").build();
        Media longForm = Media.builder().youtubeId("longform011").tab("external").subsection("chaeyeon")
                .mediaTitle("짧은 롱폼 브이로그").mediaDur("0:40").build();
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of(portrait, kept, longForm));
        when(artistRepository.findAll()).thenReturn(List.of());

        service.syncFull();

        assertThat(portrait.getTab()).isEqualTo("shorts");
        assertThat(portrait.getSubsection()).isNull();
        assertThat(kept.getTab()).isEqualTo("shorts");
        assertThat(longForm.getTab()).isEqualTo("external");
        assertThat(longForm.getSubsection()).isEqualTo("chaeyeon");
    }

    private void stubMemberAudience() {
        when(youtube.fetchChannelAudiences(any())).thenReturn(java.util.Map.of(
                MediaSubsection.CHAEYEON_CHANNEL, new YoutubeDataApiClient.ChannelAudience(10_001L, "")));
    }

    private void stubSearchableNamuMusicBank() {
        when(transactionManager.getTransaction(any())).thenReturn(new SimpleTransactionStatus());
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.resolveUploadsPlaylist(any(), any())).thenReturn("UU1");
        when(youtube.listUploadedVideoIds("UU1", 3)).thenReturn(List.of());
        when(namu.videoIds()).thenReturn(List.of("musicshow01"));
        when(youtube.fetchChannelVideos(any())).thenReturn(List.of(
                new YoutubeDataApiClient.ChannelVideo(
                        "musicshow01", "Girls Never Die - tripleS - Music Bank", "2024-05-17", "3:12", "PT3M12S",
                        10L, "none", "UCKBSkpopxxxxxxxxxxxxx", "KBS Kpop", "Music Bank #트리플에스 #tripleS")));
        when(mediaRepository.findAllWithArtists()).thenReturn(List.of());
        when(artistRepository.findAll()).thenReturn(List.of());
        when(mediaRepository.saveAll(any())).thenAnswer(invocation -> invocation.getArgument(0));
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
}
