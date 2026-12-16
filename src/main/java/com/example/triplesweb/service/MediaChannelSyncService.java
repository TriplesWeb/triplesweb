package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.NamuWikiYoutubeClient;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelAudience;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaHashtags;
import com.example.triplesweb.media.MediaKeywordPlacement;
import com.example.triplesweb.media.OtherIdolNames;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.media.MediaTabClassifier;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.entity.MediaFancamChannel;
import com.example.triplesweb.repository.MediaFancamChannelRepository;
import com.example.triplesweb.repository.MediaRemovalRepository;
import com.example.triplesweb.util.MediaOrdering;
import com.example.triplesweb.repository.MediaRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * 공식 채널 업로드와 나무위키 tripleS 본문·하위문서의 유튜브 링크를 media 테이블에 넣는다.
 * 기동 직후와 /media/official 진입 때 그 링크를 읽고, 실패하면 다시 시도한다.
 * 나무위키 목록이 비면 지정 채널 업로드 중 제목에 tripleS가 명시된 영상을 후보로 보충한다.
 * 팬메이드·지정 업로더가 아닌 영상·다른 가수 콘텐츠는 지우고, 이미 있는 공식·지정 출처 영상은 남긴다.
 * 이미 있는 행의 관리자 설명·멤버·탭은 유지하고, 빈 메타만 채운다.
 */
@Service
@RequiredArgsConstructor
public class MediaChannelSyncService {
    private static final Logger log = LoggerFactory.getLogger(MediaChannelSyncService.class);

    public record Result(int scanned, int inserted, int updated, int skipped) {}

    private static final int SAVE_BATCH = 50;
    private static final int TITLE_MAX = 255;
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
    /** 쇼츠 탭이 여는 최신 쇼츠 수집. 6시간 검색과 겹쳐도 페이지를 그 검색이 끝날 때까지 붙잡지 않는다. */
    private final ReentrantLock freshShortsLock = new ReentrantLock();

    @Autowired(required = false)
    private MediaNavService mediaNav;
    private final AtomicBoolean searchedOnce = new AtomicBoolean(false);
    private final AtomicBoolean searchStarted = new AtomicBoolean(false);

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
        return lock.isLocked() || (searchStarted.get() && !searchedOnce.get());
    }

    @EventListener(ApplicationReadyEvent.class)
    public void onApplicationReady() {
        ensureExternalSearch();
    }

    /** 기동 직후 구독자·조회수·이름 조건을 채운 영상을 저장한다. 아직 안 모았으면 백그라운드에서 읽는다. */
    public void ensureExternalSearch() {
        if (!enabled || searchedOnce.get() || !youtube.hasApiKey()) return;
        if (!searchStarted.compareAndSet(false, true)) return;
        Thread worker = new Thread(() -> {
            try {
                runQuietly(this::searchAndMark);
            } finally {
                if (!searchedOnce.get()) searchStarted.set(false);
            }
        }, "media-youtube-search");
        worker.setDaemon(true);
        worker.start();
    }

    @Scheduled(fixedDelayString = "${media.sync.latest-ms:60000}", initialDelayString = "${media.sync.initial-delay-ms:5000}")
    public void scheduledLatest() {
        runQuietly(() -> searchedOnce.get() ? syncLatest() : searchAndMark());
    }

    /**
     * 쇼츠 탭을 열 때 공식 채널과 멤버 채널의 최신 쇼츠 한 페이지를 바로 넣는다.
     * 이미 저장된 영상은 제목, 설명, 탭, 속탭, 조회수, 출연, 공개일을 바꾸지 않는다.
     */
    public void importFreshShorts() {
        if (!enabled || !youtube.hasApiKey()) return;
        freshShortsLock.lock();
        try {
            importFreshShortsLocked();
        } catch (RuntimeException error) {
            log.warn("새 쇼츠를 쇼츠 탭에 넣지 못했습니다.", error);
        } finally {
            freshShortsLock.unlock();
        }
    }

    private void importFreshShortsLocked() {
        String official = channelId;
        LinkedHashSet<String> officialShorts = listedIds(youtube.listUploadFormatVideoIds(official, true, 1));
        LinkedHashSet<String> memberShorts = new LinkedHashSet<>();
        for (String channel : List.of(MediaSubsection.CHAEYEON_CHANNEL, MediaSubsection.HAYEON_CHANNEL)) {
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
        List<YoutubeDataApiClient.ChannelVideo> videos = youtube.fetchChannelVideos(freshIds);
        if (videos == null || videos.isEmpty()) return;
        Map<String, ChannelAudience> audiences = new HashMap<>();
        loadAudiences(videos, audiences);
        UploadFormats formats = new UploadFormats(new LinkedHashSet<>(freshIds), Set.of());
        Set<String> fancam = rememberFancamChannels(videos);
        Set<String> approved = approvedShorts(videos, formats, officialShorts, audiences, allowedChannelIds(), fancam);
        UpsertOutcome outcome = new TransactionTemplate(transactionManager).execute(status ->
                upsert(freshIds.size(), videos, officialShorts, Set.of(), Set.of(), Set.of(), Set.of(), Set.of(),
                        List.of(), false, formats, Set.of(), memberShorts, Set.of(), approved, audiences, fancam, true));
        refreshCatalog(outcome);
    }

    private static LinkedHashSet<String> listedIds(List<String> ids) {
        return ids == null ? new LinkedHashSet<>() : new LinkedHashSet<>(ids);
    }

    /** 기동 때 한 번 저장한 뒤, 6시간마다 외부 계정과 해시태그 업로드를 다시 받는다. */
    @Scheduled(fixedDelayString = "${media.sync.hashtag-ms:21600000}", initialDelayString = "${media.sync.hashtag-initial-ms:21600000}")
    public void scheduledSearch() {
        runQuietly(this::syncSearch);
    }

    private Result searchAndMark() {
        if (searchedOnce.get()) return new Result(0, 0, 0, 0);
        Result result = syncSearch();
        searchedOnce.set(true);
        return result;
    }

    private void runQuietly(Supplier<Result> action) {
        if (!enabled) return;
        try {
            action.get();
        } catch (IllegalStateException ignored) {
        }
    }

    private Result sync(int officialPages, int externalPages, boolean discoverNotable) {
        if (!lock.tryLock()) {
            throw new IllegalStateException("유튜브 채널 동기화가 이미 진행 중입니다.");
        }
        try {
            if (!youtube.hasApiKey()) {
                throw new IllegalStateException("유튜브 API 키가 없습니다.");
            }
            List<String> officialIds = officialVideoIds(officialPages);
            Set<String> namuIds = externalPages > 0 ? new LinkedHashSet<>(namu.videoIds()) : Set.of();
            Set<String> namuExternalIds = externalPages > 0 ? new LinkedHashSet<>(namu.externalVideoIds()) : Set.of();
            Set<String> mvIds = mvPlaylistIds();
            Set<String> allowedIds = externalPages > 0 ? allowedChannelIds() : Set.of();
            Set<String> fallbackIds = externalPages > 0 && (namuIds.isEmpty() || namuExternalIds.isEmpty())
                    ? publisherVideoIds(allowedIds, externalPages) : Set.of();
            LinkedHashSet<String> allIds = new LinkedHashSet<>();
            allIds.addAll(officialIds);
            allIds.addAll(namuIds);
            allIds.addAll(namuExternalIds);
            allIds.addAll(mvIds);
            allIds.addAll(fallbackIds);
            if (externalPages > 0) allIds.addAll(officialHashtagSearchIds());
            Set<String> hashtagIds = externalPages > 0 ? hashtagSearchIds(Math.min(externalPages, 2)) : new LinkedHashSet<>();
            Map<String, ChannelAudience> audiences = new HashMap<>();
            if (externalPages > 0) hashtagIds.addAll(koreanAudienceHashtagIds(audiences));
            allIds.addAll(hashtagIds);
            Set<String> memberIds = discoverNotable || externalPages > 0 ? chaeyeonChannelVideoIds() : Set.of();
            Set<String> popularIds = discoverNotable ? popularVideoIds() : Set.of();
            allIds.addAll(memberIds);
            allIds.addAll(popularIds);
            Set<String> artistShorts = externalPages > 0 ? recentArtistShortIds() : Set.of();
            Set<String> memberShorts = memberIds.isEmpty() ? Set.of() : memberFormatIds(true);
            Set<String> memberRegular = memberIds.isEmpty() ? Set.of() : memberFormatIds(false);
            Set<String> candidateIds = new LinkedHashSet<>(allIds);
            candidateIds.addAll(artistShorts);
            List<YoutubeDataApiClient.ChannelVideo> videos = youtube.fetchChannelVideos(candidateIds).stream()
                    .filter(video -> video == null || allIds.contains(video.id())
                            || MediaShortsPolicy.hasGroupName(video.title(), video.description()))
                    .toList();
            loadAudiences(videos, audiences);
            List<YoutubeDataApiClient.ChannelVideo> eligible = videos.stream()
                    .filter(video -> passesAudience(video, audiences)).toList();
            Set<String> hashtagUploads = eligibleHashtagUploads(eligible, hashtagIds, allowedIds, audiences);
            Set<String> officialSet = new LinkedHashSet<>(officialIds);
            List<String> handles = splitCsv(externalHandles);
            UploadFormats formats = uploadFormats(eligible, officialSet, artistShorts, memberShorts, memberRegular, officialPages);
            Set<String> fancam = rememberFancamChannels(videos);
            Set<String> approvedShorts = approvedShorts(eligible, formats, officialSet, audiences, allowedIds, fancam);
            UpsertOutcome outcome = new TransactionTemplate(transactionManager).execute(status ->
                    upsert(candidateIds.size(), videos, officialSet, namuIds, namuExternalIds, mvIds,
                            fallbackIds, allowedIds, handles, externalPages > 0, formats, hashtagUploads,
                            memberIds, popularIds, approvedShorts, audiences, fancam, false));
            refreshCatalog(outcome);
            return outcome == null ? new Result(candidateIds.size(), 0, 0, 0) : outcome.result();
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
        Set<String> shortIds = formatPlaylistIds(true, maxPages);
        shortIds.addAll(artistShorts);
        shortIds.addAll(memberShorts);
        Set<String> regularIds = formatPlaylistIds(false, maxPages);
        regularIds.addAll(memberRegular);
        regularIds.removeAll(shortIds);
        for (YoutubeDataApiClient.ChannelVideo video : videos) {
            if (video == null || video.liveOrUpcoming() || shortIds.contains(video.id()) || regularIds.contains(video.id())
                    || officialIds.contains(video.id())
                    || shortsPolicy.officialChannel(video.channelId())) continue;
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
                .filter(id -> !audiences.containsKey(id))
                .distinct().toList();
        if (ids.isEmpty()) return;
        Map<String, ChannelAudience> fetched = youtube.fetchChannelAudiences(ids);
        ids.forEach(id -> audiences.put(id, fetched.get(id)));
    }

    private static boolean passesAudience(YoutubeDataApiClient.ChannelVideo video, Map<String, ChannelAudience> audiences) {
        return video != null && video.channelId() != null
                && MediaShortsPolicy.audienceDecision(audiences.get(video.channelId())) == MediaShortsPolicy.Decision.ACCEPTED;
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

    /** 채연·하연 채널의 쇼츠 목록과 롱폼 목록. 길이로 가리지 않는다. */
    private Set<String> memberFormatIds(boolean shorts) {
        Set<String> ids = new LinkedHashSet<>();
        for (String channel : List.of(MediaSubsection.CHAEYEON_CHANNEL, MediaSubsection.HAYEON_CHANNEL)) {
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

    private Set<String> hashtagSearchIds(int pages) {
        Set<String> ids = new LinkedHashSet<>();
        for (String query : MediaHashtags.tripleSHashtagQueries()) {
            ids.addAll(youtube.searchHashtagVideoIds(query, pages));
        }
        return ids;
    }

    /**
     * 이름·활동명마다 조회수 순으로 모은다.
     * 한 바퀴에 검색어를 한 페이지씩만 넘기고 총 요청 한도를 지킨다.
     */
    private Set<String> koreanAudienceHashtagIds(Map<String, ChannelAudience> audiences) {
        List<String> queries = MediaHashtags.koreanMemberHashtagSearchQueries();
        List<String> tokens = new ArrayList<>();
        int[] pages = new int[queries.size()];
        boolean[] active = new boolean[queries.size()];
        for (int i = 0; i < queries.size(); i++) {
            tokens.add(null);
            active[i] = true;
        }
        Set<String> ids = new LinkedHashSet<>();
        int budget = 80;
        while (budget > 0) {
            boolean progressed = false;
            for (int i = 0; i < queries.size() && budget > 0; i++) {
                if (!active[i]) continue;
                YoutubeDataApiClient.SearchPage found = youtube.searchVideoPage(queries.get(i), null, tokens.get(i), "viewCount");
                budget--;
                progressed = true;
                pages[i]++;
                if (found == null || found.videoIds() == null || found.videoIds().isEmpty()) {
                    active[i] = false;
                    continue;
                }
                List<YoutubeDataApiClient.ChannelVideo> videos = youtube.fetchChannelVideos(found.videoIds());
                List<YoutubeDataApiClient.ChannelVideo> ready = new ArrayList<>();
                if (videos != null) {
                    for (YoutubeDataApiClient.ChannelVideo video : videos) {
                        if (video == null || video.id() == null) continue;
                        boolean generalMedia = video.viewCount() != null && video.viewCount() >= MIN_EXTERNAL_VIEWS
                                && MediaHashtags.hasKoreanMemberHashtag(video.title(), video.description());
                        if (!generalMedia && !MediaShortsPolicy.hasGroupName(video.title(), video.description())) continue;
                        ids.add(video.id());
                        ready.add(video);
                    }
                }
                storeReadyHashtagVideos(ready, audiences);
                String next = found.nextPageToken();
                if (next == null || next.isBlank() || pages[i] >= 10) {
                    active[i] = false;
                } else {
                    tokens.set(i, next);
                }
            }
            if (!progressed) break;
        }
        return ids;
    }

    /** 검색 페이지에서 조건을 통과한 영상을 그 자리에서 저장하고 목록을 갱신한다. */
    private void storeReadyHashtagVideos(List<YoutubeDataApiClient.ChannelVideo> ready, Map<String, ChannelAudience> audiences) {
        if (ready == null || ready.isEmpty()) return;
        loadAudiences(ready, audiences);
        List<YoutubeDataApiClient.ChannelVideo> eligible = ready.stream()
                .filter(video -> !video.liveOrUpcoming() && passesAudience(video, audiences)).toList();
        UploadFormats formats = hashtagPageFormats(eligible);
        Set<String> fancam = rememberFancamChannels(eligible);
        Set<String> approvedShorts = approvedShorts(eligible, formats, Set.of(), audiences, allowedChannelIds(), fancam);
        List<YoutubeDataApiClient.ChannelVideo> accepted = new ArrayList<>();
        for (YoutubeDataApiClient.ChannelVideo video : eligible) {
            if (EXCLUDED_VIDEO_IDS.contains(video.id())) continue;
            if (formats.shorts().contains(video.id())) {
                if (approvedShorts.contains(video.id())) accepted.add(video);
                continue;
            }
            if (video.viewCount() != null && video.viewCount() >= MIN_EXTERNAL_VIEWS
                    && MediaHashtags.hasKoreanMemberHashtag(video.title(), video.description())
                    && qualifiedHashtagUpload(video, audiences.get(video.channelId()), Set.of())) {
                accepted.add(video);
            }
        }
        if (accepted.isEmpty()) return;
        Set<String> ids = accepted.stream().map(YoutubeDataApiClient.ChannelVideo::id)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        UpsertOutcome outcome = new TransactionTemplate(transactionManager).execute(status ->
                upsert(accepted.size(), accepted, Set.of(), Set.of(), Set.of(), Set.of(), Set.of(), Set.of(),
                        List.of(), false, formats, ids, Set.of(), Set.of(), approvedShorts, audiences, fancam, false));
        refreshCatalog(outcome);
    }

    private Set<String> approvedShorts(List<YoutubeDataApiClient.ChannelVideo> videos, UploadFormats formats,
                                       Set<String> official, Map<String, YoutubeDataApiClient.ChannelAudience> audiences,
                                       Set<String> allowedChannels, Set<String> fancamChannels) {
        var candidates = videos.stream().filter(video -> !video.liveOrUpcoming() && requiresShortsPolicy(video, formats)).toList();
        if (candidates.isEmpty()) return Set.of();
        return shortsPolicy.eligible(candidates, official,
                MediaHashtags.externalMemberTags(artistRepository.findAll()), audiences, allowedChannels, fancamChannels);
    }

    /** 이번 목록과 이미 기록된 채널 중 fancam·팬캠을 올린 채널을 모은다. */
    private Set<String> rememberFancamChannels(List<YoutubeDataApiClient.ChannelVideo> videos) {
        Set<String> blocked = new LinkedHashSet<>();
        for (MediaFancamChannel known : fancamChannels.findAll()) {
            if (known.getChannelId() != null) blocked.add(known.getChannelId());
        }
        List<MediaFancamChannel> fresh = new ArrayList<>();
        if (videos != null) {
            for (YoutubeDataApiClient.ChannelVideo video : videos) {
                if (video == null || video.channelId() == null || video.channelId().isBlank()
                        || shortsPolicy.officialChannel(video.channelId())) continue;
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
        else if (outcome.result().updated() > 0) catalogCache.refreshAllInBackground();
    }

    private UploadFormats hashtagPageFormats(List<YoutubeDataApiClient.ChannelVideo> videos) {
        Set<String> shorts = new LinkedHashSet<>();
        Set<String> regular = new LinkedHashSet<>();
        for (YoutubeDataApiClient.ChannelVideo video : videos) {
            detectUploadFormat(video, shorts, regular);
        }
        return new UploadFormats(shorts, regular);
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
            if (id != null && !id.isBlank()) ids.add(id.trim());
        }
        return ids;
    }

    /** 채연 채널 업로드는 속탭에 없는 영상까지 넣는다. 하연은 이미 있는 행만 옮긴다. */
    private Set<String> chaeyeonChannelVideoIds() {
        Set<String> videoIds = new LinkedHashSet<>();
        String playlist = youtube.resolveUploadsPlaylist(null, MediaSubsection.CHAEYEON_CHANNEL);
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

    private record UpsertOutcome(Result result, boolean listingChanged) {}

    private UpsertOutcome upsert(
            int scanned,
            List<YoutubeDataApiClient.ChannelVideo> videos,
            Set<String> officialIds,
            Set<String> namuIds,
            Set<String> namuExternalIds,
            Set<String> mvIds,
            Set<String> fallbackIds,
            Set<String> allowedIds,
            List<String> handles,
            boolean dropUnrelated,
            UploadFormats formats,
            Set<String> hashtagUploads,
            Set<String> memberIds,
            Set<String> popularIds,
            Set<String> approvedShorts,
            Map<String, ChannelAudience> audiences,
            Set<String> fancamChannels,
            boolean insertOnly
    ) {
        Map<String, Media> existing = (insertOnly
                ? mediaRepository.findByYoutubeIdIn(videos.stream()
                        .filter(video -> video != null && video.id() != null)
                        .map(YoutubeDataApiClient.ChannelVideo::id).toList())
                : mediaRepository.findAllWithArtists()).stream()
                .filter(media -> media.getYoutubeId() != null)
                .collect(Collectors.toMap(
                        media -> media.getYoutubeId().toLowerCase(Locale.ROOT),
                        Function.identity(),
                        (left, right) -> left));
        List<Artist> artists = artistRepository.findAll();
        List<String> memberNames = memberNames(artists);
        Set<String> externalMemberTags = MediaHashtags.externalMemberTags(artists);
        Set<String> removedIds = removals.findRemovedYoutubeIds();
        int inserted = 0;
        int updated = 0;
        int skipped = 0;
        boolean listingChanged = false;
        List<Media> batch = new ArrayList<>();
        for (YoutubeDataApiClient.ChannelVideo video : videos) {
            if (video == null || video.id() == null || EXCLUDED_VIDEO_IDS.contains(video.id())
                    || removedIds.contains(video.id().toLowerCase(Locale.ROOT))) {
                skipped++;
                continue;
            }
            if (video.liveOrUpcoming() || !passesAudience(video, audiences)) {
                skipped++;
                continue;
            }
            boolean platformShort = formats.shorts().contains(video.id());
            boolean official = officialIds.contains(video.id()) || shortsPolicy.officialChannel(video.channelId());
            if (!official && shortsPolicy.admit(video, requiresShortsPolicy(video, formats), officialIds,
                    externalMemberTags, allowedIds, fancamChannels) != MediaShortsPolicy.Decision.ACCEPTED) {
                skipped++;
                continue;
            }
            boolean fromHashtag = !official && hashtagUploads.contains(video.id());
            if (requiresShortsPolicy(video, formats) && !approvedShorts.contains(video.id())) {
                skipped++;
                continue;
            }
            if (!platformShort && !official && !fromHashtag && (MediaHashtags.reviewedFanChannel(video.channelId())
                    || MediaHashtags.looksFanUpload(video.title(), video.description(), video.channelTitle(), null))) {
                skipped++;
                continue;
            }
            boolean collaborationShort = platformShort && !official && video.channelId() != null
                    && MediaHashtags.officialCollaborationChannels().contains(video.channelId());
            boolean fromNamu = containsId(namuIds, video.id());
            boolean fromNamuExternal = containsId(namuExternalIds, video.id());
            boolean isBroadcast = MediaTabClassifier.isMusicShow(video.title()) || MediaTabClassifier.isFancam(video.title());
            boolean missingNamuVideos = isBroadcast ? namuIds.isEmpty() : namuExternalIds.isEmpty();
            boolean fromFallback = missingNamuVideos && containsId(fallbackIds, video.id())
                    && isVerifiedPublisherVideo(video, allowedIds);
            boolean otherOfficialShorts = MediaHashtags.otherArtistOfficialShorts(
                    video.title(), video.description(), video.channelTitle(), memberNames);
            boolean memberChannel = !memberIds.isEmpty() && MediaSubsection.isMemberChannel(video.channelId());
            boolean popular = containsId(popularIds, video.id());
            boolean unofficial = !official && !otherOfficialShorts && !fromNamuExternal
                    && dropUnofficial(video, allowedIds, handles, memberNames);
            if (!platformShort && !official && !memberChannel && !popular && !fromHashtag && !otherOfficialShorts && !fromNamuExternal
                    && ((!fromNamu && !fromFallback) || unofficial)) {
                skipped++;
                continue;
            }
            boolean musicShow = !official && MediaTabClassifier.isMusicShow(video.title())
                    && !MediaTabClassifier.isFancam(video.title());
            MediaKeywordPlacement.Destination keyword = keywordDestination(video, official, platformShort);
            String targetTab = keyword != null
                    ? (keyword.tab() == null ? MediaNavService.POOL : keyword.tab())
                    : MediaTabClassifier.tabFor(video.title(), video.duration(), official, musicShow,
                    containsId(mvIds, video.id()), fromNamuExternal, platformShort);
            String external = MediaTab.EXTERNAL.getKey();
            if (keyword == null && (memberChannel || fromHashtag) && !platformShort) targetTab = external;
            boolean qualifiesExternal = !external.equals(targetTab)
                    || MediaHashtags.qualifiesExternal(video.title(), video.description(), externalMemberTags);
            Media current = existing.get(video.id().toLowerCase(Locale.ROOT));
            if (current != null) {
                if (insertOnly) {
                    skipped++;
                    continue;
                }
                if (!memberChannel && fromHashtag && !platformShort) {
                    skipped++;
                    continue;
                }
                boolean changed = fillExisting(current, video, artists, official);
                if (!current.isAdminClassified() && memberChannel && platformShort) {
                    if (assignMemberShort(current)) changed = true;
                } else if (!current.isAdminClassified() && memberChannel
                        && (qualifiesExternal || external.equals(current.getTab()))) {
                    boolean wasShort = MediaTab.SHORTS.getKey().equals(current.getTab());
                    boolean confirmedRegular = formats.regular().contains(video.id());
                    if (!(wasShort && !confirmedRegular) && assignMemberChannel(current, video)) changed = true;
                } else if (!current.isAdminClassified() && qualifiesExternal) {
                    boolean wasShort = MediaTab.SHORTS.getKey().equals(current.getTab());
                    boolean confirmedRegular = wasShort && !platformShort && formats.regular().contains(video.id());
                    if (!MediaNavService.POOL.equals(current.getTab())
                            && ((!wasShort && platformShort) || (!current.isCuratedTab() && confirmedRegular))) {
                        current.setTab(placeTab(targetTab));
                        changed = true;
                    }
                }
                if (collaborationShort && !current.isCuratedTab()) {
                    current.setCuratedTab(true);
                    changed = true;
                }
                listingChanged |= changed;
                if (syncViewCount(current, video) || changed) updated++;
                else skipped++;
                continue;
            }
            if (!official && !qualifiesExternal) {
                skipped++;
                continue;
            }
            Media created = newMedia(video, artists, official, placeTab(targetTab));
            if (keyword != null) {
                created.setSubsection(MediaNavService.POOL.equals(created.getTab()) ? null : keyword.storedSubsection());
            } else {
                if (memberChannel && platformShort) assignMemberShort(created);
                else if (memberChannel) assignMemberChannel(created, video);
                assignAutomaticSubsection(created);
            }
            if (fromHashtag || collaborationShort) {
                created.setCuratedTab(true);
                Set<Artist> tagged = resolveTaggedMembers(video, artists);
                if (!tagged.isEmpty()) created.setArtists(tagged);
            }
            batch.add(created);
            existing.put(video.id().toLowerCase(Locale.ROOT), created);
            inserted++;
            if (batch.size() >= SAVE_BATCH) {
                mediaRepository.saveAll(batch);
                batch.clear();
            }
        }
        if (!batch.isEmpty()) mediaRepository.saveAll(batch);
        int deleted = 0;
        if (dropUnrelated) {
            deleted = removeUnknownSources(existing, videos, namuIds, namuExternalIds, allowedIds, handles, memberNames, hashtagUploads);
        }
        return new UpsertOutcome(new Result(scanned, inserted, updated, skipped),
                listingChanged || inserted > 0 || deleted > 0);
    }

    private static Set<Artist> resolveTaggedMembers(YoutubeDataApiClient.ChannelVideo video, List<Artist> artists) {
        List<String> names = MediaHashtags.taggedTripleSMembers(video.title(), video.description());
        return artists.stream().filter(artist -> names.contains(artist.getName()))
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static boolean isVerifiedPublisherVideo(YoutubeDataApiClient.ChannelVideo video, Set<String> allowedIds) {
        return video.channelId() != null && allowedIds.contains(video.channelId())
                && MediaHashtags.mentionsGroupOutsideTags(video.title());
    }

    private boolean dropUnofficial(
            YoutubeDataApiClient.ChannelVideo video,
            Set<String> allowedIds,
            List<String> handles,
            List<String> memberNames
    ) {
        if (MediaHashtags.looksFanMade(video.title(), video.description())) return true;
        if (MediaHashtags.otherArtistOfficialShorts(
                video.title(), video.description(), video.channelTitle(), memberNames)) {
            return false;
        }
        if (MediaHashtags.taggedOtherKpopAct(video.title(), video.description(), memberNames)) return true;
        if (MediaHashtags.unknownUploader(
                video.channelId(), video.channelTitle(), allowedIds, handles)) {
            return true;
        }
        return MediaHashtags.overlapsOtherKpopAct(video.title(), video.description());
    }

    private boolean keepExternal(
            YoutubeDataApiClient.ChannelVideo video,
            Set<String> allowedIds,
            List<String> handles
    ) {
        return MediaHashtags.keepKnownSource(
                video.title(), video.description(), video.channelId(), video.channelTitle(),
                allowedIds, handles);
    }

    private int removeUnknownSources(
            Map<String, Media> existing,
            List<YoutubeDataApiClient.ChannelVideo> alreadyFetched,
            Set<String> namuIds,
            Set<String> namuExternalIds,
            Set<String> allowedIds,
            List<String> handles,
            List<String> memberNames,
            Set<String> hashtagUploads
    ) {
        List<Media> candidates = existing.values().stream()
                .filter(media -> media.getYoutubeId() != null && !blank(media.getYoutubeId()))
                .filter(media -> !media.isAdminClassified() && !MediaTab.EXTERNAL.getKey().equals(media.getTab())
                        && !MediaTab.SHORTS.getKey().equals(media.getTab()))
                .filter(media -> !media.isCuratedTab() && blank(media.getDescription()))
                .toList();
        if (candidates.isEmpty()) return 0;
        Map<String, YoutubeDataApiClient.ChannelVideo> live = new java.util.LinkedHashMap<>();
        if (alreadyFetched != null) {
            for (YoutubeDataApiClient.ChannelVideo video : alreadyFetched) {
                if (video != null && video.id() != null) live.put(video.id().toLowerCase(Locale.ROOT), video);
            }
        }
        List<String> missing = new ArrayList<>();
        for (Media media : candidates) {
            String key = media.getYoutubeId().toLowerCase(Locale.ROOT);
            if (!live.containsKey(key)) missing.add(media.getYoutubeId());
        }
        if (!missing.isEmpty()) {
            for (YoutubeDataApiClient.ChannelVideo video : youtube.fetchChannelVideos(missing)) {
                if (video != null && video.id() != null) live.put(video.id().toLowerCase(Locale.ROOT), video);
            }
        }
        List<Media> drop = new ArrayList<>();
        for (Media media : candidates) {
            YoutubeDataApiClient.ChannelVideo video = live.get(media.getYoutubeId().toLowerCase(Locale.ROOT));
            if (video == null) continue;
            boolean storedOfficial = !blank(media.getChannelId()) && media.getChannelId().equalsIgnoreCase(channelId);
            boolean liveOfficial = shortsPolicy.officialChannel(video.channelId())
                    || MediaTabClassifier.isOfficialChannel(video.channelId(), video.channelTitle(), channelId);
            if (storedOfficial || liveOfficial) continue;
            if (MediaHashtags.reviewedFanChannel(video.channelId())
                    || MediaHashtags.looksFanUpload(video.title(), video.description(), video.channelTitle(), null)) {
                drop.add(media);
                continue;
            }
            if (media.isCuratedTab() || !blank(media.getDescription()) || hashtagUploads.contains(video.id())) continue;
            if (MediaHashtags.hasPublisherEvidence(video.channelId(), null, video.description())
                    && MediaHashtags.hasTripleSDiscoveryTag(video.title(), video.description(), video.channelTitle(), null)) {
                continue;
            }
            if (MediaHashtags.otherArtistOfficialShorts(
                    video.title(), video.description(), video.channelTitle(), memberNames)) {
                continue;
            }
            boolean fromNamuExternal = containsId(namuExternalIds, video.id());
            if (fromNamuExternal && !MediaHashtags.looksFanMade(video.title(), video.description())) continue;
            if (MediaSubsection.isMemberChannel(video.channelId())
                    || MediaSubsection.keepNotable(video.title(), video.description(), media.getViewCount(), video.viewCount())) {
                continue;
            }
            if (dropUnofficial(video, allowedIds, handles, memberNames)) {
                drop.add(media);
                continue;
            }
            if (containsId(namuIds, video.id())) continue;
            if (keepExternal(video, allowedIds, handles)) continue;
            if (namuIds == null || namuIds.isEmpty()) continue;
            drop.add(media);
        }
        if (!drop.isEmpty()) mediaRepository.deleteAll(drop);
        return drop.size();
    }

    private boolean fillExisting(Media media, YoutubeDataApiClient.ChannelVideo video, List<Artist> artists, boolean official) {
        boolean changed = false;
        if (blank(media.getChannelId()) && !blank(storedChannelId(video, official))) {
            media.setChannelId(storedChannelId(video, official));
            changed = true;
        }
        if (blank(media.getMediaTitle()) && !blank(video.title())) {
            media.setMediaTitle(clipTitle(video.title()));
            changed = true;
        }
        if (missingDuration(media.getMediaDur()) && !blank(video.duration())) {
            media.setMediaDur(video.duration());
            changed = true;
        }
        if (media.getPublishedOn() == null) {
            LocalDate published = parseDate(video.publishedOn());
            if (published != null) {
                media.setPublishedOn(published);
                changed = true;
            }
        }
        if ((media.getArtists() == null || media.getArtists().isEmpty())) {
            Set<Artist> matched = matchArtists(video.title(), artists);
            if (!matched.isEmpty()) {
                media.setArtists(matched);
                changed = true;
            }
        }
        if (assignAutomaticSubsection(media)) changed = true;
        return changed;
    }

    private static boolean syncViewCount(Media media, YoutubeDataApiClient.ChannelVideo video) {
        if (video.viewCount() == null || video.viewCount().equals(media.getViewCount())) return false;
        media.setViewCount(video.viewCount());
        return true;
    }

    private Media newMedia(
            YoutubeDataApiClient.ChannelVideo video,
            List<Artist> artists,
            boolean official,
            String tab
    ) {
        LocalDate published = parseDate(video.publishedOn());
        String title = clipTitle(video.title());
        if (title.isBlank()) title = "제목 없음";
        Media media = Media.builder()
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
        media.setArtists(matchArtists(video.title(), artists));
        return media;
    }

    private MediaKeywordPlacement.Destination keywordDestination(
            YoutubeDataApiClient.ChannelVideo video, boolean official, boolean platformShort) {
        if (mediaNav == null || video == null || !mediaNav.state().ready()) return null;
        List<MediaKeywordPlacement.Tab> view = new ArrayList<>();
        for (MediaNavService.TabDef tab : mediaNav.state().tabs()) {
            List<MediaKeywordPlacement.Sub> subs = new ArrayList<>();
            for (MediaNavService.SubDef sub : tab.subsections()) {
                subs.add(new MediaKeywordPlacement.Sub(sub.key(), sub.label()));
            }
            view.add(new MediaKeywordPlacement.Tab(tab.key(), tab.label(), subs));
        }
        MediaKeywordPlacement.Destination dest = MediaKeywordPlacement.place(new MediaKeywordPlacement.Facts(
                video.title(), video.channelId(), official, platformShort, parseDate(video.publishedOn())), view);
        if (dest.newSubsectionLabel() != null && dest.tab() != null) {
            String created = mediaNav.ensureSubsectionLabel(dest.tab(), dest.newSubsectionLabel());
            return MediaKeywordPlacement.Destination.of(dest.tab(), created);
        }
        return dest;
    }

    /** 속탭이 비어 있으면 그 탭의 분류 규칙을 저장한다. 전체로 둔 영상은 그대로 둔다. */
    private boolean assignAutomaticSubsection(Media media) {
        if (media == null || media.isAdminClassified() || media.getSubsection() != null
                || MediaNavService.POOL.equals(media.getTab())) return false;
        String key = MediaSubsection.automaticKey(
                media.getTab(), media.getMediaTitle(), media.getChannelId(), media.getPublishedOn());
        if (key == null) return false;
        if (mediaNav != null && mediaNav.state().ready()) {
            key = mediaNav.storedSubsection(media.getTab(), key);
        }
        if (key == null) return false;
        media.setSubsection(key);
        return true;
    }

    private boolean assignMemberShort(Media media) {
        if (MediaNavService.POOL.equals(media.getTab())) return false;
        boolean changed = false;
        if (!MediaTab.SHORTS.getKey().equals(media.getTab())) {
            media.setTab(MediaTab.SHORTS.getKey());
            changed = true;
        }
        if ("chaeyeon".equals(media.getSubsection()) || "hayeon".equals(media.getSubsection())) {
            media.setSubsection(null);
            changed = true;
        }
        return keepVisibleTab(media) || changed;
    }

    private boolean assignMemberChannel(Media media, YoutubeDataApiClient.ChannelVideo video) {
        if (MediaNavService.POOL.equals(media.getTab())) return false;
        String subsection = MediaSubsection.memberKey(video == null ? null : video.channelId());
        if (subsection == null) return false;
        boolean changed = false;
        if (!MediaTab.EXTERNAL.getKey().equals(media.getTab())) {
            media.setTab(MediaTab.EXTERNAL.getKey());
            changed = true;
        }
        if (mediaNav != null && mediaNav.state().ready()) {
            subsection = mediaNav.storedSubsection(MediaTab.EXTERNAL.getKey(), subsection);
        }
        if ("".equals(media.getSubsection())) {
            return keepVisibleTab(media) || changed;
        }
        if (subsection == null) {
            if (media.getSubsection() != null) {
                media.setSubsection(null);
                changed = true;
            }
        } else if (!subsection.equals(media.getSubsection())) {
            media.setSubsection(subsection);
            changed = true;
        }
        return keepVisibleTab(media) || changed;
    }

    private String placeTab(String classified) {
        return mediaNav == null || classified == null ? classified : mediaNav.place(classified);
    }

    /** 지운 탭으로 다시 넣지 않는다. */
    private boolean keepVisibleTab(Media media) {
        if (mediaNav == null || media == null || MediaNavService.POOL.equals(media.getTab())) return false;
        String placed = mediaNav.place(media.getTab());
        if (placed.equals(media.getTab())) return false;
        media.setTab(placed);
        media.setSubsection(null);
        return true;
    }

    private String storedChannelId(YoutubeDataApiClient.ChannelVideo video, boolean official) {
        if (video != null && !blank(video.channelId())) return video.channelId().trim();
        return official ? channelId : "";
    }

    static List<String> memberNames(List<Artist> artists) {
        List<String> names = new ArrayList<>();
        if (artists == null) return names;
        for (Artist artist : artists) {
            if (artist == null) continue;
            if (artist.getName() != null && !artist.getName().isBlank()) names.add(artist.getName().trim());
            if (artist.getEngName() != null && !artist.getEngName().isBlank()) names.add(artist.getEngName().trim());
        }
        return names;
    }

    static Set<Artist> matchArtists(String title, List<Artist> artists) {
        Set<Artist> matched = new LinkedHashSet<>();
        if (title == null || title.isBlank() || artists == null || artists.isEmpty()) return matched;
        String folded = title.toLowerCase(Locale.ROOT);
        for (Artist artist : artists) {
            if (containsName(folded, artist.getName()) || containsName(folded, artist.getEngName())) {
                matched.add(artist);
            }
        }
        return matched;
    }

    private static boolean containsName(String foldedTitle, String name) {
        if (name == null) return false;
        String needle = name.trim().toLowerCase(Locale.ROOT);
        if (needle.length() < 2) return false;
        if (foldedTitle.contains(needle)) return true;
        String compact = needle.replace(" ", "");
        return compact.length() >= 2 && !compact.equals(needle) && foldedTitle.contains(compact);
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

    private static boolean missingDuration(String duration) {
        if (duration == null || duration.isBlank()) return true;
        return "03:00".equals(duration) || "3:00".equals(duration);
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
