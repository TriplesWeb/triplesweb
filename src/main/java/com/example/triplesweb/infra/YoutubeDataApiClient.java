package com.example.triplesweb.infra;

import com.example.triplesweb.media.ShortsFrame;
import com.example.triplesweb.repository.YoutubeQuotaStateRepository.Counts;
import com.example.triplesweb.util.ISODuration;
import com.example.triplesweb.util.YoutubeIdExtractor;
import lombok.Data;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * YouTube Data API v3로 동영상 snippet·재생시간·조회수와 채널 업로드 목록을 조회한다(외부 API, DB 미사용).
 */
@Slf4j
@Component
public class YoutubeDataApiClient {
    private static final String VIDEOS = "https://www.googleapis.com/youtube/v3/videos";
    private static final String CHANNELS = "https://www.googleapis.com/youtube/v3/channels";
    private static final String PLAYLIST_ITEMS = "https://www.googleapis.com/youtube/v3/playlistItems";
    private static final String SEARCH = "https://www.googleapis.com/youtube/v3/search";
    private static final int PAGE_SIZE = 50;
    private static final int MAX_PLAYLIST_PAGES = 500;
    private static final int MAX_SEARCH_PAGES = 10;
    private static final Duration SEARCH_PAUSE = Duration.ofMinutes(30);
    static final ZoneId PACIFIC = ZoneId.of("America/Los_Angeles");
    private static final Duration QUOTA_RESUME_DELAY = Duration.ofMinutes(2);

    private final RestTemplate rest;
    private final RestTemplate syncRest;
    private final Map<String, String> cachedUploadsPlaylists = new ConcurrentHashMap<>();
    private final Map<String, String> cachedChannelIds = new ConcurrentHashMap<>();
    private final YoutubeChannelFeeds channelFeeds = new YoutubeChannelFeeds();
    private final AtomicBoolean quotaPauseLogged = new AtomicBoolean(false);
    private Clock clock = Clock.systemUTC();
    private YoutubeQuotaBudget quotaBudget;
    private YoutubeQuotaLedger quotaLedger = new YoutubeQuotaLedger(clock, null);
    private volatile Instant searchRetryAt = Instant.EPOCH;

    @Value("${youtube.api.key:}")
    private String apiKey;

    public YoutubeDataApiClient() {
        this.rest = restTemplate(2_000, 3_000);
        this.syncRest = restTemplate(10_000, 30_000);
    }

    YoutubeDataApiClient(RestTemplate rest) {
        this.rest = rest;
        this.syncRest = rest;
    }

    @Autowired
    void configureQuota(Clock clock, YoutubeQuotaBudget quotaBudget, YoutubeQuotaLedger quotaLedger) {
        this.clock = clock;
        this.quotaBudget = quotaBudget;
        this.quotaLedger = quotaLedger;
    }

    public boolean hasApiKey() {
        return !apiKey().isEmpty();
    }

    public Map<String, List<String>> latestChannelFeeds(Set<String> channels) {
        return channelFeeds.latest(channels);
    }

    public boolean dataQuotaPaused() {
        Instant until = quotaLedger.pausedUntil();
        boolean paused = until != null && clock.instant().isBefore(until);
        if (!paused && !clock.instant().isBefore(searchRetryAt)) quotaPauseLogged.set(false);
        return paused;
    }

    public boolean searchQuotaPaused() {
        return dataQuotaPaused() || clock.instant().isBefore(searchRetryAt);
    }

    public Instant quotaPausedUntil() {
        Instant dataRetryAt = quotaLedger.pausedUntil();
        Instant until = dataRetryAt != null && dataRetryAt.isAfter(searchRetryAt) ? dataRetryAt : searchRetryAt;
        return until.isAfter(clock.instant()) ? until : null;
    }

    public long estimatedQuotaUnitsToday() {
        return quotaCounts().units();
    }

    public Map<String, Long> estimatedQuotaByEndpoint() {
        Counts counts = quotaCounts();
        Map<String, Long> endpoints = new LinkedHashMap<>();
        if (counts.search() != 0) endpoints.put("search.list", counts.search());
        if (counts.videos() != 0) endpoints.put("videos.list", counts.videos());
        if (counts.channels() != 0) endpoints.put("channels.list", counts.channels());
        if (counts.playlistItems() != 0) endpoints.put("playlistItems.list", counts.playlistItems());
        if (counts.other() != 0) endpoints.put("unknown", counts.other());
        return Map.copyOf(endpoints);
    }

    public long liveViewUnitsToday() {
        return quotaCounts().liveViews();
    }

    private Counts quotaCounts() {
        return quotaLedger.counts(YoutubeQuotaLedger.day(clock.instant()));
    }

    public long quotaDailyBudget() {
        return quotaBudget == null ? 8500 : quotaBudget.dailyBudget();
    }

    public YoutubeQuotaBudget.State quotaGovernorState() {
        LocalDate day = YoutubeQuotaLedger.day(clock.instant());
        return quotaBudget == null ? YoutubeQuotaBudget.State.OK
                : quotaBudget.state(day, quotaLedger.counts(day).units(), dataQuotaPaused(), quotaLedger.restored(day));
    }

    public synchronized boolean searchAllowed() {
        return !searchQuotaPaused() && allow(YoutubeQuotaBudget.Work.SEARCH, 100);
    }

    public synchronized boolean liveViewAllowed() {
        return allow(YoutubeQuotaBudget.Work.LIVE_VIEW, 1);
    }

    public synchronized boolean viewRefreshAllowed() {
        return allow(YoutubeQuotaBudget.Work.REFRESH, 1);
    }

    static Instant nextPacificMidnight(Instant now) {
        return now.atZone(PACIFIC).toLocalDate().plusDays(1).atStartOfDay(PACIFIC).toInstant();
    }

    static Instant quotaResumeAt(Instant now, Instant retryAfter) {
        Instant resume = nextPacificMidnight(now).plus(QUOTA_RESUME_DELAY);
        if (retryAfter != null && retryAfter.isAfter(resume)) return retryAfter;
        return resume;
    }

    /** 환경 변수에 붙은 공백·개행은 URI 쿼리에서 허용되지 않는다. */
    private String apiKey() {
        return apiKey == null ? "" : apiKey.strip();
    }

    /**
     * 조회수와 함께, 비어 있는 공개일·길이를 채울 수 있도록 snippet·contentDetails를 같은 요청에서 읽는다.
     * 한 요청에 최대 50개이며, 키가 없거나 호출이 실패하면 빈 맵을 반환한다.
     */
    public Map<String, LiveVideo> fetchLive(Collection<String> videoIds) {
        return fetchLive(videoIds, YoutubeQuotaBudget.Work.DISCOVERY);
    }

    public Map<String, LiveVideo> fetchLive(Collection<String> videoIds, YoutubeQuotaBudget.Work work) {
        Map<String, LiveVideo> live = new LinkedHashMap<>();
        for (ChannelVideo video : fetchChannelVideos(videoIds, rest, false, work)) {
            live.put(video.id(), new LiveVideo(video.viewCount(), video.publishedOn(), video.duration()));
        }
        return live;
    }

    /**
     * 영상 ID의 현재 조회수를 가져온다. 한 요청에 최대 50개이며, 키가 없거나 호출이 실패하면 빈 맵을 반환한다.
     */
    public Map<String, Long> fetchViewCounts(Collection<String> videoIds) {
        Map<String, Long> counts = new LinkedHashMap<>();
        fetchLive(videoIds, YoutubeQuotaBudget.Work.REFRESH).forEach((id, video) -> {
            if (video.viewCount() != null) counts.put(id, video.viewCount());
        });
        return counts;
    }

    /**
     * 핸들로 업로드 플레이리스트를 찾고, 실패하면 채널 ID로 다시 찾는다. 성공한 ID는 프로세스 동안 재사용한다.
     */
    public String resolveUploadsPlaylist(String handle, String channelId) {
        if (!hasApiKey()) return null;
        String key = (handle == null ? "" : handle.trim()) + "|" + (channelId == null ? "" : channelId.trim());
        return cachedUploadsPlaylists.computeIfAbsent(key, ignored -> {
            String playlist = fetchUploadsByHandle(handle);
            if (playlist == null || playlist.isBlank()) playlist = fetchUploadsByChannelId(channelId);
            return playlist == null || playlist.isBlank() ? null : playlist;
        });
    }

    /**
     * 업로드 플레이리스트의 video ID. {@code maxPages}가 1 이상이면 그 페이지만, 아니면 채널 전체를 읽는다.
     * 첫 페이지 요청이 실패하면 null.
     */
    public List<String> listUploadedVideoIds(String playlistId, int maxPages) {
        return listUploadedVideoIds(playlistId, maxPages, PAGE_SIZE);
    }

    public List<String> listUploadedVideoIds(String playlistId, int maxPages, int pageSize) {
        if (!hasApiKey() || playlistId == null || playlistId.isBlank()) return null;
        List<String> ids = new ArrayList<>();
        String pageToken = null;
        int pages = 0;
        int limit = maxPages > 0 ? Math.min(maxPages, MAX_PLAYLIST_PAGES) : MAX_PLAYLIST_PAGES;
        do {
            PlaylistItemsResponse response = requestPlaylistItems(playlistId, pageToken, pageSize);
            if (response == null) return pages == 0 ? null : ids;
            pages++;
            if (response.getItems() != null) {
                for (PlaylistItemsResponse.Item item : response.getItems()) {
                    if (item == null || item.getContentDetails() == null) continue;
                    String videoId = item.getContentDetails().getVideoId();
                    if (videoId != null && videoId.matches("^[a-zA-Z0-9_-]{11}$")) ids.add(videoId);
                }
            }
            pageToken = response.getNextPageToken();
            if (pageToken == null || pageToken.isBlank()) break;
        } while (pages < limit);
        return ids;
    }

    /**
     * 핸들(@name) 또는 채널 ID(UC…)를 채널 ID로 바꾼다. 성공한 값은 프로세스 동안 재사용한다.
     */
    public String resolveChannelId(String handleOrId) {
        if (!hasApiKey() || handleOrId == null || handleOrId.isBlank()) return null;
        String trimmed = handleOrId.trim();
        if (trimmed.matches("^UC[a-zA-Z0-9_-]{22}$")) return trimmed;
        String handle = normalizeHandle(trimmed);
        if (handle.isEmpty()) return null;
        String cached = cachedChannelIds.get(handle.toLowerCase(Locale.ROOT));
        if (cached != null && !cached.isBlank()) return cached;
        URI uri = UriComponentsBuilder.fromUriString(CHANNELS)
                .queryParam("part", "id")
                .queryParam("forHandle", handle)
                .queryParam("key", apiKey())
                .encode()
                .build()
                .toUri();
        ChannelsResponse response = get(syncRest, uri, ChannelsResponse.class);
        if (response == null || response.getItems() == null || response.getItems().length == 0) return null;
        ChannelsResponse.Item item = response.getItems()[0];
        if (item == null || item.getId() == null || item.getId().isBlank()) return null;
        String id = item.getId().trim();
        cachedChannelIds.put(handle.toLowerCase(Locale.ROOT), id);
        return id;
    }

    /**
     * 검색 API로 영상 ID를 모은다. {@code channelId}가 있으면 그 채널 안에서만 찾는다.
     * {@code maxPages}가 1 이상이면 그 페이지만, 아니면 한 페이지만 읽는다.
     */
    public List<String> searchVideoIds(String query, String channelId, int maxPages) {
        return searchVideoIds(query, channelId, maxPages, "date");
    }

    public List<String> searchHashtagVideoIds(String query, int maxPages) {
        return searchVideoIds(query, null, maxPages, maxPages > 1 ? "viewCount" : "date");
    }

    /** 검색 한 페이지. {@code order}는 date 또는 viewCount. */
    public SearchPage searchVideoPage(String query, String channelId, String pageToken, String order) {
        if (!hasApiKey() || query == null || query.isBlank()) return null;
        String sort = order == null || order.isBlank() ? "date" : order.trim();
        SearchResponse response = requestSearch(query, channelId, pageToken, sort);
        if (response == null) return null;
        List<String> ids = new ArrayList<>();
        if (response.getItems() != null) {
            for (SearchResponse.Item item : response.getItems()) {
                if (item == null || item.getId() == null) continue;
                String videoId = item.getId().getVideoId();
                if (videoId != null && videoId.matches("^[a-zA-Z0-9_-]{11}$")) ids.add(videoId);
            }
        }
        String next = response.getNextPageToken();
        return new SearchPage(ids, next == null ? "" : next);
    }

    public record SearchPage(List<String> videoIds, String nextPageToken) {}

    private List<String> searchVideoIds(String query, String channelId, int maxPages, String order) {
        if (!hasApiKey() || query == null || query.isBlank()) return List.of();
        List<String> ids = new ArrayList<>();
        String pageToken = null;
        int pages = 0;
        int limit = maxPages > 0 ? Math.min(maxPages, MAX_SEARCH_PAGES) : 1;
        do {
            SearchResponse response = requestSearch(query, channelId, pageToken, order);
            if (response == null) return pages == 0 ? List.of() : ids;
            pages++;
            if (response.getItems() != null) {
                for (SearchResponse.Item item : response.getItems()) {
                    if (item == null || item.getId() == null) continue;
                    String videoId = item.getId().getVideoId();
                    if (videoId != null && videoId.matches("^[a-zA-Z0-9_-]{11}$")) ids.add(videoId);
                }
            }
            pageToken = response.getNextPageToken();
            if (pageToken == null || pageToken.isBlank()) break;
        } while (pages < limit);
        return ids;
    }

    public record ChannelAudience(long subscribers, String description, boolean subscriberCountKnown) {
        public ChannelAudience(long subscribers, String description) {
            this(subscribers, description, true);
        }
    }

    public Map<String, ChannelAudience> fetchChannelAudiences(Collection<String> channelIds) {
        if (!hasApiKey() || channelIds == null || channelIds.isEmpty()) return Map.of();
        List<String> ids = channelIds.stream().filter(id -> id != null && id.matches("UC[a-zA-Z0-9_-]{22}"))
                .distinct().toList();
        Map<String, ChannelAudience> results = new LinkedHashMap<>();
        for (int offset = 0; offset < ids.size(); offset += PAGE_SIZE) {
            URI uri = UriComponentsBuilder.fromUriString(CHANNELS)
                    .queryParam("part", "snippet,statistics")
                    .queryParam("id", String.join(",", ids.subList(offset, Math.min(offset + PAGE_SIZE, ids.size()))))
                    .queryParam("key", apiKey()).encode().build().toUri();
            ChannelsResponse response = get(syncRest, uri, ChannelsResponse.class);
            if (response == null || response.getItems() == null) continue;
            for (ChannelsResponse.Item item : response.getItems()) {
                if (item == null || item.getId() == null || item.getStatistics() == null) continue;
                ChannelStatistics stats = item.getStatistics();
                boolean subscriberCountKnown = !stats.isHiddenSubscriberCount() && stats.getSubscriberCount() != null;
                long subscribers = subscriberCountKnown ? stats.getSubscriberCount() : 0;
                String description = item.getSnippet() == null ? "" : item.getSnippet().getDescription();
                results.put(item.getId(), new ChannelAudience(subscribers, description, subscriberCountKnown));
            }
        }
        return results;
    }

    /** 관리자 출연 제안 전용. 조회하지 못한 묶음은 건너뛰고 한 번에 20회까지만 요청한다. */
    public Map<String, String> castSnippets(Collection<String> videoIds) {
        if (!hasApiKey()) return Map.of();
        List<String> ids = videoIds.stream().filter(id -> id != null && id.matches("[a-zA-Z0-9_-]{11}"))
                .distinct().limit(20 * PAGE_SIZE).toList();
        Map<String, String> snippets = new LinkedHashMap<>();
        for (int i = 0; i < ids.size(); i += PAGE_SIZE) {
            List<String> batch = ids.subList(i, Math.min(i + PAGE_SIZE, ids.size()));
            URI uri = UriComponentsBuilder.fromUriString(VIDEOS).queryParam("part", "snippet")
                    .queryParam("id", String.join(",", batch)).queryParam("key", apiKey()).build().encode().toUri();
            VideosResponse response = get(rest, uri, VideosResponse.class);
            if (response == null || response.getItems() == null) continue;
            for (var item : response.getItems()) {
                if (item == null || item.getSnippet() == null || !batch.contains(item.getId())) continue;
                var snippet = item.getSnippet();
                String tags = snippet.getTags() == null ? "" : String.join(" #", snippet.getTags());
                snippets.put(item.getId(), String.join("\n", snippet.getTitle(), snippet.getDescription(), "#" + tags));
            }
        }
        return snippets;
    }

    /** 채널 동기화용. snippet·길이·조회수·라이브 여부를 50개씩 읽는다. */
    public List<ChannelVideo> fetchChannelVideos(Collection<String> videoIds) {
        return fetchChannelVideos(videoIds, syncRest, true);
    }

    public String fetchDescription(String videoId) {
        return fetchChannelVideos(List.of(videoId), rest, false).stream()
                .filter(video -> videoId.equals(video.id()))
                .findFirst()
                .map(ChannelVideo::description)
                .orElse("");
    }

    private List<ChannelVideo> fetchChannelVideos(Collection<String> videoIds, RestTemplate template, boolean publicOnly) {
        return fetchChannelVideos(videoIds, template, publicOnly, YoutubeQuotaBudget.Work.DISCOVERY);
    }

    private List<ChannelVideo> fetchChannelVideos(Collection<String> videoIds, RestTemplate template, boolean publicOnly,
                                                  YoutubeQuotaBudget.Work work) {
        if (!hasApiKey() || videoIds == null || videoIds.isEmpty()) return List.of();
        List<String> ids = new ArrayList<>();
        for (String raw : new LinkedHashSet<>(videoIds)) {
            if (raw != null && raw.matches("^[a-zA-Z0-9_-]{11}$")) ids.add(raw);
        }
        List<ChannelVideo> videos = new ArrayList<>();
        for (int offset = 0; offset < ids.size(); offset += PAGE_SIZE) {
            List<String> chunk = ids.subList(offset, Math.min(offset + PAGE_SIZE, ids.size()));
            VideosResponse response = requestVideos(chunk, template, publicOnly, work);
            if (response == null || response.getItems() == null) continue;
            for (VideosResponse.Item item : response.getItems()) {
                if (publicOnly && (item == null || item.getStatus() == null
                        || !"public".equals(item.getStatus().getPrivacyStatus())
                        || !"processed".equals(item.getStatus().getUploadStatus()))) continue;
                ChannelVideo video = ChannelVideo.from(item);
                if (video != null) videos.add(video);
            }
        }
        return videos;
    }

    private String fetchUploadsByHandle(String handle) {
        String trimmed = normalizeHandle(handle);
        if (trimmed.isEmpty()) return null;
        URI uri = UriComponentsBuilder.fromUriString(CHANNELS)
                .queryParam("part", "contentDetails")
                .queryParam("forHandle", trimmed)
                .queryParam("key", apiKey())
                .encode()
                .build()
                .toUri();
        return uploadsPlaylist(get(syncRest, uri, ChannelsResponse.class));
    }

    private String fetchUploadsByChannelId(String channelId) {
        if (channelId == null || channelId.isBlank()) return null;
        URI uri = UriComponentsBuilder.fromUriString(CHANNELS)
                .queryParam("part", "contentDetails")
                .queryParam("id", channelId.trim())
                .queryParam("key", apiKey())
                .encode()
                .build()
                .toUri();
        return uploadsPlaylist(get(syncRest, uri, ChannelsResponse.class));
    }

    private SearchResponse requestSearch(String query, String channelId, String pageToken, String order) {
        if (searchQuotaPaused() || dataQuotaPaused()) return null;
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(SEARCH)
                .queryParam("part", "snippet")
                .queryParam("type", "video")
                .queryParam("maxResults", PAGE_SIZE)
                .queryParam("order", order)
                .queryParam("q", query)
                .queryParam("key", apiKey());
        if (channelId != null && !channelId.isBlank()) builder.queryParam("channelId", channelId.trim());
        if (pageToken != null && !pageToken.isBlank()) builder.queryParam("pageToken", pageToken);
        if (!admit("search.list", 100, YoutubeQuotaBudget.Work.SEARCH)) return null;
        try {
            return syncRest.getForObject(builder.encode().build().toUri(), SearchResponse.class);
        } catch (RestClientResponseException error) {
            Instant now = clock.instant();
            HttpHeaders headers = error.getResponseHeaders();
            Instant retryAfter = parseRetryAfter(headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER), now);
            if (error.getStatusCode().value() == 403 && quotaExceeded(error)) {
                pauseQuota(now, retryAfter);
            } else if (error.getStatusCode().value() == 429) {
                Instant retryAt = now.plus(SEARCH_PAUSE);
                searchRetryAt = retryAfter.isAfter(retryAt) ? retryAfter : retryAt;
                log.warn("YouTube search.list paused after HTTP 429 ({})", error.getClass().getSimpleName());
            } else {
                log.warn("YouTube search.list failed ({})", error.getClass().getSimpleName());
            }
            return null;
        } catch (RestClientException error) {
            log.warn("YouTube search.list failed ({})", error.getClass().getSimpleName());
            return null;
        }
    }

    private static Instant parseRetryAfter(String value, Instant now) {
        if (value == null || value.isBlank()) return now;
        try {
            return now.plusSeconds(Integer.parseInt(value.trim()));
        } catch (NumberFormatException ignored) {
            try {
                return ZonedDateTime.parse(value.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toInstant();
            } catch (DateTimeParseException invalidHeader) {
                return now;
            }
        }
    }

    /** The generated channel format playlists are optional; a missing membership is never format evidence. */
    private static String uploadFormatPlaylist(String channelId, boolean shorts) {
        if (channelId == null || !channelId.matches("UC[A-Za-z0-9_-]{22}")) return null;
        return (shorts ? "UUSH" : "UULF") + channelId.substring(2);
    }

    public List<String> listUploadFormatVideoIds(String channelId, boolean shorts, int maxPages) {
        return listUploadedVideoIds(uploadFormatPlaylist(channelId, shorts), maxPages);
    }

    public boolean hasUploadFormat(String channelId, String videoId, boolean shorts) {
        String playlist = uploadFormatPlaylist(channelId, shorts);
        if (!hasApiKey() || playlist == null || videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) return false;
        URI uri = UriComponentsBuilder.fromUriString(PLAYLIST_ITEMS)
                .queryParam("part", "contentDetails")
                .queryParam("playlistId", playlist)
                .queryParam("videoId", videoId)
                .queryParam("maxResults", 1)
                .queryParam("key", apiKey())
                .encode().build().toUri();
        PlaylistItemsResponse response = get(syncRest, uri, PlaylistItemsResponse.class);
        if (response == null || response.getItems() == null) return false;
        for (PlaylistItemsResponse.Item item : response.getItems()) {
            if (item != null && item.getContentDetails() != null
                    && videoId.equals(item.getContentDetails().getVideoId())) return true;
        }
        return false;
    }

    /** 쇼츠 목록에 없어도, 썸네일 좌우가 흐리면 쇼츠 형식이다. 실패하면 쇼츠로 보지 않는다. */
    public boolean shortsThumbnail(String videoId) {
        if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) return false;
        try {
            byte[] bytes = rest.getForObject("https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg", byte[].class);
            if (bytes == null || bytes.length == 0) return false;
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(bytes));
            return ShortsFrame.blurredSides(image);
        } catch (Exception ignored) {
            return false;
        }
    }

    private PlaylistItemsResponse requestPlaylistItems(String playlistId, String pageToken, int pageSize) {
        UriComponentsBuilder builder = UriComponentsBuilder.fromUriString(PLAYLIST_ITEMS)
                .queryParam("part", "contentDetails")
                .queryParam("playlistId", playlistId)
                .queryParam("maxResults", Math.max(1, Math.min(pageSize, PAGE_SIZE)))
                .queryParam("key", apiKey());
        if (pageToken != null && !pageToken.isBlank()) builder.queryParam("pageToken", pageToken);
        return get(syncRest, builder.encode().build().toUri(), PlaylistItemsResponse.class);
    }

    private VideosResponse requestVideos(List<String> ids, RestTemplate template, boolean publicOnly) {
        return requestVideos(ids, template, publicOnly, YoutubeQuotaBudget.Work.DISCOVERY);
    }

    private VideosResponse requestVideos(List<String> ids, RestTemplate template, boolean publicOnly,
                                         YoutubeQuotaBudget.Work work) {
        try {
            String url = VIDEOS
                    + "?part=snippet,contentDetails,statistics" + (publicOnly ? ",status" : "") + "&id=" + String.join(",", ids)
                    + "&key=" + apiKey();
            return get(template, URI.create(url), VideosResponse.class, work);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static String uploadsPlaylist(ChannelsResponse response) {
        if (response == null || response.getItems() == null || response.getItems().length == 0) return null;
        ChannelsResponse.Item item = response.getItems()[0];
        if (item == null || item.getContentDetails() == null || item.getContentDetails().getRelatedPlaylists() == null) {
            return null;
        }
        String uploads = item.getContentDetails().getRelatedPlaylists().getUploads();
        return uploads == null || uploads.isBlank() ? null : uploads.trim();
    }

    private static String normalizeHandle(String handle) {
        if (handle == null) return "";
        String trimmed = handle.trim();
        if (trimmed.startsWith("@")) trimmed = trimmed.substring(1);
        return trimmed;
    }

    private static String publishedDay(VideosResponse.Item item) {
        if (item == null || item.getSnippet() == null || item.getSnippet().getPublishedAt() == null) return null;
        String raw = item.getSnippet().getPublishedAt().trim();
        if (raw.length() < 10 || raw.charAt(4) != '-') return null;
        return raw.substring(0, 10);
    }

    private static String clock(VideosResponse.Item item) {
        if (item == null || item.getContentDetails() == null) return null;
        String clock = ISODuration.toClock(item.getContentDetails().getDuration());
        return clock == null || clock.isBlank() || "0:00".equals(clock) ? null : clock;
    }

    public record LiveVideo(Long viewCount, String publishedOn, String duration) {}

    public record ChannelVideo(
            String id,
            String title,
            String publishedOn,
            String duration,
            String isoDuration,
            Long viewCount,
            String liveBroadcastContent,
            String channelId,
            String channelTitle,
            String description
    ) {
        public ChannelVideo(
                String id,
                String title,
                String publishedOn,
                String duration,
                String isoDuration,
                Long viewCount,
                String liveBroadcastContent
        ) {
            this(id, title, publishedOn, duration, isoDuration, viewCount, liveBroadcastContent, "", "", "");
        }

        static ChannelVideo from(VideosResponse.Item item) {
            if (item == null || item.getId() == null || item.getId().isBlank()) return null;
            VideosResponse.Snippet snippet = item.getSnippet();
            String title = snippet == null || snippet.getTitle() == null ? "" : snippet.getTitle().trim();
            String live = snippet == null || snippet.getLiveBroadcastContent() == null
                    ? "" : snippet.getLiveBroadcastContent().trim();
            String iso = item.getContentDetails() == null ? "" : item.getContentDetails().getDuration();
            String channelId = snippet == null || snippet.getChannelId() == null ? "" : snippet.getChannelId().trim();
            String channelTitle = snippet == null || snippet.getChannelTitle() == null ? "" : snippet.getChannelTitle().trim();
            String description = snippet == null || snippet.getDescription() == null ? "" : snippet.getDescription();
            return new ChannelVideo(
                    item.getId(), title, publishedDay(item), clock(item), iso, parseViewCount(item), live,
                    channelId, channelTitle, description);
        }

        public boolean liveOrUpcoming() {
            String live = liveBroadcastContent == null ? "" : liveBroadcastContent.trim().toLowerCase(Locale.ROOT);
            if ("live".equals(live) || "upcoming".equals(live)) return true;
            String iso = isoDuration == null ? "" : isoDuration.trim().toUpperCase(Locale.ROOT);
            return "PT0S".equals(iso) || "P0D".equals(iso);
        }
    }

    private static Long parseViewCount(VideosResponse.Item item) {
        if (item == null || item.getStatistics() == null || item.getStatistics().getViewCount() == null) return null;
        try {
            return Long.parseLong(item.getStatistics().getViewCount().trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public VideosResponse fetchVideo(String urlOrId) {
        if (!hasApiKey()) return null;
        String videoId = YoutubeIdExtractor.extract(urlOrId);
        if (videoId == null || !videoId.matches("^[a-zA-Z0-9_-]{11}$")) return null;
        return requestVideos(List.of(videoId), rest, false);
    }

    private <T> T get(RestTemplate template, URI uri, Class<T> type) {
        return get(template, uri, type, YoutubeQuotaBudget.Work.DISCOVERY);
    }

    private <T> T get(RestTemplate template, URI uri, Class<T> type, YoutubeQuotaBudget.Work work) {
        if (!admit(endpointOf(uri), 1, work)) return null;
        try {
            return template.getForObject(uri, type);
        } catch (RestClientResponseException error) {
            if (error.getStatusCode().value() == 403 && quotaExceeded(error)) {
                Instant now = clock.instant();
                HttpHeaders headers = error.getResponseHeaders();
                Instant retryAfter = parseRetryAfter(headers == null ? null : headers.getFirst(HttpHeaders.RETRY_AFTER), now);
                pauseQuota(now, retryAfter);
            } else {
                log.warn("YouTube {} failed ({})", endpointOf(uri), error.getClass().getSimpleName());
            }
            return null;
        } catch (RestClientException error) {
            log.warn("YouTube {} failed ({})", endpointOf(uri), error.getClass().getSimpleName());
            return null;
        }
    }

    private void pauseQuota(Instant now, Instant retryAfter) {
        Instant resume = quotaResumeAt(now, retryAfter);
        quotaLedger.pause(now, resume);
        if (quotaPauseLogged.compareAndSet(false, true)) {
            log.warn("YouTube Data API quota exceeded. Requests paused until {}.", resume);
        }
    }

    private static boolean quotaExceeded(RestClientResponseException error) {
        String body = error.getResponseBodyAsString();
        return body != null && body.contains("quotaExceeded");
    }

    private boolean allow(YoutubeQuotaBudget.Work work, int units) {
        Instant now = clock.instant();
        return allow(work, units, now, YoutubeQuotaLedger.day(now));
    }

    private boolean allow(YoutubeQuotaBudget.Work work, int units, Instant now, LocalDate day) {
        if (quotaBudget == null) return !dataQuotaPaused();
        Counts counts = quotaLedger.counts(day);
        return quotaBudget.allow(work, units, day, now, counts.units(), counts.search(), counts.liveViews(),
                dataQuotaPaused(), quotaLedger.restored(day));
    }

    private synchronized boolean admit(String endpoint, int units, YoutubeQuotaBudget.Work work) {
        Instant now = clock.instant();
        LocalDate day = YoutubeQuotaLedger.day(now);
        if (!allow(work, units, now, day)) return false;
        quotaLedger.charge(day, endpoint, units, work == YoutubeQuotaBudget.Work.LIVE_VIEW);
        return true;
    }

    private static String endpointOf(URI uri) {
        if (uri == null || uri.getPath() == null) return "unknown";
        String path = uri.getPath();
        if (path.endsWith("/search")) return "search.list";
        if (path.endsWith("/videos")) return "videos.list";
        if (path.endsWith("/channels")) return "channels.list";
        if (path.endsWith("/playlistItems")) return "playlistItems.list";
        return "unknown";
    }

    private static RestTemplate restTemplate(int connectMs, int readMs) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectMs);
        factory.setReadTimeout(readMs);
        return new RestTemplate(factory);
    }

    @Data
    public static class VideosResponse {
        private Item[] items;

        @Data
        public static class Item {
            private String id;
            private Snippet snippet;
            private ContentDetails contentDetails;
            private Statistics statistics;
            private Status status;
        }

        @Data
        public static class Status {
            private String privacyStatus;
            private String uploadStatus;
        }

        @Data
        public static class Snippet {
            private List<String> tags;
            private String title;
            private String description;
            private String publishedAt;
            private String liveBroadcastContent;
            private String channelId;
            private String channelTitle;
        }

        @Data
        public static class ContentDetails {
            private String duration; // PT3M59S
        }

        @Data
        public static class Statistics {
            private String viewCount;
        }
    }

    @Data
    public static class ChannelSnippet {
        private String description;
    }

    @Data
    public static class ChannelStatistics {
        private Long subscriberCount;
        private boolean hiddenSubscriberCount;
    }

    @Data
    public static class ChannelsResponse {
        private Item[] items;

        @Data
        public static class Item {
            private String id;
            private ChannelContentDetails contentDetails;
            private ChannelSnippet snippet;
            private ChannelStatistics statistics;
        }

        @Data
        public static class ChannelContentDetails {
            private RelatedPlaylists relatedPlaylists;
        }

        @Data
        public static class RelatedPlaylists {
            private String uploads;
        }
    }

    @Data
    public static class SearchResponse {
        private String nextPageToken;
        private Item[] items;

        @Data
        public static class Item {
            private SearchId id;
            private VideosResponse.Snippet snippet;
        }

        @Data
        public static class SearchId {
            private String videoId;
        }
    }

    @Data
    public static class PlaylistItemsResponse {
        private String nextPageToken;
        private Item[] items;

        @Data
        public static class Item {
            private PlaylistContentDetails contentDetails;
        }

        @Data
        public static class PlaylistContentDetails {
            private String videoId;
        }
    }
}
