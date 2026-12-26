package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.NamuWikiYoutubeClient;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeQuotaBudget;
import com.example.triplesweb.infra.YoutubeQuotaLedger;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelAudience;
import com.example.triplesweb.util.YoutubeIdExtractor;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaHashtags;
import com.example.triplesweb.media.MediaKeywordPlacement;
import com.example.triplesweb.media.MediaKeywordChannels;
import com.example.triplesweb.media.OtherIdolNames;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.MediaStoredCast;
import com.example.triplesweb.media.MediaTabClassifier;
import com.example.triplesweb.media.MediaUploadPlacement;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.entity.MediaFancamChannel;
import com.example.triplesweb.repository.MediaFancamChannelRepository;
import com.example.triplesweb.repository.MediaRemovalRepository;
import com.example.triplesweb.util.MediaOrdering;
import com.example.triplesweb.repository.MediaRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDate;
import java.time.ZonedDateTime;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 공식·외부 업로드에서 새 영상만 추가한다. 기존 영상의 분류·메타데이터는 건드리지 않는다. */
@Service
@RequiredArgsConstructor
public class MediaChannelSyncService {
    private static final Logger log = LoggerFactory.getLogger(MediaChannelSyncService.class);

    public record Result(int scanned, int inserted, int updated, int skipped) {}

    private static final int SAVE_BATCH = 50;
    private static final int TITLE_MAX = 255;
    private static final Pattern GROUP_FANCAM = Pattern.compile("(?<![\\p{L}\\p{N}])단체(?:\\s*직캠|(?![\\p{L}\\p{N}]))");
    private static final Pattern DELAY_NOTICE = Pattern.compile(
            "(?<![#\\p{L}\\p{N}])(?:(?:시작|공연|방송|입장|업로드)\\s+지연(?![\\p{L}\\p{N}])|지연\\s+(?:안내|공지))");
    private static final int FEED_QUEUE_LIMIT = 200;
    /** 두 형식 목록 성공 응답에서 약 40분(1분 5회+10분 간격, 대기열 시도 8회) 이상 계속 없으면 1시간 보류한다. */
    private static final int FORMAT_MISSING_SETTLE_ATTEMPTS = 8;
    private static final long MIN_EXTERNAL_VIEWS = 10_000;
    private static final Set<String> EXCLUDED_VIDEO_IDS = Set.of("PR6mJ59QMNc", "OYx2SGkx6f0");

    private final YoutubeDataApiClient youtube;
    private final NamuWikiYoutubeClient namu;
    private final MediaRepository mediaRepository;
    private final ArtistRepository artistRepository;
    private final PlatformTransactionManager transactionManager;
    private final MediaCatalogCache catalogCache;
    private final MediaRemovalRepository removals;
    private final MediaShortsPolicy shortsPolicy;
    private final MediaFancamChannelRepository fancamChannels;
    private final ReentrantLock lock = new ReentrantLock();
    private final ReentrantLock insertLock = new ReentrantLock();

    private final MediaNavService mediaNav;
    private final MediaGroupCast groupCast;
    private final MediaService mediaService;
    private final MediaSyncWindow syncWindow;
    private final Clock clock;
    private final YoutubeQuotaLedger quotaLedger;
    private final AtomicBoolean searchedOnce = new AtomicBoolean(false);
    private final AtomicBoolean searchStarted = new AtomicBoolean(false);
    private static final int SEARCHES_PER_SLICE = 5;
    private static final int SEARCHES_PER_CYCLE = 20;
    private Instant lastCheckedSlice = Instant.MIN;
    private Instant nextMemberPlaylistCheck = Instant.EPOCH;
    private Instant nextFeedFallback = Instant.EPOCH;
    private volatile Instant lastOfficialPlaylistCheckAt;
    private Instant nextFreshShorts = Instant.EPOCH;
    private int searchRound;
    /** 1분 작업은 새 ID를 바로 읽되, 미통과 영상의 상세·형식은 매분 재조회하지 않는다. */
    private final Map<String, Instant> latestRetryAt = new HashMap<>();

    private final Map<String, Instant> feedSettledUntil = new ConcurrentHashMap<>();
    private final Map<String, FeedRetry> feedPending = new LinkedHashMap<>();
    private final Map<String, Instant> feedFallbackAt = new ConcurrentHashMap<>();
    private final Set<String> feedAllowedChannels = ConcurrentHashMap.newKeySet();
    private Instant feedChannelsRefreshAt = Instant.EPOCH;
    private volatile Instant lastFeedCheckAt;
    private volatile Instant lastFeedInsertedAt;
    private volatile int lastFeedInsertedCount;
    private volatile Instant lastSearchSuccessAt;
    private volatile Instant lastSearchFailureAt;
    private volatile String lastSearchFailureClass;

    @Value("${media.sync.feed-enabled:true}")
    private boolean feedEnabled;

    @Value("${youtube.channel.handle:triplescosmos}")
    private String handle;

    @Value("${youtube.channel.id:UCJnL-TBcsYrF2SLs7tmiC8Q}")
    private String channelId;

    @Value("${media.sync.enabled:true}")
    private boolean enabled;

    @Value("${media.sync.latest-pages:3}")
    private int latestPages;

    @Value("${media.sync.external-latest-pages:1}")
    private int externalLatestPages;

    @Value("${media.sync.external-full-pages:5}")
    private int externalFullPages;

    @Value("${media.sync.external-handles:1theKOriginals,SBSKPOP,SBSKPOP_ZOOM,MBCkpop,KBSKpop,Mnet,MnetM2,ALLTHEKPOP,thekpop}")
    private String externalHandles;

    @Value("${youtube.mv.playlist-id:PLZlIsCBsz6M2cLA3F93I-snMa0sjAjAeY}")
    private String mvPlaylistId;

    public Result syncFull() {
        return sync(0, Math.max(1, externalFullPages), true);
    }

    public Result syncLatest() {
        return sync(Math.max(1, latestPages), 0, false);
    }

    public Result syncSearch() {
        return sync(Math.max(1, latestPages), Math.max(1, externalLatestPages), false);
    }

    public boolean externalSearchReady() {
        return searchedOnce.get();
    }

    public boolean externalSearchRunning() {
        return searchStarted.get();
    }

    public SyncStatus status() {
        Instant pausedUntil = youtube.quotaPausedUntil();
        int pending;
        synchronized (feedPending) {
            pending = feedPending.size();
        }
        YoutubeQuotaLedger.Status quotaState = quotaLedger.status();
        return new SyncStatus(
                enabled,
                youtube.hasApiKey(),
                feedEnabled,
                lastFeedCheckAt,
                lastFeedInsertedAt,
                lastFeedInsertedCount,
                lastSearchSuccessAt,
                lastSearchFailureAt,
                lastSearchFailureClass,
                searchedOnce.get(),
                pausedUntil,
                youtube.estimatedQuotaUnitsToday(),
                youtube.estimatedQuotaByEndpoint(),
                pending,
                syncWindow.isQuiet(),
                syncWindow.nextActiveStart(),
                syncWindow.quietStart() + "/" + syncWindow.quietEnd(),
                youtube.quotaDailyBudget(),
                youtube.estimatedQuotaByEndpoint().getOrDefault("search.list", 0L),
                youtube.liveViewUnitsToday(),
                nextSearchSlice(clock.instant()),
                quotaLedger.completedSlices(clock.instant()),
                youtube.quotaGovernorState(),
                lastOfficialPlaylistCheckAt,
                quotaState.restored(), quotaState.lastSavedAt(), quotaState.saveFailures());
    }

    public record SyncStatus(
            boolean enabled,
            boolean apiKeyPresent,
            boolean feedEnabled,
            Instant lastFeedCheckAt,
            Instant lastFeedInsertedAt,
            int lastFeedInsertedCount,
            Instant lastSearchSuccessAt,
            Instant lastSearchFailureAt,
            String lastSearchFailureClass,
            boolean searchReady,
            Instant quotaPausedUntil,
            long estimatedQuotaUnitsToday,
            Map<String, Long> estimatedQuotaByEndpoint,
            int pendingFeedIds,
            boolean quietWindow,
            Instant nextActiveAt,
            String quietWindowConfig,
            long quotaDailyBudget,
            long searchUnitsToday,
            long liveViewUnitsToday,
            Instant searchSliceNextAt,
            int searchSlicesDoneToday,
            YoutubeQuotaBudget.State quotaGovernorState,
            Instant lastOfficialPlaylistCheckAt,
            boolean quotaStateRestored,
            Instant quotaStateLastSavedAt,
            int quotaStateSaveFailures
    ) {}

    @Scheduled(scheduler = "mediaSyncScheduler", fixedDelayString = "${media.sync.latest-ms:60000}", initialDelayString = "${media.sync.initial-delay-ms:5000}")
    public void scheduledLatest() {
        if (syncWindow.isQuiet()) {
            clearFeedPending();
            return;
        }
        if (feedEnabled) {
            runQuietly(this::syncFeeds);
        } else if (!lock.isLocked()) {
            runQuietly(this::syncLatest);
        }
    }

    /**
     * 쇼츠 탭을 열 때 공식 채널과 멤버 채널의 최신 쇼츠 한 페이지를 바로 넣는다.
     * 이미 저장된 영상은 제목, 설명, 탭, 속탭, 조회수, 출연, 공개일을 바꾸지 않는다.
     */
    public void importFreshShorts() {
        if (syncWindow.isQuiet() || feedEnabled || !enabled || searchStarted.get() || !youtube.hasApiKey()) return;
        if (!lock.tryLock()) return;
        try {
            if (Instant.now().isBefore(nextFreshShorts)) return;
            nextFreshShorts = Instant.now().plusSeconds(300);
            importFreshShortsLocked();
        } catch (RuntimeException error) {
            log.warn("새 쇼츠 수집 실패 ({})", error.getClass().getSimpleName());
        } finally {
            lock.unlock();
        }
    }

    private record FeedRetry(Instant firstSeen, Instant nextCheck, int attempts) {}

    private Result syncFeeds() {
        Instant now = clock.instant();
        lastFeedCheckAt = now;
        boolean paused = youtube.dataQuotaPaused();
        if (!paused && !now.isBefore(feedChannelsRefreshAt)) {
            Set<String> refreshed = allowedChannelIds();
            feedAllowedChannels.clear();
            feedAllowedChannels.addAll(refreshed);
            feedChannelsRefreshAt = now.plusSeconds(900);
        }
        Set<String> allowed = Set.copyOf(feedAllowedChannels);
        var tabs = placementTabs();
        Set<String> designated = MediaKeywordChannels.active(tabs).keySet();
        Set<String> channels = feedChannels(allowed, designated);

        Map<String, List<String>> feeds = youtube.latestChannelFeeds(channels);
        if (feeds == null) feeds = Map.of();
        Set<String> candidates = new LinkedHashSet<>();
        List<String> missing = new ArrayList<>();
        for (String channel : channels) {
            List<String> ids = feeds.getOrDefault(channel, List.of());
            if (ids.isEmpty()) {
                missing.add(channel);
            } else {
                candidates.addAll(ids);
                feedFallbackAt.remove(channel);
            }
        }
        if (syncWindow.isQuiet()) return new Result(0, 0, 0, 0);
        if (!paused) {
            if (!blank(channelId)) {
                String uploads = youtube.resolveUploadsPlaylist(handle, channelId);
                List<String> ids = blank(uploads) ? null : youtube.listUploadedVideoIds(uploads, 1, 10);
                if (ids != null) {
                    lastOfficialPlaylistCheckAt = now;
                    candidates.addAll(ids);
                }
            }
            if (!now.isBefore(nextMemberPlaylistCheck)) {
                nextMemberPlaylistCheck = now.plusSeconds(600);
                for (String member : formatChannels(designated)) {
                    String uploads = youtube.resolveUploadsPlaylist(null, member);
                    if (!blank(uploads)) candidates.addAll(listedIds(youtube.listUploadedVideoIds(uploads, 1, 10)));
                }
            }
            missing.remove(channelId);
            missing.removeIf(id -> MediaSubsection.isMemberChannel(id) || designated.contains(id));
        }
        if (!paused && !now.isBefore(nextFeedFallback)) {
            // Bound quota consumption even when every partner feed is unavailable.
            missing.stream().min(Comparator.comparing(channel -> feedFallbackAt.getOrDefault(channel, Instant.EPOCH)))
                    .filter(channel -> !now.isBefore(feedFallbackAt.getOrDefault(channel, Instant.EPOCH)))
                    .ifPresent(channel -> {
                        feedFallbackAt.put(channel, now.plusSeconds(900));
                        nextFeedFallback = now.plusSeconds(600);
                        String uploads = youtube.resolveUploadsPlaylist(null, channel);
                        candidates.addAll(listedIds(youtube.listUploadedVideoIds(uploads, 1)));
                    });
        }
        if (!candidates.isEmpty() || now.equals(lastOfficialPlaylistCheckAt)) searchedOnce.set(true);
        synchronized (feedPending) {
            feedSettledUntil.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
            feedPending.entrySet().removeIf(entry -> !entry.getValue().firstSeen().plusSeconds(3600).isAfter(now));
            candidates.addAll(feedPending.keySet());
        }
        candidates.removeAll(feedSettledUntil.keySet());
        synchronized (feedPending) {
            candidates.removeIf(id -> feedPending.containsKey(id) && now.isBefore(feedPending.get(id).nextCheck()));
        }
        if (candidates.isEmpty()) return new Result(0, 0, 0, 0);
        int scanned = candidates.size();
        Set<String> removed = removedYoutubeIds();
        Set<String> stored = storedYoutubeIds(candidates);
        candidates.removeIf(id -> {
            String normalized = id.toLowerCase(Locale.ROOT);
            boolean known = removed.contains(normalized) || stored.contains(normalized) || EXCLUDED_VIDEO_IDS.contains(id);
            if (known) dropPending(id);
            return known;
        });
        if (candidates.isEmpty()) return new Result(scanned, 0, 0, scanned);
        if (paused) {
            queuePending(candidates, now);
            return new Result(scanned, 0, 0, scanned);
        }

        Set<String> settled = new LinkedHashSet<>();
        List<YoutubeDataApiClient.ChannelVideo> fetched;
        try {
            fetched = youtube.fetchChannelVideos(candidates);
        } catch (RuntimeException error) {
            log.warn("피드 신규 영상 상세 조회 실패 ({})", error.getClass().getSimpleName());
            queuePending(candidates, now);
            return new Result(scanned, 0, 0, scanned);
        }
        for (YoutubeDataApiClient.ChannelVideo video : fetched) {
            if (video == null || video.id() == null || !candidates.contains(video.id())) continue;
            if (video.channelId() == null || !channels.contains(video.channelId())) settled.add(video.id());
        }
        List<YoutubeDataApiClient.ChannelVideo> candidatesWithMetadata = fetched.stream()
                .filter(video -> video != null && candidates.contains(video.id()) && channels.contains(video.channelId()))
                .filter(video -> !video.liveOrUpcoming())
                .map(this::resolveNewTitle)
                .filter(video -> {
                    if (designated.contains(video.channelId()) || shortsPolicy.passesGroupRequirement(video)
                            || YoutubeIdExtractor.missingTitle(video.title()) || video.description() == null) {
                        return true;
                    }
                    settled.add(video.id());
                    return false;
                }).toList();
        Map<String, ChannelAudience> audiences = new HashMap<>();
        loadAudiences(candidatesWithMetadata, audiences);
        Map<String, Optional<Set<String>>> shortsByChannel = new HashMap<>();
        Map<String, Optional<Set<String>>> regularByChannel = new HashMap<>();
        Set<String> shorts = new LinkedHashSet<>();
        Set<String> regular = new LinkedHashSet<>();
        Set<String> memberIds = new LinkedHashSet<>();
        List<YoutubeDataApiClient.ChannelVideo> classified = new ArrayList<>();
        for (var video : candidatesWithMetadata) {
            if (designated.contains(video.channelId()) || MediaShortsPolicy.contentChecksExemptChannel(video.channelId())) {
                Set<String> shortIds = uploadFormatIds(shortsByChannel, video.channelId(), true);
                if (shortIds != null && shortIds.contains(video.id())) {
                    shorts.add(video.id());
                } else {
                    Set<String> regularIds = uploadFormatIds(regularByChannel, video.channelId(), false);
                    if (regularIds != null && regularIds.contains(video.id())) {
                        regular.add(video.id());
                    } else {
                        // 두 형식 목록 조회가 모두 성공했는데도 약 40분 이상 없으면(라이브 다시보기 등) 1시간 보류한다.
                        if (shortIds != null && regularIds != null
                                && pendingAttempts(video.id()) >= FORMAT_MISSING_SETTLE_ATTEMPTS) {
                            settled.add(video.id());
                        }
                        continue;
                    }
                }
                classified.add(video);
                continue;
            }
            ChannelAudience audience = audiences.get(video.channelId());
            var decision = MediaShortsPolicy.audienceDecision(audience);
            if (decision != MediaShortsPolicy.Decision.ACCEPTED) {
                if (!decision.needsRetry()) settled.add(video.id());
                continue;
            }
            Set<String> shortIds = uploadFormatIds(shortsByChannel, video.channelId(), true);
            boolean isShort = shortIds != null && shortIds.contains(video.id());
            boolean uncertain = shortClock(video) || blank(video.duration());
            if (!isShort && uncertain) {
                Set<String> regularIds = uploadFormatIds(regularByChannel, video.channelId(), false);
                if (regularIds != null && regularIds.contains(video.id())) {
                    uncertain = false;
                } else {
                    isShort = shortClock(video) && youtube.shortsThumbnail(video.id());
                }
            }
            if (isShort) {
                shorts.add(video.id());
            } else if (uncertain) {
                continue;
            } else if (shortsPolicy.officialChannel(video.channelId())
                    || allowed.contains(video.channelId())
                    || MediaSubsection.isMemberChannel(video.channelId())) {
                regular.add(video.id());
                if (MediaSubsection.isMemberChannel(video.channelId())) memberIds.add(video.id());
            } else {
                // Collaboration and other RSS long-form still use the scheduled hashtag/source checks.
                settled.add(video.id());
                continue;
            }
            classified.add(video);
        }
        Set<String> playlist = classified.stream().anyMatch(video -> regular.contains(video.id())
                && !MediaShortsPolicy.contentChecksExemptChannel(video.channelId())) ? mvPlaylistIds() : Set.of();
        UpsertOutcome outcome = classified.isEmpty() ? null : saveNew(() ->
                insertNew(scanned, classified, Set.of(), Set.of(), allowed, new UploadFormats(shorts, regular),
                        Set.of(), memberIds, Set.of(), audiences, rememberFancamChannels(classified, designated),
                        playlist, designated, tabs));
        if (outcome != null) {
            settled.addAll(outcome.settledIds());
            if (outcome.result().inserted() > 0) {
                lastFeedInsertedAt = clock.instant();
                lastFeedInsertedCount = outcome.result().inserted();
            }
        }
        for (String id : candidates) {
            if (settled.contains(id)) {
                feedSettledUntil.put(id, now.plusSeconds(3600));
                dropPending(id);
            } else {
                rememberPending(id, now);
            }
        }
        refreshCatalog(outcome);
        return outcome == null ? new Result(scanned, 0, 0, scanned) : outcome.result();
    }

    private Set<String> uploadFormatIds(Map<String, Optional<Set<String>>> cache, String id, boolean shorts) {
        return cache.computeIfAbsent(id, channel -> {
            List<String> found = youtube.listUploadFormatVideoIds(channel, shorts, 1);
            return found == null ? Optional.empty() : Optional.of(new LinkedHashSet<>(found));
        }).orElse(null);
    }

    private int pendingAttempts(String id) {
        synchronized (feedPending) {
            FeedRetry previous = feedPending.get(id);
            return previous == null ? 0 : previous.attempts();
        }
    }

    private static Set<String> formatChannels(Set<String> designated) {
        Set<String> channels = new LinkedHashSet<>(List.of(MediaSubsection.CHAEYEON_CHANNEL, MediaSubsection.HAYEON_CHANNEL));
        channels.addAll(designated);
        return channels;
    }

    private Set<String> feedChannels(Set<String> allowed, Set<String> designated) {
        Set<String> channels = new LinkedHashSet<>();
        if (!blank(channelId)) channels.add(channelId);
        channels.add(MediaSubsection.CHAEYEON_CHANNEL);
        channels.add(MediaSubsection.HAYEON_CHANNEL);
        channels.addAll(allowed);
        channels.addAll(MediaHashtags.officialCollaborationChannels());
        channels.removeIf(MediaKeywordChannels::designated);
        channels.addAll(designated);
        return channels;
    }

    private void queuePending(Set<String> ids, Instant now) {
        for (String id : ids) rememberPending(id, now);
    }

    private void rememberPending(String id, Instant now) {
        synchronized (feedPending) {
            FeedRetry previous = feedPending.get(id);
            if (previous == null && feedPending.size() >= FEED_QUEUE_LIMIT) {
                String oldest = feedPending.keySet().iterator().next();
                feedPending.remove(oldest);
            }
            int attempts = previous == null ? 1 : previous.attempts() + 1;
            Instant firstSeen = previous == null ? now : previous.firstSeen();
            feedPending.put(id, new FeedRetry(firstSeen, now.plusSeconds(attempts < 5 ? 0 : 600), attempts));
        }
    }

    private void dropPending(String id) {
        synchronized (feedPending) {
            feedPending.remove(id);
        }
    }

    private void importFreshShortsLocked() {
        var tabs = placementTabs();
        Set<String> designated = MediaKeywordChannels.active(tabs).keySet();
        String official = channelId;
        LinkedHashSet<String> officialShorts = listedIds(youtube.listUploadFormatVideoIds(official, true, 1));
        LinkedHashSet<String> memberShorts = new LinkedHashSet<>();
        for (String channel : formatChannels(designated)) {
            memberShorts.addAll(listedIds(youtube.listUploadFormatVideoIds(channel, true, 1)));
        }
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        ids.addAll(officialShorts);
        ids.addAll(memberShorts);
        if (ids.isEmpty()) return;
        Set<String> known = mediaRepository.findByYoutubeIdIn(ids).stream()
                .map(Media::getYoutubeId)
                .filter(id -> id != null && !id.isBlank())
                .map(id -> id.toLowerCase(Locale.ROOT))
                .collect(Collectors.toSet());
        List<String> freshIds = ids.stream().filter(id -> !known.contains(id.toLowerCase(Locale.ROOT))).toList();
        if (freshIds.isEmpty()) return;
        List<YoutubeDataApiClient.ChannelVideo> fetched = youtube.fetchChannelVideos(freshIds);
        if (fetched == null || fetched.isEmpty()) return;
        var videos = fetched.stream()
                .filter(video -> video != null && (!MediaKeywordChannels.designated(video.channelId())
                        || designated.contains(video.channelId())))
                .map(this::resolveNewTitle).toList();
        Map<String, ChannelAudience> audiences = new HashMap<>();
        loadAudiences(videos, audiences);
        UploadFormats formats = new UploadFormats(new LinkedHashSet<>(freshIds), Set.of());
        Set<String> allowed = allowedChannelIds();
        UpsertOutcome outcome = saveNew(() ->
                insertNew(freshIds.size(), videos, Set.of(), Set.of(), allowed, formats, Set.of(),
                        memberShorts, Set.of(), audiences, rememberFancamChannels(videos, designated), Set.of(), designated, tabs));
        refreshCatalog(outcome);
    }

    private static LinkedHashSet<String> listedIds(List<String> ids) {
        return ids == null ? new LinkedHashSet<>() : new LinkedHashSet<>(ids);
    }

    @Scheduled(scheduler = "mediaSyncScheduler", fixedDelay = 15000, initialDelay = 10000)
    public void scheduledSearch() {
        Instant now = clock.instant();
        ZonedDateTime kst = now.atZone(MediaSyncWindow.SEOUL);
        int hour = kst.getHour();
        if (!enabled || hour < 8 || !searchStarted.compareAndSet(false, true)) return;
        try {
            int slice = (hour - 8) / 2;
            Instant slot = kst.toLocalDate().atTime(8 + slice * 2, 0).atZone(MediaSyncWindow.SEOUL).toInstant();
            if (!slot.isAfter(lastCheckedSlice)) return;
            lastCheckedSlice = slot;
            if (syncWindow.isQuiet(now) || !youtube.hasApiKey() || youtube.dataQuotaPaused()) return;
            boolean canSearch = youtube.searchAllowed();
            // 08시 슬롯의 나무위키는 검색 예산·검색 일시중지와 별개로 하루 한 번 읽는다.
            if (!canSearch && slice != 0) return;
            if (!quotaLedger.claimSlice(slot, now)) return;
            SliceSearch results = canSearch ? searchSlice(kst.toLocalDate(), slice)
                    : new SliceSearch(Set.of(), Set.of(), false);
            if (syncWindow.isQuiet()) return;
            if (slice != 0 && !results.anySucceeded()) return;
            sync(0, 1, false, results, slice == 0);
            if (!results.anySucceeded()) return;
            quotaLedger.completeSlice(slot);
            searchedOnce.set(true);
            lastSearchSuccessAt = clock.instant();
            lastSearchFailureClass = null;
        } catch (RuntimeException error) {
            lastSearchFailureAt = clock.instant();
            lastSearchFailureClass = error.getClass().getSimpleName();
            log.warn("YouTube search slice failed ({})", lastSearchFailureClass);
        } finally {
            searchStarted.set(false);
        }
    }

    static Instant nextSearchSlice(Instant now) {
        ZonedDateTime kst = now.atZone(MediaSyncWindow.SEOUL);
        int hour = kst.getHour();
        if (hour < 8) return kst.toLocalDate().atTime(8, 0).atZone(MediaSyncWindow.SEOUL).toInstant();
        if (hour >= 22) return kst.toLocalDate().plusDays(1).atTime(8, 0).atZone(MediaSyncWindow.SEOUL).toInstant();
        return kst.toLocalDate().atTime((hour / 2 + 1) * 2, 0).atZone(MediaSyncWindow.SEOUL).toInstant();
    }

    private record SliceQuery(String query, String order, boolean officialSource) {}
    private record SliceSearch(Set<String> official, Set<String> hashtag, boolean anySucceeded) {}

    private SliceSearch searchSlice(LocalDate day, int slice) {
        Set<String> official = new LinkedHashSet<>();
        Set<String> hashtag = new LinkedHashSet<>();
        List<SliceQuery> queries = new ArrayList<>(SEARCHES_PER_CYCLE);
        queries.add(new SliceQuery("#tripleS", "date", true));
        queries.add(new SliceQuery("#트리플에스", "date", true));
        List<String> aliases = MediaHashtags.tripleSHashtagQueries();
        queries.add(new SliceQuery(aliases.get(0), "date", false));
        // Keep the same 20-query cohort for both passes, then advance member coverage the next KST day.
        int round = Math.toIntExact(day.toEpochDay());
        rotatingQueries(aliases.subList(1, aliases.size()), round, 6)
                .forEach(query -> queries.add(new SliceQuery(query, "date", false)));
        rotatingQueries(MediaHashtags.koreanMemberHashtagSearchQueries(), round, 11)
                .forEach(query -> queries.add(new SliceQuery(query, "viewCount", false)));
        int first = slice * SEARCHES_PER_SLICE % SEARCHES_PER_CYCLE;
        boolean succeeded = false;
        for (SliceQuery query : queries.subList(first, first + SEARCHES_PER_SLICE)) {
            if (syncWindow.isQuiet() || !youtube.searchAllowed()) break;
            YoutubeDataApiClient.SearchPage page = youtube.searchVideoPage(query.query(), null, null, query.order());
            if (page == null) continue;
            succeeded = true;
            (query.officialSource() ? official : hashtag).addAll(page.videoIds());
        }
        return new SliceSearch(official, hashtag, succeeded);
    }

    private void clearFeedPending() {
        synchronized (feedPending) {
            feedPending.clear();
        }
    }

    private void runQuietly(Supplier<Result> action) {
        if (!enabled) return;
        try {
            if (youtube.hasApiKey()) action.get();
        } catch (RuntimeException error) {
            // HTTP 예외 메시지에는 API 키가 포함될 수 있다.
            log.warn("유튜브 동기화 실패 ({})", error.getClass().getSimpleName());
        }
    }

    private Result sync(int officialPages, int externalPages, boolean discoverNotable) {
        return sync(officialPages, externalPages, discoverNotable, null, externalPages > 0);
    }

    private Result sync(int officialPages, int externalPages, boolean discoverNotable,
                        SliceSearch slice, boolean includeNamu) {
        if (!lock.tryLock()) {
            throw new IllegalStateException("유튜브 채널 동기화가 이미 진행 중입니다.");
        }
        try {
            if (!youtube.hasApiKey()) {
                throw new IllegalStateException("유튜브 API 키가 없습니다.");
            }
            if (youtube.dataQuotaPaused()) {
                throw new IllegalStateException("유튜브 API 할당량이 소진되어 동기화를 잠시 멈춥니다.");
            }
            var tabs = placementTabs();
            Set<String> designated = MediaKeywordChannels.active(tabs).keySet();
            boolean rssCoversChannels = slice != null || (feedEnabled && externalPages > 0 && !discoverNotable);
            List<String> officialIds = slice == null ? officialVideoIds(officialPages) : List.of();
            Set<String> namuIds = includeNamu ? new LinkedHashSet<>(namu.videoIds()) : Set.of();
            Set<String> namuExternalIds = includeNamu ? new LinkedHashSet<>(namu.externalVideoIds()) : Set.of();
            Set<String> mvIds = slice == null && externalPages > 0 ? mvPlaylistIds() : Set.of();
            Set<String> allowedIds = externalPages > 0 ? allowedChannelIds() : Set.of();
            Set<String> publisherIds = externalPages > 0 && !rssCoversChannels
                    ? publisherVideoIds(allowedIds, externalPages) : Set.of();
            LinkedHashSet<String> allIds = new LinkedHashSet<>();
            allIds.addAll(officialIds);
            allIds.addAll(namuIds);
            allIds.addAll(namuExternalIds);
            allIds.addAll(mvIds);
            allIds.addAll(publisherIds);
            if (slice != null) allIds.addAll(slice.official());
            else if (externalPages > 0) allIds.addAll(officialHashtagSearchIds());
            Set<String> hashtagIds = slice != null ? slice.hashtag()
                    : externalPages > 0 ? hashtagSearchIds(discoverNotable) : Set.of();
            Map<String, ChannelAudience> audiences = new HashMap<>();
            allIds.addAll(hashtagIds);
            Set<String> memberIds = (discoverNotable || externalPages > 0) && !rssCoversChannels
                    ? chaeyeonChannelVideoIds() : Set.of();
            Set<String> designatedUploads = externalPages > 0 && !rssCoversChannels
                    ? designated.stream().flatMap(id -> channelVideoIds(id).stream()).collect(Collectors.toSet())
                    : Set.of();
            allIds.addAll(designatedUploads);
            Set<String> popularIds = discoverNotable ? popularVideoIds() : Set.of();
            allIds.addAll(memberIds);
            allIds.addAll(popularIds);
            Set<String> artistShorts = externalPages > 0 && !rssCoversChannels ? recentArtistShortIds() : Set.of();
            Set<String> formatChannels = memberIds.isEmpty() ? new LinkedHashSet<>() : formatChannels(Set.of());
            if (!designatedUploads.isEmpty()) formatChannels.addAll(designated);
            Set<String> memberShorts = memberFormatIds(formatChannels, true);
            Set<String> memberRegular = memberFormatIds(formatChannels, false);
            Set<String> candidateIds = new LinkedHashSet<>(allIds);
            candidateIds.addAll(artistShorts);
            int scanned = candidateIds.size();
            if (externalPages == 0) {
                Instant now = Instant.now();
                latestRetryAt.entrySet().removeIf(entry -> !entry.getValue().isAfter(now));
                candidateIds.removeAll(latestRetryAt.keySet());
            }
            if (slice == null && !candidateIds.isEmpty()) {
                // 이미 저장한 영상에는 videos.list 및 형식별 playlistItems.list를 다시 쓰지 않는다.
                mediaRepository.findByYoutubeIdIn(candidateIds).forEach(row -> candidateIds.remove(row.getYoutubeId()));
            }
            if (slice != null && !candidateIds.isEmpty()) {
                Set<String> removed = removedYoutubeIds();
                Set<String> stored = storedYoutubeIds(candidateIds);
                candidateIds.removeIf(id -> removed.contains(id.toLowerCase(Locale.ROOT))
                        || stored.contains(id.toLowerCase(Locale.ROOT)) || EXCLUDED_VIDEO_IDS.contains(id));
            }
            if (candidateIds.isEmpty()) return new Result(scanned, 0, 0, scanned);
            List<YoutubeDataApiClient.ChannelVideo> videos = youtube.fetchChannelVideos(candidateIds).stream()
                    .filter(video -> video == null || !MediaKeywordChannels.designated(video.channelId())
                            || (designated.contains(video.channelId())
                            && (memberShorts.contains(video.id()) || memberRegular.contains(video.id()))))
                    .map(this::resolveNewTitle)
                    .filter(video -> video == null || allIds.contains(video.id())
                            || MediaShortsPolicy.hasGroupName(video.title(), video.description()))
                    .toList();
            loadAudiences(videos, audiences);
            List<YoutubeDataApiClient.ChannelVideo> eligible = videos.stream()
                    .filter(video -> passesAudience(video, audiences)).toList();
            Set<String> hashtagUploads = eligibleHashtagUploads(eligible, hashtagIds, allowedIds, audiences);
            Set<String> officialSet = new LinkedHashSet<>(officialIds);
            if (!formatChannels.contains(MediaSubsection.CHAEYEON_CHANNEL)) {
                List<String> chaeyeonIds = eligible.stream().filter(video -> !video.liveOrUpcoming())
                        .filter(video -> MediaShortsPolicy.contentChecksExemptChannel(video.channelId()))
                        .map(YoutubeDataApiClient.ChannelVideo::id).toList();
                if (!chaeyeonIds.isEmpty()) {
                    String channel = MediaSubsection.CHAEYEON_CHANNEL;
                    memberShorts.addAll(listedIds(youtube.listUploadFormatVideoIds(channel, true, 1)));
                    if (!memberShorts.containsAll(chaeyeonIds)) {
                        memberRegular.addAll(listedIds(youtube.listUploadFormatVideoIds(channel, false, 1)));
                    }
                }
            }
            UploadFormats formats = uploadFormats(eligible, officialSet, artistShorts, memberShorts, memberRegular, slice == null ? officialPages : 1);
            // 최초 저장 후에는 재배치하지 않으므로 1분 경로도 새 롱폼 후보가 있을 때만 MV 목록을 확인한다.
            Set<String> playlist = (slice != null || externalPages == 0) && eligible.stream()
                    .anyMatch(v -> !v.liveOrUpcoming() && !MediaShortsPolicy.contentChecksExemptChannel(v.channelId())
                            && !formats.shorts().contains(v.id())) ? mvPlaylistIds() : mvIds;
            List<YoutubeDataApiClient.ChannelVideo> classified = (feedEnabled || externalPages == 0) ? videos.stream()
                    .filter(video -> video != null && video.id() != null && !formatUncertain(video, formats)).toList() : videos;
            UpsertOutcome outcome = saveNew(() ->
                    insertNew(scanned, classified, namuIds, namuExternalIds, allowedIds, formats, hashtagUploads,
                            memberIds, popularIds, audiences, rememberFancamChannels(videos, designated), playlist, designated, tabs));
            if (externalPages == 0 && outcome != null) {
                Instant retry = Instant.now().plusSeconds(3600);
                outcome.settledIds().forEach(id -> latestRetryAt.put(id, retry));
            }
            refreshCatalog(outcome);
            return outcome == null ? new Result(scanned, 0, 0, 0) : outcome.result();
        } finally {
            lock.unlock();
        }
    }

    private List<String> officialVideoIds(int maxPages) {
        String playlist = youtube.resolveUploadsPlaylist(handle, channelId);
        if (playlist == null || playlist.isBlank()) {
            throw new IllegalStateException("채널을 찾지 못했습니다.");
        }
        List<String> ids = youtube.listUploadedVideoIds(playlist, maxPages);
        if (ids == null) {
            throw new IllegalStateException("채널 영상 목록을 가져오지 못했습니다.");
        }
        return ids;
    }

    private record UploadFormats(Set<String> shorts, Set<String> regular) {}

    private Set<String> recentArtistShortIds() {
        Set<String> ids = new LinkedHashSet<>();
        for (String artistChannel : MediaHashtags.officialCollaborationChannels()) {
            List<String> latest = youtube.listUploadFormatVideoIds(artistChannel, true, 1);
            if (latest != null) ids.addAll(latest);
        }
        return ids;
    }

    private UploadFormats uploadFormats(List<YoutubeDataApiClient.ChannelVideo> videos,
                                        Set<String> officialIds, Set<String> artistShorts,
                                        Set<String> memberShorts, Set<String> memberRegular, int maxPages) {
        boolean checkOfficial = videos.stream().anyMatch(video -> shortsPolicy.officialChannel(video.channelId()));
        Set<String> shortIds = checkOfficial ? formatPlaylistIds(true, maxPages) : new LinkedHashSet<>();
        shortIds.addAll(artistShorts);
        shortIds.addAll(memberShorts);
        Set<String> regularIds = checkOfficial ? formatPlaylistIds(false, maxPages) : new LinkedHashSet<>();
        regularIds.addAll(memberRegular);
        regularIds.removeAll(shortIds);
        for (YoutubeDataApiClient.ChannelVideo video : videos) {
            if (video == null || video.liveOrUpcoming() || shortIds.contains(video.id()) || regularIds.contains(video.id())
                    || MediaShortsPolicy.contentChecksExemptChannel(video.channelId())
                    || officialIds.contains(video.id())
                    || shortsPolicy.officialChannel(video.channelId())
                    || !MediaShortsPolicy.hasBothGroupMarks(video.title(), video.description())
                    || (!shortClock(video) && !blank(video.duration()))) continue;
            detectUploadFormat(video, shortIds, regularIds);
        }
        return new UploadFormats(shortIds, regularIds);
    }

    private void detectUploadFormat(YoutubeDataApiClient.ChannelVideo video, Set<String> shortIds, Set<String> regularIds) {
        if (youtube.hasUploadFormat(video.channelId(), video.id(), true)) shortIds.add(video.id());
        else if (youtube.hasUploadFormat(video.channelId(), video.id(), false)) regularIds.add(video.id());
        else if (shortClock(video) && youtube.shortsThumbnail(video.id())) shortIds.add(video.id());
    }

    private void loadAudiences(List<YoutubeDataApiClient.ChannelVideo> videos, Map<String, ChannelAudience> audiences) {
        List<String> ids = videos.stream().filter(video -> video != null && !video.liveOrUpcoming())
                .map(YoutubeDataApiClient.ChannelVideo::channelId).filter(id -> id != null && !id.isBlank())
                .filter(id -> !MediaKeywordChannels.designated(id) && !MediaShortsPolicy.contentChecksExemptChannel(id)
                        && !audiences.containsKey(id))
                .distinct().toList();
        if (ids.isEmpty()) return;
        Map<String, ChannelAudience> fetched = youtube.fetchChannelAudiences(ids);
        ids.forEach(id -> audiences.put(id, fetched.get(id)));
    }

    private static boolean passesAudience(YoutubeDataApiClient.ChannelVideo video, Map<String, ChannelAudience> audiences) {
        return video != null && video.channelId() != null
                && (MediaShortsPolicy.contentChecksExemptChannel(video.channelId())
                    || MediaShortsPolicy.audienceDecision(audiences.get(video.channelId())) == MediaShortsPolicy.Decision.ACCEPTED);
    }

    /** 길이가 짧으면 썸네일도 확인한다. 더 긴 쇼츠는 쇼츠 목록으로 가른다. */
    private static boolean shortClock(YoutubeDataApiClient.ChannelVideo video) {
        Integer seconds = MediaOrdering.durationSeconds(video == null ? null : video.duration());
        return seconds != null && seconds > 0 && seconds <= 180;
    }

    private static boolean requiresShortsPolicy(YoutubeDataApiClient.ChannelVideo video, UploadFormats formats) {
        return formats.shorts().contains(video.id())
                || (!formats.regular().contains(video.id()) && (shortClock(video) || blank(video.duration())));
    }

    private static boolean formatUncertain(YoutubeDataApiClient.ChannelVideo video, UploadFormats formats) {
        return requiresShortsPolicy(video, formats) && !formats.shorts().contains(video.id());
    }

    /** 채연·하연 채널의 쇼츠 목록과 롱폼 목록. 길이로 가리지 않는다. */
    private Set<String> memberFormatIds(Set<String> channels, boolean shorts) {
        Set<String> ids = new LinkedHashSet<>();
        for (String channel : channels) {
            List<String> found = youtube.listUploadFormatVideoIds(channel, shorts, 0);
            if (found != null) ids.addAll(found);
        }
        return ids;
    }

    private Set<String> formatPlaylistIds(boolean shorts, int maxPages) {
        List<String> ids = youtube.listUploadFormatVideoIds(channelId, shorts, maxPages);
        return ids == null ? new LinkedHashSet<>() : new LinkedHashSet<>(ids);
    }

    private Set<String> mvPlaylistIds() {
        if (mvPlaylistId == null || mvPlaylistId.isBlank()) return Set.of();
        List<String> ids = youtube.listUploadedVideoIds(mvPlaylistId.trim(), 0);
        return ids == null ? Set.of() : new LinkedHashSet<>(ids);
    }

    private List<String> officialHashtagSearchIds() {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        ids.addAll(youtube.searchVideoIds("#tripleS", null, 1));
        ids.addAll(youtube.searchVideoIds("#트리플에스", null, 1));
        return new ArrayList<>(ids);
    }

    /** 12시간 작업마다 그룹 검색과 멤버 검색을 합쳐 20건 이내로 순환한다. */
    private Set<String> hashtagSearchIds(boolean full) {
        Set<String> ids = new LinkedHashSet<>();
        List<String> queries = MediaHashtags.tripleSHashtagQueries();
        ids.addAll(youtube.searchHashtagVideoIds(queries.get(0), full ? 2 : 1));
        int round = searchRound++;
        List<String> aliases = queries.subList(1, queries.size());
        for (String query : rotatingQueries(aliases, round, full ? aliases.size() : 6)) {
            ids.addAll(youtube.searchHashtagVideoIds(query, 1));
        }
        List<String> names = MediaHashtags.koreanMemberHashtagSearchQueries();
        for (String query : rotatingQueries(names, round, full ? names.size() : 11)) {
            YoutubeDataApiClient.SearchPage page = youtube.searchVideoPage(query, null, null, "viewCount");
            if (page != null && page.videoIds() != null) ids.addAll(page.videoIds());
        }
        return ids;
    }

    private static List<String> rotatingQueries(List<String> queries, int round, int limit) {
        List<String> result = new ArrayList<>();
        for (int i = 0; i < Math.min(limit, queries.size()); i++) {
            result.add(queries.get(Math.floorMod(round * limit + i, queries.size())));
        }
        return result;
    }

    /** 이번 목록과 이미 기록된 채널 중 fancam·팬캠을 올린 채널을 모은다. */
    private Set<String> rememberFancamChannels(List<YoutubeDataApiClient.ChannelVideo> videos,
                                               Set<String> designated) {
        Set<String> blocked = new LinkedHashSet<>();
        for (MediaFancamChannel known : fancamChannels.findAll()) {
            if (known.getChannelId() != null) blocked.add(known.getChannelId());
        }
        List<MediaFancamChannel> fresh = new ArrayList<>();
        if (videos != null) {
            for (YoutubeDataApiClient.ChannelVideo video : videos) {
                if (video == null || video.channelId() == null || video.channelId().isBlank()
                        || shortsPolicy.officialChannel(video.channelId()) || designated.contains(video.channelId())
                        || MediaShortsPolicy.contentChecksExemptChannel(video.channelId())) continue;
                if (!MediaShortsPolicy.fancamUpload(video.title(), video.description())) continue;
                if (blocked.add(video.channelId())) fresh.add(new MediaFancamChannel(video.channelId()));
            }
        }
        if (!fresh.isEmpty()) fancamChannels.saveAll(fresh);
        return blocked;
    }

    private void refreshCatalog(UpsertOutcome outcome) {
        if (outcome == null) return;
        if (outcome.listingChanged()) catalogCache.evictAndWarm();
    }

    private Set<String> eligibleHashtagUploads(List<YoutubeDataApiClient.ChannelVideo> videos, Set<String> searched,
                                               Set<String> allowedIds, Map<String, ChannelAudience> audiences) {
        if (searched.isEmpty()) return Set.of();
        List<YoutubeDataApiClient.ChannelVideo> candidates = videos.stream()
                .filter(video -> video != null && searched.contains(video.id()) && !video.liveOrUpcoming())
                .filter(video -> video.viewCount() != null && video.viewCount() >= MIN_EXTERNAL_VIEWS)
                .filter(video -> !shortsPolicy.officialChannel(video.channelId()))
                .filter(video -> MediaHashtags.hasDiscoveryHashtag(video.title(), video.description()))
                .filter(video -> !MediaHashtags.looksFanUpload(video.title(), video.description(), video.channelTitle(), null))
                .toList();
        Set<String> accepted = new LinkedHashSet<>();
        for (YoutubeDataApiClient.ChannelVideo video : candidates) {
            YoutubeDataApiClient.ChannelAudience audience = audiences.get(video.channelId());
            if (qualifiedHashtagUpload(video, audience, allowedIds)) accepted.add(video.id());
        }
        return accepted;
    }

    /** 구독자 기준을 통과한 채널에서 그룹 표기와 멤버 해시태그, 또는 출처 근거를 확인한다. */
    private static boolean qualifiedHashtagUpload(YoutubeDataApiClient.ChannelVideo video,
                                                  YoutubeDataApiClient.ChannelAudience audience,
                                                  Set<String> allowedIds) {
        if (MediaShortsPolicy.audienceDecision(audience) != MediaShortsPolicy.Decision.ACCEPTED) return false;
        if (!MediaShortsPolicy.hasBothGroupMarks(video.title(), video.description())) return false;
        if (OtherIdolNames.inTitle(video.title())) return false;
        if (MediaHashtags.reviewedFanChannel(video.channelId())
                || MediaHashtags.looksFanUpload(video.title(), video.description(), video.channelTitle(), audience.description())
                || MediaShortsPolicy.blockedAutoUpload(video)) {
            return false;
        }
        if (MediaHashtags.hasKoreanMemberHashtag(video.title(), video.description())
                && MediaShortsPolicy.hasGroupName(video.title(), video.description())) return true;
        return MediaHashtags.hasTripleSDiscoveryTag(video.title(), video.description(), video.channelTitle(), audience.description())
                && (allowedIds.contains(video.channelId()) || MediaHashtags.channelNameEndsWithOfficial(video.channelTitle())
                    || MediaHashtags.hasPublisherEvidence(video.channelId(), audience.description(), video.description()));
    }

    private Set<String> allowedChannelIds() {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (String source : splitCsv(externalHandles)) {
            String id = youtube.resolveChannelId(source);
            if (id != null && !id.isBlank() && !MediaKeywordChannels.designated(id.trim())) ids.add(id.trim());
        }
        return ids;
    }

    /** 채연 채널 업로드를 별도 수집한다. */
    private Set<String> chaeyeonChannelVideoIds() {
        return channelVideoIds(MediaSubsection.CHAEYEON_CHANNEL);
    }

    private Set<String> channelVideoIds(String channel) {
        Set<String> videoIds = new LinkedHashSet<>();
        String playlist = youtube.resolveUploadsPlaylist(null, channel);
        if (playlist == null || playlist.isBlank()) return videoIds;
        List<String> ids = youtube.listUploadedVideoIds(playlist, 0);
        if (ids != null) videoIds.addAll(ids);
        return videoIds;
    }

    /** 조회수순 검색. 한 페이지에서 5만 미만이 나오면 다음 페이지는 요청하지 않는다. */
    private Set<String> popularVideoIds() {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        for (String query : List.of("tripleS", "트리플에스")) {
            String pageToken = null;
            for (int page = 0; page < 10; page++) {
                YoutubeDataApiClient.SearchPage found = youtube.searchVideoPage(query, null, pageToken, "viewCount");
                if (found == null || found.videoIds() == null || found.videoIds().isEmpty()) break;
                List<YoutubeDataApiClient.ChannelVideo> videos = youtube.fetchChannelVideos(found.videoIds());
                boolean below = false;
                if (videos != null) {
                    for (YoutubeDataApiClient.ChannelVideo video : videos) {
                        if (video == null || video.id() == null) continue;
                        if (video.viewCount() == null || video.viewCount() < MediaSubsection.POPULAR_MIN_VIEWS) {
                            below = true;
                            continue;
                        }
                        if (MediaSubsection.notable(video.title(), video.description(), video.viewCount())) {
                            ids.add(video.id());
                        }
                    }
                }
                if (below || found.nextPageToken() == null || found.nextPageToken().isBlank()) break;
                pageToken = found.nextPageToken();
            }
        }
        return ids;
    }

    private Set<String> publisherVideoIds(Set<String> allowedIds, int maxPages) {
        Set<String> videoIds = new LinkedHashSet<>();
        for (String allowedId : allowedIds) {
            String playlist = youtube.resolveUploadsPlaylist(null, allowedId);
            if (playlist == null || playlist.isBlank()) continue;
            List<String> ids = youtube.listUploadedVideoIds(playlist, maxPages);
            if (ids != null) videoIds.addAll(ids);
        }
        return videoIds;
    }

    private record UpsertOutcome(Result result, boolean listingChanged, Set<String> settledIds) {}

    private UpsertOutcome saveNew(Supplier<UpsertOutcome> action) {
        insertLock.lock();
        try {
            return new TransactionTemplate(transactionManager).execute(status -> action.get());
        } finally {
            insertLock.unlock();
        }
    }

    private Set<String> storedYoutubeIds(Collection<String> ids) {
        return mediaRepository.findByYoutubeIdIn(ids).stream().map(Media::getYoutubeId)
                .filter(id -> id != null).map(id -> id.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
    }

    private Set<String> removedYoutubeIds() {
        return removals.findRemovedYoutubeIds().stream().map(id -> id.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
    }

    // 일괄 조회에서 제목이 빠진 신규 후보만 저장 트랜잭션 전에 보강한다.
    private YoutubeDataApiClient.ChannelVideo resolveNewTitle(YoutubeDataApiClient.ChannelVideo video) {
        if (video == null || video.id() == null || video.liveOrUpcoming()
                || !YoutubeIdExtractor.missingTitle(video.title())) return video;
        Map<String, Object> info = mediaService.makeYoutubeInfo(video.id());
        String title = info == null ? null : (String) info.get("title");
        if (YoutubeIdExtractor.missingTitle(title)) return video;
        return new YoutubeDataApiClient.ChannelVideo(video.id(), title, video.publishedOn(), video.duration(),
                video.isoDuration(), video.viewCount(), video.liveBroadcastContent(), video.channelId(),
                video.channelTitle(), video.description());
    }

    private UpsertOutcome insertNew(
            int scanned,
            List<YoutubeDataApiClient.ChannelVideo> videos,
            Set<String> namuIds,
            Set<String> namuExternalIds,
            Set<String> allowedIds,
            UploadFormats formats,
            Set<String> hashtagUploads,
            Set<String> memberIds,
            Set<String> popularIds,
            Map<String, ChannelAudience> audiences,
            Set<String> fancamChannels,
            Set<String> mvIds,
            Set<String> designated,
            List<MediaKeywordPlacement.Tab> tabs
    ) {
        Set<String> existing = storedYoutubeIds(videos.stream()
                .filter(video -> video != null && video.id() != null)
                .map(YoutubeDataApiClient.ChannelVideo::id).toList());
        List<Artist> artists = artistRepository.findAll();
        Set<String> externalMemberTags = MediaHashtags.externalMemberTags(artists);
        Set<String> removedIds = removedYoutubeIds();
        Set<String> settled = new LinkedHashSet<>();
        int inserted = 0;
        int skipped = Math.max(0, scanned - videos.size());
        List<Media> batch = new ArrayList<>();
        MediaUploadPlacement placement = null;
        for (YoutubeDataApiClient.ChannelVideo video : videos) {
            if (video == null || video.id() == null || YoutubeIdExtractor.missingTitle(video.title())
                    || EXCLUDED_VIDEO_IDS.contains(video.id())
                    || existing.contains(video.id().toLowerCase(Locale.ROOT))
                    || removedIds.contains(video.id().toLowerCase(Locale.ROOT))) {
                skipped++;
                continue;
            }
            boolean platformShort = formats.shorts().contains(video.id());
            boolean contentChecksExempt = MediaShortsPolicy.contentChecksExemptChannel(video.channelId());
            if (contentChecksExempt && !platformShort && !formats.regular().contains(video.id())) {
                skipped++;
                continue;
            }
            boolean official = shortsPolicy.officialChannel(video.channelId());
            boolean checkShort = requiresShortsPolicy(video, formats);
            boolean fromHashtag = !official && hashtagUploads.contains(video.id());
            boolean collaborationShort = platformShort && !official
                    && MediaHashtags.officialCollaborationChannels().contains(video.channelId());
            boolean fromNamuExternal = containsId(namuExternalIds, video.id());
            boolean memberChannel = memberIds.contains(video.id()) && MediaSubsection.isMemberChannel(video.channelId());
            boolean separateSource = memberChannel || fromHashtag || fromNamuExternal
                    || containsId(namuIds, video.id()) || containsId(popularIds, video.id());
            boolean designatedChannel = video.channelId() != null && designated.contains(video.channelId());
            var decision = designatedChannel ? shortsPolicy.designatedDecision(video)
                    : shortsPolicy.autoDecision(video, video.channelId() == null ? null : audiences.get(video.channelId()),
                    checkShort, platformShort, separateSource, externalMemberTags, allowedIds, fancamChannels);
            if (!formatUncertain(video, formats) && !decision.needsRetry()) settled.add(video.id());
            if (decision != MediaShortsPolicy.Decision.ACCEPTED) {
                skipped++;
                continue;
            }
            if (placement == null) {
                placement = new MediaUploadPlacement(tabs, mediaRepository.latestPublications(),
                        LocalDate.now(java.time.ZoneId.of("Asia/Seoul")));
            }
            List<String> groupMembers = groupCast.membersMentioned(video.title(), video.description());
            Set<Artist> cast = resolveCast(video, artists, groupMembers);
            var dest = placement.place(new MediaUploadPlacement.Upload(video.title(), video.description(),
                    video.channelId(), official, platformShort, !contentChecksExempt && mvIds.contains(video.id()),
                    placementCastSize(video, artists, cast, groupMembers)));
            if (dest.newSubsectionLabel() != null) {
                String key = mediaNav.ensureUploadSeason(dest.tab(), dest.newSubsectionLabel());
                dest = MediaKeywordPlacement.Destination.of(dest.tab(), key);
                // 같은 수집 묶음의 다음 영상도 방금 생긴 시즌을 사용할 수 있게 한다.
                tabs = placementTabs();
                placement = null;
            }
            String tab = dest.tab() == null ? MediaNavService.POOL : dest.tab();
            Media created = newMedia(video, official, tab);
            created.setSubsection(dest.storedSubsection());
            created.setArtists(cast);
            created.setCuratedTab(!designatedChannel && !contentChecksExempt && (fromHashtag || collaborationShort));
            batch.add(created);
            existing.add(video.id().toLowerCase(Locale.ROOT));
            inserted++;
            settled.add(video.id());
            if (batch.size() >= SAVE_BATCH) {
                mediaRepository.saveAll(batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) mediaRepository.saveAll(batch);
        return new UpsertOutcome(new Result(scanned, inserted, 0, skipped), inserted > 0, settled);
    }

    static int placementCastSize(YoutubeDataApiClient.ChannelVideo video, List<Artist> artists,
                                 Set<Artist> cast, List<String> groupMembers) {
        if (!MediaTabClassifier.isFancam(video.title())) return cast.size();
        int inTitle = MediaStoredCast.match(withoutDelayNotice(video.title()), "", artists).size();
        if (inTitle > 0) return inTitle;
        int inDescription = MediaStoredCast.match("", withoutDelayNotice(video.description()), artists).size();
        if (inDescription > 0) return inDescription;
        if (!groupMembers.isEmpty() || MediaHashtags.mentionsTripleS(video.title(), video.description())
                || GROUP_FANCAM.matcher(video.title() + "\n" + video.description()).find()) {
            return 2;
        }
        return 0;
    }

    private static String withoutDelayNotice(String text) {
        // 일정 지연 안내의 일반명사는 직캠 하위 탭을 결정할 때만 제외한다.
        return text == null ? "" : DELAY_NOTICE.matcher(text).replaceAll(" ");
    }

    static Set<Artist> resolveCast(YoutubeDataApiClient.ChannelVideo video, List<Artist> artists, List<String> groups) {
        Set<Artist> cast = MediaStoredCast.match(video.title(), video.description(), artists);
        for (Artist artist : artists) {
            if (groups.contains(artist.getName())) cast.add(artist);
        }
        return cast;
    }

    private List<MediaKeywordPlacement.Tab> placementTabs() {
        var state = mediaNav.state();
        if (state == null) return List.of();
        return state.tabs().stream().map(tab -> new MediaKeywordPlacement.Tab(
                tab.key(), tab.label(), tab.subsections().stream()
                        .map(sub -> new MediaKeywordPlacement.Sub(sub.key(), sub.label())).toList())).toList();
    }

    private Media newMedia(
            YoutubeDataApiClient.ChannelVideo video,
            boolean official,
            String tab
    ) {
        LocalDate published = parseDate(video.publishedOn());
        String title = clipTitle(video.title());
        return Media.builder()
                .youtubeId(video.id())
                .channelId(storedChannelId(video, official))
                .tab(tab)
                .mediaTitle(title)
                .mediaDur(video.duration() == null ? "" : video.duration())
                .viewCount(video.viewCount() == null ? 0L : video.viewCount())
                .description("")
                .publishedOn(published)
                .sortOrder(sortOrder(published))
                .build();
    }

    private String storedChannelId(YoutubeDataApiClient.ChannelVideo video, boolean official) {
        if (video != null && !blank(video.channelId())) return video.channelId().trim();
        return official ? channelId : "";
    }

    private static boolean containsId(Set<String> ids, String id) {
        if (ids == null || id == null || id.isBlank()) return false;
        if (ids.contains(id)) return true;
        return ids.contains(id.toLowerCase(Locale.ROOT));
    }

    private static List<String> splitCsv(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        List<String> values = new ArrayList<>();
        for (String part : raw.split(",")) {
            if (part != null && !part.isBlank()) values.add(part.trim());
        }
        return values;
    }

    private static String clipTitle(String title) {
        if (title == null) return "";
        String trimmed = title.trim();
        return trimmed.length() <= TITLE_MAX ? trimmed : trimmed.substring(0, TITLE_MAX);
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank() || raw.length() < 10) return null;
        try {
            return LocalDate.parse(raw.substring(0, 10));
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static long sortOrder(LocalDate published) {
        if (published == null) return 0L;
        return published.getYear() * 10_000L + published.getMonthValue() * 100L + published.getDayOfMonth();
    }
}
