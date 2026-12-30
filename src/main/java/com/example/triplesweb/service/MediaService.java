package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.entity.MediaRemoval;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeOembedClient;
import com.example.triplesweb.media.LocalMediaCatalog;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.MediaProvider;
import com.example.triplesweb.media.SocialMediaLinks;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.media.MediaTabClassifier;
import com.example.triplesweb.repository.MediaRepository;
import com.example.triplesweb.repository.MediaRemovalRepository;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.UnitRepository;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.util.ISODuration;
import com.example.triplesweb.util.MediaOrdering;
import com.example.triplesweb.util.YoutubeIdExtractor;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

@Service @RequiredArgsConstructor @Transactional
public class MediaService {
    private final MediaRepository mediaRepository;
    private final ArtistRepository artistRepository;
    private final YoutubeOembedClient oembed;
    private final YoutubeDataApiClient yt;
    private final LocalMediaCatalog localCatalog;
    private final MediaCatalogCache catalogCache;

    @Autowired(required = false)
    private MediaNavService mediaNav;
    @Autowired
    private MediaRemovalRepository removals;
    @Autowired
    private SocialMediaUploadFiles socialFiles;
    @Autowired
    private UnitRepository unitRepository;

    @Transactional(readOnly = true)
    public List<MediaDto> pageByTab(String tab, int page, int size) {
        if (usesAdjustedTabs(tab)) {
            return allByTab(tab).stream().skip((long) Math.max(0, page - 1) * size).limit(size).toList();
        }
        return mediaRepository.findByTabOrderBySortOrderAscIdAsc(tab, PageRequest.of(Math.max(0,page-1),size)).map(this::toDto).getContent();
    }
    @Transactional(readOnly = true)
    public Optional<MediaDto> findOne(MediaTab tab, String youtubeId) {
        return findOne(tab, youtubeId, this::toDetailDto);
    }

    @Transactional(readOnly = true)
    public Optional<MediaDto> findOneForCastEdit(String youtubeId) {
        return findOne(MediaTab.MV, youtubeId, entity -> {
            MediaDto video = toDetailDto(entity);
            String stored = entity.getDescription();
            video.setDescription(stored != null && stored.startsWith(ADMIN_DESCRIPTION)
                    ? visibleDescription(stored) : stored);
            return video;
        });
    }

    private Optional<MediaDto> findOne(MediaTab tab, String youtubeId,
                                       java.util.function.Function<Media, MediaDto> map) {
        if (localCatalog.isHidden(youtubeId)
                || (removals != null && removals.existsById(removalKey(youtubeId)))) return Optional.empty();
        return mediaRepository.findByTabAndYoutubeIdIgnoreCase(tab.getKey(), youtubeId).map(map)
                .or(() -> mediaRepository.findByYoutubeIdIgnoreCase(youtubeId).map(map))
                .or(() -> localCatalog.findOne(youtubeId));
    }

    @Transactional(readOnly = true)
    public List<MediaDto> related(MediaTab tab, String excludeId, int limit) {
        if (usesAdjustedTabs(tab.getKey())) {
            return allByTab(tab.getKey()).stream().filter(video -> !video.getYoutubeId().equalsIgnoreCase(excludeId))
                    .limit(limit).toList();
        }
        return mediaRepository.findByTabOrderBySortOrderAscIdAsc(tab.getKey()).stream().filter(v->!v.getYoutubeId().equalsIgnoreCase(excludeId)).limit(limit).map(this::toDto).toList();
    }
    private record CatalogIndex(List<MediaDto> source, Map<String, List<MediaDto>> byTab,
                                Map<String, MediaDto> byYoutubeId) {}

    private volatile CatalogIndex tabIndex;

    @Transactional(propagation = Propagation.SUPPORTS)
    public List<MediaDto> allByTab(String tab) {
        if (tab == null || tab.isBlank()) return List.of();
        List<MediaDto> all = cachedAll();
        return indexCatalog(all).byTab().getOrDefault(tab, List.of());
    }

    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public Map<String, MediaDto> catalogByYoutubeId(Collection<String> youtubeIds) {
        Map<String, MediaDto> index = indexCatalog(cachedAll()).byYoutubeId();
        Map<String, MediaDto> found = new HashMap<>();
        for (String id : youtubeIds) {
            MediaDto video = index.get(id);
            if (video != null) found.put(id, video);
        }
        return Map.copyOf(found);
    }

    /** 앱 시작 직후 카탈로그 전체와 탭별 인덱스를 미리 채워 첫 방문자가 계산을 기다리지 않게 한다. */
    @Transactional(propagation = Propagation.SUPPORTS)
    public void warmCatalog() {
        indexCatalog(cachedAll());
    }

    private CatalogIndex indexCatalog(List<MediaDto> all) {
        CatalogIndex current = tabIndex;
        if (current != null && current.source() == all) return current;
        Map<String, List<MediaDto>> grouped = new LinkedHashMap<>();
        Map<String, MediaDto> byYoutubeId = new HashMap<>();
        for (MediaDto video : all) {
            if (video.getYoutubeId() != null) byYoutubeId.putIfAbsent(video.getYoutubeId(), video);
            if (video.getTab() == null) continue;
            grouped.computeIfAbsent(video.getTab(), ignored -> new ArrayList<>()).add(video);
        }
        Map<String, List<MediaDto>> immutable = new LinkedHashMap<>();
        for (var entry : grouped.entrySet()) {
            immutable.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        CatalogIndex snapshot = new CatalogIndex(all, Map.copyOf(immutable), Map.copyOf(byYoutubeId));
        tabIndex = snapshot;
        return snapshot;
    }

    /** 화면에 붙이기 전에 캐시된 행을 복사한다. 배지처럼 요청마다 다는 값은 원본을 건드리지 않는다. */
    public List<MediaDto> detach(List<MediaDto> source) {
        if (source == null || source.isEmpty()) return List.of();
        return copyAll(source);
    }

    @Transactional(readOnly = true)
    public int totalByTab(String tab) {
        return usesAdjustedTabs(tab) ? allByTab(tab).size() : (int) mediaRepository.countByTab(tab);
    }

    private boolean usesAdjustedTabs(String tab) {
        return MediaTab.MV.getKey().equals(tab) || MediaTab.BEHIND.getKey().equals(tab) || localCatalog.affectsTab(tab);
    }

    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public List<MediaDto> listAll() {
        return cachedAll();
    }

    @Transactional(readOnly = true, propagation = Propagation.SUPPORTS)
    public List<MediaDto> listAllWithoutWaiting() {
        return catalogCache.getAndRefresh("all", this::loadCatalog);
    }

    public List<MediaNavService.TabDef> searchNavigation() {
        MediaNavService.NavState state = mediaNav == null ? null : mediaNav.state();
        return state == null || !state.ready() ? MediaNavService.defaults() : state.tabs();
    }

    private List<MediaDto> cachedAll() {
        return catalogCache.getOrLoad("all", this::loadCatalog);
    }

    private List<MediaDto> loadCatalog() {
        Map<Long, MediaDto> byId = new LinkedHashMap<>();
        Map<Long, LinkedHashSet<String>> names = new LinkedHashMap<>();
        for (Object[] row : mediaRepository.findCatalogRows()) {
            long id = row[0] instanceof Number number ? number.longValue() : 0L;
            MediaDto dto = byId.get(id);
            if (dto == null) {
                dto = listingRow(id, string(row[1]), string(row[2]), string(row[3]), string(row[4]),
                        row[5] instanceof Number number ? number.longValue() : 0L,
                        MediaOrdering.localDate(row[6]),
                        string(row[7]), catalogSubsection(row[8]), Boolean.TRUE.equals(row[10]));
                dto.setProviderPostId((String) row[12]);
                dto.setProvider(dto.isSocial() ? (MediaProvider) row[11] : MediaProvider.YOUTUBE);
                dto.setSourceUrl((String) row[13]);
                dto.setVideoUrl((String) row[14]);
                dto.setCoverUrl((String) row[15]);
                if (dto.isSocial()) {
                    dto.setViews(null);
                    dto.setViewCountFmt("");
                }
                byId.put(id, dto);
                names.put(id, new LinkedHashSet<>());
            }
            String artist = string(row[9]);
            if (!artist.isBlank()) names.get(id).add(artist);
        }
        for (Map.Entry<Long, MediaDto> entry : byId.entrySet()) {
            MediaDto video = entry.getValue();
            video.setArtistNames(joinNames(names.get(entry.getKey())));
            if (!video.isSocial() && !video.isAdminClassified()) localCatalog.applyTabOverride(video);
            video.setTab(visibleTab(video.getTab(), video.getTitle(), video.isAdminClassified() || video.getSubsection() != null));
        }
        Map<Long, Set<Long>> unitIdsByMedia = new HashMap<>();
        for (Object[] row : mediaRepository.findCatalogUnitIds()) {
            long mediaId = ((Number) row[0]).longValue();
            long unitId = ((Number) row[1]).longValue();
            unitIdsByMedia.computeIfAbsent(mediaId, id -> new LinkedHashSet<>()).add(unitId);
        }
        unitIdsByMedia.forEach((id, unitIds) -> {
            MediaDto video = byId.get(id);
            if (video != null) video.setUnitIds(Collections.unmodifiableSet(unitIds));
        });
        applyAdminDescriptions(byId.values());
        List<MediaDto> merged = localCatalog.appendMissing(List.copyOf(byId.values()));
        Set<String> removed = removals.findRemovedYoutubeIds();
        return merged.stream().filter(video -> !removed.contains(removalKey(video.getYoutubeId()))).toList();
    }

    private void applyAdminDescriptions(Collection<MediaDto> videos) {
        Map<String, MediaDto> byYoutubeId = new HashMap<>();
        for (MediaDto video : videos) {
            if (video.getYoutubeId() != null && !video.getYoutubeId().isBlank()) {
                byYoutubeId.put(video.getYoutubeId().toLowerCase(Locale.ROOT), video);
            }
        }
        for (Object[] row : mediaRepository.findAdminDescriptions(ADMIN_DESCRIPTION)) {
            String youtubeId = string(row[0]).toLowerCase(Locale.ROOT);
            MediaDto video = byYoutubeId.get(youtubeId);
            if (video != null) video.setDescription(visibleDescription(string(row[1])));
        }
    }

    private static MediaDto listingRow(long id, String youtubeId, String tab, String title, String duration,
                                       long views, LocalDate publishedOn, String channelId, String subsection,
                                       boolean adminClassified) {
        return MediaDto.builder()
                .id(id)
                .tab(tab)
                .youtubeId(youtubeId)
                .channelId(channelId)
                .subsection(subsection)
                .adminClassified(adminClassified)
                .title(title)
                .duration(duration)
                .views(views)
                .viewCountFmt(NumberFormat.getInstance().format(views))
                .description("")
                .artistNames("")
                .publishedOn(publishedOn == null ? "" : publishedOn.toString())
                .build();
    }

    /**
     * 목록 열의 null은 아직 분류하지 않은 영상이다. 빈 문자열만 관리자가 고른 전체다.
     * null을 빈 문자열로 바꾸면 시즌2처럼 제목에 맞는 속탭이 빠진다.
     */
    static String catalogSubsection(Object column) {
        return column == null ? null : column.toString();
    }

    private static String string(Object value) {
        return value == null ? "" : value.toString();
    }

    private static String joinNames(Set<String> names) {
        if (names == null || names.isEmpty()) return "";
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(String.CASE_INSENSITIVE_ORDER);
        return String.join(",", sorted);
    }

    private static List<MediaDto> copyAll(List<MediaDto> source) {
        List<MediaDto> copy = new ArrayList<>(source.size());
        for (MediaDto video : source) copy.add(copyOf(video));
        return copy;
    }

    public static MediaDto copyOf(MediaDto source) {
        return MediaDto.builder()
                .id(source.getId())
                .tab(source.getTab())
                .youtubeId(source.getYoutubeId())
                .provider(source.isSocial() ? source.getProvider() : MediaProvider.YOUTUBE)
                .providerPostId(source.getProviderPostId()).sourceUrl(source.getSourceUrl())
                .videoUrl(source.getVideoUrl()).coverUrl(source.getCoverUrl())
                .channelId(source.getChannelId())
                .subsection(source.getSubsection())
                .adminClassified(source.isAdminClassified())
                .title(source.getTitle())
                .views(source.getViews())
                .viewCountFmt(source.getViewCountFmt())
                .duration(source.getDuration())
                .description(source.getDescription())
                .artistNames(source.getArtistNames())
                .unitIds(source.getUnitIds())
                .publishedOn(source.getPublishedOn())
                .addFirst(source.isAddFirst())
                .build();
    }

    private void evictCatalog() {
        catalogCache.evictAfterCommit();
    }

    public void addMedia(String tab, MediaDto dto, boolean addFirst) {
        addMedia(tab,dto,addFirst,dto == null ? "" : dto.getArtistNames());
    }
    public void addMedia(String tab, MediaDto dto, boolean addFirst, String artistNames) {
        if (dto != null && (dto.isSocial() || dto.getProvider() == MediaProvider.TIKTOK
                || dto.getProvider() == MediaProvider.INSTAGRAM)) {
            addSocialMedia(tab, dto, addFirst, artistNames);
            return;
        }
        if(dto==null || dto.getYoutubeId()==null || dto.getYoutubeId().isBlank()) return;
        String ytId=dto.getYoutubeId().trim();
        String storedTab = mediaTab(tab);
        if (storedTab == null) storedTab = MediaTabClassifier.tabFor(dto.getTitle());
        storedTab = visibleTab(storedTab, dto.getTitle(), true);
        Media entity = mediaRepository.findByYoutubeIdIgnoreCase(ytId)
                .orElseGet(() -> Media.builder().youtubeId(ytId).build());
        if (entity.isSocial() || SocialMediaLinks.isStorageKey(ytId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "유튜브 영상 ID를 확인해 주세요.");
        }
        entity.setTab(storedTab);
        entity.setAdminClassified(true);
        entity.setMediaTitle(dto.getTitle() == null ? "" : dto.getTitle());
        entity.setMediaDur(dto.getDuration() == null ? "" : dto.getDuration());
        entity.setViewCount(dto.getViews() == null ? 0L : dto.getViews());
        entity.setDescription(storeAdminDescription(dto.getDescription()));
        entity.setPublishedOn(parseDate(dto.getPublishedOn()));
        entity.setSubsection(adminSubsection(storedTab, dto.getSubsection()));
        entity.setSortOrder(addFirst ? mediaRepository.minSortOrder(storedTab) - 1
                : mediaRepository.maxSortOrder(storedTab) + 1);
        replaceArtists(entity, artistNames);
        if (dto.getUnitIds() != null && !dto.getUnitIds().isEmpty()) assignUnitIds(entity, dto.getUnitIds());
        removals.deleteById(removalKey(ytId));
        mediaRepository.save(entity);
        evictCatalog();
    }

    private void addSocialMedia(String tab, MediaDto dto, boolean addFirst, String artistNames) {
        String token = dto.getProviderPostId();
        if (!SocialMediaLinks.supports(dto.getProvider()) || token == null || !token.matches("[a-f0-9]{20}")
                || !SocialMediaLinks.storageKey(dto.getProvider(), token).equals(dto.getYoutubeId())
                || !SocialMediaUploadFiles.isVideoUrl(dto.getVideoUrl())
                || !SocialMediaUploadFiles.isCoverUrl(dto.getCoverUrl())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "업로드한 영상과 커버를 확인해 주세요.");
        }
        String source = socialSourceUrl(dto.getProvider(), dto.getSourceUrl());
        String chosen = mediaTab(tab);
        requireSocialTab(chosen);
        String title = socialTitle(dto.getTitle());
        String duration = socialDuration(dto.getDuration());
        LocalDate date = socialDate(dto.getPublishedOn());
        if (date == null) {
            date = LocalDate.now(ZoneId.of("Asia/Seoul"));
        }
        String subsection = socialSubsection(chosen, dto.getSubsection());
        if (mediaRepository.findByProviderAndProviderPostId(dto.getProvider(), token).isPresent()
                || mediaRepository.findByYoutubeIdIgnoreCase(dto.getYoutubeId()).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 등록된 영상입니다.");
        }
        Media row = Media.builder()
                .provider(dto.getProvider()).providerPostId(token).sourceUrl(source)
                .videoUrl(dto.getVideoUrl()).coverUrl(dto.getCoverUrl())
                .youtubeId(dto.getYoutubeId()).tab(chosen).adminClassified(true).viewCount(0L)
                .mediaTitle(title).mediaDur(duration).publishedOn(date).subsection(subsection)
                .sortOrder(addFirst ? mediaRepository.minSortOrder(chosen) - 1 : mediaRepository.maxSortOrder(chosen) + 1)
                .build();
        replaceArtists(row, artistNames);
        if (dto.getUnitIds() != null && !dto.getUnitIds().isEmpty()) assignUnitIds(row, dto.getUnitIds());
        try {
            mediaRepository.saveAndFlush(row);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 등록된 영상입니다.", ex);
        }
        evictCatalog();
    }

    private static String socialSourceUrl(MediaProvider provider, String raw) {
        try {
            return SocialMediaLinks.sourceUrl(provider, raw);
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage(), ex);
        }
    }

    private static String socialTitle(String raw) {
        String title = raw == null ? "" : raw.strip();
        if (title.isEmpty() || title.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "영상 제목을 1~200자 사이로 입력해 주세요.");
        }
        return title;
    }

    private static String socialDuration(String raw) {
        String duration = raw == null ? "" : raw.strip();
        if (!duration.isEmpty() && !duration.matches("[0-9]{1,6}:[0-5][0-9]")) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "길이는 분:초 형식으로 입력해 주세요.");
        }
        return duration;
    }

    private static LocalDate socialDate(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalDate.parse(raw.strip());
        } catch (DateTimeParseException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "공개일을 확인해 주세요.", ex);
        }
    }

    private void requireSocialTab(String tab) {
        if (!MediaTab.SHORTS.getKey().equals(tab)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "릴스·틱톡은 Shorts & 릴스 탭에만 둘 수 있습니다.");
        }
        if (mediaNav != null && !mediaNav.hasTab(tab)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Shorts & 릴스 탭을 먼저 활성화해 주세요.");
        }
    }

    private String socialSubsection(String tab, String raw) {
        String subsection = adminSubsection(tab, raw);
        if (raw != null && !raw.isBlank() && Arrays.stream(raw.split(",", -1))
                .map(String::strip).anyMatch(key -> key.isEmpty() || storedSubsection(tab, key) == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "선택한 하위 탭을 다시 확인해 주세요.");
        }
        return subsection == null ? "" : subsection;
    }

    public boolean remove(String youtubeId) {
        if (youtubeId == null || youtubeId.isBlank()) return false;
        String id = youtubeId.trim();
        Optional<Media> existing = mediaRepository.findByYoutubeIdIgnoreCase(id);
        if (existing.isEmpty() && localCatalog.findOne(id).isEmpty()) return false;
        if (existing.filter(Media::isSocial).isEmpty()) removals.save(new MediaRemoval(removalKey(id)));
        existing.ifPresent(mediaRepository::delete);
        existing.filter(Media::isSocial).ifPresent(row -> {
            String video = row.getVideoUrl();
            String cover = row.getCoverUrl();
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    socialFiles.delete(video, cover);
                }
            });
        });
        evictCatalog();
        return true;
    }

    private static String removalKey(String youtubeId) {
        return youtubeId.toLowerCase(Locale.ROOT);
    }
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public Map<String,Object> makeYoutubeInfo(String urlOrId) {
        String id = YoutubeIdExtractor.extract(urlOrId);
        Map<String,Object> res = new LinkedHashMap<>();
        if (id == null || !id.matches("^[a-zA-Z0-9_-]{11}$")) {
            res.put("ok", false);
            res.put("youtubeId", "");
            res.put("title", "");
            res.put("thumbnail", "");
            res.put("duration", "");
            res.put("views", 0L);
            res.put("error", "올바르지 않은 유튜브 ID 또는 링크입니다.");
            return res;
        }
        res.put("ok", false);
        res.put("youtubeId", id);
        res.put("title", "");
        res.put("thumbnail", "https://img.youtube.com/vi/" + id + "/hqdefault.jpg");
        res.put("duration", "");
        res.put("views", 0L);
        boolean resolved = false;
        int attempts = yt.hasApiKey() ? 2 : 0;
        for (int attempt = 0; attempt < attempts; attempt++) {
            try {
                var vr = yt.fetchVideo(id);
                if (vr != null && vr.getItems() != null && vr.getItems().length > 0) {
                    var item = vr.getItems()[0];
                    if (item.getSnippet() != null) {
                        if (!YoutubeIdExtractor.missingTitle(item.getSnippet().getTitle())) {
                            res.put("title", item.getSnippet().getTitle());
                            resolved = true;
                        }
                        res.put("description", item.getSnippet().getDescription());
                        res.put("channelId", item.getSnippet().getChannelId());
                        String pub = item.getSnippet().getPublishedAt();
                        if (pub != null && pub.length() >= 10) {
                            String day = pub.substring(0, 10);
                            res.put("publishedAt", day.replace("-", "."));
                            res.put("publishedOn", day);
                            resolved = true;
                        }
                    }
                    if (item.getContentDetails() != null && item.getContentDetails().getDuration() != null) {
                        String d = ISODuration.toClock(item.getContentDetails().getDuration());
                        if (d != null && !d.isBlank()) {
                            res.put("duration", d);
                            resolved = true;
                        }
                    }
                    if (item.getStatistics() != null && item.getStatistics().getViewCount() != null) {
                        res.put("views", item.getStatistics().getViewCount());
                        resolved = true;
                    }
                }
                if (!YoutubeIdExtractor.missingTitle((String) res.get("title"))) break;
            } catch (RuntimeException ignored) {
                // 일시 오류인 경우 한 번만 재시도한다.
            }
        }
        if (YoutubeIdExtractor.missingTitle((String) res.get("title"))) {
            // API 실패·키 없음과 관계없이 oEmbed를 한 번 더 시도한다.
            for (int attempt = 0; attempt < 2; attempt++) {
                var oe = oembed.fetch(id);
                if (oe == null || YoutubeIdExtractor.missingTitle(oe.getTitle())) continue;
                res.put("title", oe.getTitle());
                resolved = true;
                if (oe.getThumbnail_url() != null && !oe.getThumbnail_url().isBlank()) {
                    res.put("thumbnail", oe.getThumbnail_url());
                }
                break;
            }
        }
        res.put("ok", resolved);
        if (!resolved) res.put("error", "영상 정보를 가져오지 못했습니다.");
        return res;
    }
    public void registerMedia(String tab,MediaDto form) { registerMedia(tab,form,form==null?"":form.getArtistNames()); }
    public void registerMedia(String tab,MediaDto form,String artistNames) {
        if (form != null && (form.isSocial() || form.getProvider() == MediaProvider.TIKTOK
                || form.getProvider() == MediaProvider.INSTAGRAM)) {
            addMedia(tab, form, form.isAddFirst(), artistNames);
            return;
        }
        if(form==null||form.getYoutubeId()==null||form.getYoutubeId().isBlank()) return;
        String ytId = YoutubeIdExtractor.extract(form.getYoutubeId());
        if (ytId.isBlank()) return;
        String title=form.getTitle()==null?"":form.getTitle().trim(); String dur=form.getDuration()==null?"":form.getDuration().trim();
        long views=form.getViews()!=null?form.getViews():0L; String description=form.getDescription()==null?"":form.getDescription().trim();
        String publishedOn=form.getPublishedOn()==null?"":form.getPublishedOn().trim();
        // 추가 폼은 컨트롤러에서 이미 보강했다. 누락된 통계 때문에 같은 조회를 반복하지 않는다.
        if (YoutubeIdExtractor.missingTitle(title)) title = (String) makeYoutubeInfo(ytId).get("title");
        if (YoutubeIdExtractor.missingTitle(title) || title.length() > 255) return;
        MediaDto dto=MediaDto.builder().youtubeId(ytId).title(title).duration(dur).views(views).viewCountFmt(NumberFormat.getInstance().format(views)).description(description).artistNames(artistNames==null?"":artistNames).publishedOn(publishedOn).subsection(form.getSubsection()).unitIds(form.getUnitIds()).build();
        addMedia(tab,dto,form.isAddFirst(),artistNames);
    }
    private Set<Artist> resolveArtists(String names) {
        Set<Artist> result = new LinkedHashSet<>();
        if (names == null || names.isBlank()) return result;
        for (String raw : names.split(",")) {
            String name = raw.trim();
            if (name.isBlank()) continue;
            artistRepository.findByName(name)
                    .or(() -> artistRepository.findByEngNameIgnoreCase(name))
                    .ifPresent(result::add);
        }
        return result;
    }

    /** 기존 출연 집합을 비운 뒤 다시 채운다. 집합을 통째로 바꾸면 빠진 멤버가 남는다. */
    private void replaceArtists(Media media, String artistNames) {
        Set<Artist> next = resolveArtists(artistNames);
        Set<Artist> current = media.getArtists();
        if (current == null) {
            media.setArtists(next);
            return;
        }
        if (sameArtists(current, next)) return;
        current.clear();
        current.addAll(next);
    }

    private static boolean sameArtists(Set<Artist> current, Set<Artist> next) {
        if (current.size() != next.size()) return false;
        if (current.equals(next)) return true;
        Set<Long> currentIds = current.stream().map(Artist::getArtistId).filter(Objects::nonNull).collect(Collectors.toSet());
        Set<Long> nextIds = next.stream().map(Artist::getArtistId).filter(Objects::nonNull).collect(Collectors.toSet());
        return currentIds.size() == current.size() && currentIds.equals(nextIds);
    }

    /**
     * 아티스트별 미디어 목록을 구성한다.
     * 각 아티스트에게 정렬 순서대로 최대 limit개를 제공한다.
     */
    @Transactional(readOnly = true)
    public Map<Long, List<MediaDto>> byArtistMap(int limit) {
        Map<Long, List<MediaDto>> result = new LinkedHashMap<>();

        if (limit <= 0) {
            return result;
        }

        List<Media> mediaList = mediaRepository.findAllWithArtists();

        NumberFormat numberFormat =
                NumberFormat.getIntegerInstance(Locale.KOREA);

        for (Media media : mediaList) {
            if (media.getArtists() == null || media.getArtists().isEmpty()) {
                continue;
            }

            Long views = media.getViewCount() == null
                    ? 0L
                    : media.getViewCount();

            MediaDto dto = MediaDto.builder()
                    .id(media.getId()).tab(media.getTab())
                    .youtubeId(media.getYoutubeId())
                    .provider(media.effectiveProvider()).providerPostId(media.getProviderPostId()).sourceUrl(media.getSourceUrl())
                    .videoUrl(media.getVideoUrl()).coverUrl(media.getCoverUrl())
                    .channelId(media.getChannelId())
                    .subsection(media.getSubsection())
                    .title(media.getMediaTitle())
                    .views(media.isSocial() ? null : views)
                    .viewCountFmt(media.isSocial() ? "" : numberFormat.format(views))
                    .duration(media.getMediaDur())
                    .description(visibleDescription(media.getDescription()))
                    .artistNames(media.getArtistNames())
                    .build();

            for (Artist artist : media.getArtists()) {
                Long artistId = artist.getArtistId();

                if (artistId == null) {
                    continue;
                }

                List<MediaDto> artistMedia =
                        result.computeIfAbsent(
                                artistId,
                                key -> new ArrayList<>()
                        );

                if (artistMedia.size() < limit) {
                    artistMedia.add(dto);
                }
            }
        }

        return result;
    }

    private MediaDto toDetailDto(Media media) {
        MediaDto dto = toDto(media);
        Set<Long> unitIds = media.getUnitIds();
        if (unitIds == null || unitIds.isEmpty()) {
            dto.setUnitIds(Set.of());
        } else {
            Set<Long> sorted = unitIds.stream().filter(Objects::nonNull).sorted()
                    .collect(Collectors.toCollection(LinkedHashSet::new));
            dto.setUnitIds(Collections.unmodifiableSet(sorted));
        }
        return dto;
    }

    private void assignUnitIds(Media media, Set<Long> requested) {
        if (requested == null) return;
        Set<Long> candidate = requested.stream().filter(id -> id != null && id > 0)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> valid = candidate.isEmpty() ? Set.of() : unitRepository.findAllById(candidate).stream()
                .map(Unit::getUnitId).sorted().collect(Collectors.toCollection(LinkedHashSet::new));
        Set<Long> current = media.getUnitIds();
        if (current == null) {
            media.setUnitIds(new LinkedHashSet<>(valid));
            return;
        }
        if (!current.equals(valid)) {
            current.clear();
            current.addAll(valid);
        }
    }

    private MediaDto toDto(Media m) {
        long views=m.getViewCount()!=null?m.getViewCount():0L;
        MediaDto dto = MediaDto.builder().id(m.getId()).tab(m.getTab()).youtubeId(m.getYoutubeId()).channelId(m.getChannelId())
                .provider(m.effectiveProvider()).providerPostId(m.getProviderPostId()).sourceUrl(m.getSourceUrl())
                .videoUrl(m.getVideoUrl()).coverUrl(m.getCoverUrl())
                .subsection(m.getSubsection())
                .adminClassified(m.isAdminClassified())
                .title(m.getMediaTitle()).duration(m.getMediaDur()).views(m.isSocial() ? null : views)
                .viewCountFmt(m.isSocial() ? "" : NumberFormat.getInstance().format(views)).description(visibleDescription(m.getDescription()))
                .artistNames(m.getArtistNames()).publishedOn(m.getPublishedOn()==null?"":m.getPublishedOn().toString()).build();
        if (!m.isSocial() && !m.isAdminClassified()) localCatalog.applyTabOverride(dto);
        dto.setTab(visibleTab(dto.getTab(), dto.getTitle(), m.isAdminClassified() || m.getSubsection() != null));
        return dto;
    }

    /** 이미 속탭까지 정한 티저·하라메 등은 제목 끝이 MV가 아니어도 저장한 탭에 표시한다. */
    private String visibleTab(String tab, String title, boolean classified) {
        String corrected = classified ? tab : MediaTabClassifier.correctMvTab(tab, title);
        return mediaNav == null ? corrected : mediaNav.place(corrected);
    }

    private String storedSubsection(String tab, String raw) {
        if (mediaNav != null) return mediaNav.storedSubsection(tab, raw);
        return MediaSubsection.storedKey(tab, raw);
    }

    private String adminSubsection(String tab, String raw) {
        if (raw == null) return null;
        if (raw.isBlank()) return "";
        String[] parts = raw.split(",");
        LinkedHashSet<String> keys = new LinkedHashSet<>();
        for (String part : parts) {
            String stored = storedSubsection(tab, part);
            if (stored != null && !stored.isBlank()) keys.add(stored);
        }
        if (keys.isEmpty()) return parts.length > 1 ? "" : storedSubsection(tab, raw.trim());
        String joined = String.join(",", keys);
        while (joined.length() > 255 && keys.size() > 1) {
            String last = "";
            for (String key : keys) last = key;
            keys.remove(last);
            joined = String.join(",", keys);
        }
        return joined.length() > 255 ? joined.substring(0, 255) : joined;
    }

    public boolean updateDetails(String youtubeId, String description, String publishedOn, String artistNames, String tab, String subsection) {
        return updateDetails(youtubeId, description, publishedOn, artistNames, tab, subsection, null);
    }

    public boolean updateDetails(String youtubeId, String description, String publishedOn, String artistNames,
                                 String tab, String subsection, String title) {
        return updateDetails(youtubeId, description, publishedOn, artistNames, tab, subsection, title, null);
    }

    public boolean updateDetails(String youtubeId, String description, String publishedOn, String artistNames,
                                 String tab, String subsection, String title, String duration) {
        return updateDetails(youtubeId, description, publishedOn, artistNames, tab, subsection, title, duration, null);
    }

    public boolean updateDetails(String youtubeId, String description, String publishedOn, String artistNames,
                                 String tab, String subsection, String title, String duration, String sourceUrl) {
        return updateDetails(youtubeId, description, publishedOn, artistNames, tab, subsection, title,
                duration, sourceUrl, null);
    }

    public boolean updateDetails(String youtubeId, String description, String publishedOn, String artistNames,
                                 String tab, String subsection, String title, String duration, String sourceUrl,
                                 Set<Long> unitIds) {
        if (youtubeId == null || youtubeId.isBlank()) return false;
        Optional<Media> existing = mediaRepository.findByYoutubeIdIgnoreCase(youtubeId.trim());
        if (existing.isEmpty()) return false;
        Media media = existing.get();
        if (media.isSocial()) {
            String nextTab = null;
            if (tab != null && !tab.isBlank() && !"all".equalsIgnoreCase(tab.strip())) {
                nextTab = mediaTab(tab);
                requireSocialTab(nextTab);
            }
            if (sourceUrl != null) media.setSourceUrl(socialSourceUrl(media.getProvider(), sourceUrl));
            if (title != null) media.setMediaTitle(socialTitle(title));
            if (duration != null) media.setMediaDur(socialDuration(duration));
            if (description != null) media.setDescription(storeAdminDescription(description));
            media.setPublishedOn(socialDate(publishedOn));
            String previousTab = media.getTab();
            if (nextTab != null) {
                media.setTab(nextTab);
                media.setAdminClassified(true);
            }
            if (subsection != null) {
                requireSocialTab(media.getTab());
                media.setSubsection(socialSubsection(media.getTab(), subsection));
            }
            else if (!Objects.equals(previousTab, media.getTab())) media.setSubsection("");
            replaceArtists(media, artistNames);
            assignUnitIds(media, unitIds);
            evictCatalog();
            return true;
        }
        if (title != null && (YoutubeIdExtractor.missingTitle(title) || title.length() > 255)) return false;
        String nextTab = mediaTab(tab);
        if (title != null) media.setMediaTitle(title.strip());
        if (description != null) media.setDescription(storeAdminDescription(description));
        media.setPublishedOn(parseDate(publishedOn));
        replaceArtists(media, artistNames);
        if (nextTab != null) {
            media.setTab(visibleTab(nextTab, media.getMediaTitle(), true));
            media.setAdminClassified(true);
        }
        media.setSubsection(adminSubsection(media.getTab(), subsection));
        assignUnitIds(media, unitIds);
        evictCatalog();
        return true;
    }

    /** 설명·출연·날짜는 그대로 두고 탭만 옮긴다. 속탭을 비우면 전체로 둔다. */
    public boolean assignTabs(List<String> youtubeIds, String tab) {
        return assignTabs(youtubeIds, tab, null);
    }

    public boolean assignTabs(List<String> youtubeIds, String tab, String subsection) {
        String next = mediaTab(tab);
        if (next == null || youtubeIds == null || youtubeIds.isEmpty()) return false;
        boolean changed = false;
        for (String raw : youtubeIds) {
            if (raw == null || raw.isBlank()) continue;
            Optional<Media> existing = mediaRepository.findByYoutubeIdIgnoreCase(raw.trim());
            if (existing.isEmpty()) continue;
            Media row = existing.get();
            String kept;
            if (row.isSocial()) {
                if (!MediaTab.SHORTS.getKey().equals(next) || !next.equals(row.getTab()) || subsection == null) continue;
                requireSocialTab(next);
                kept = socialSubsection(next, subsection);
            } else {
                row.setTab(visibleTab(next, row.getMediaTitle(), true));
                row.setAdminClassified(true);
                kept = adminSubsection(row.getTab(), subsection == null ? row.getSubsection() : subsection);
            }
            row.setSubsection(kept == null ? "" : kept);
            changed = true;
        }
        if (changed) evictCatalog();
        return changed;
    }

    private String mediaTab(String tab) {
        if (tab == null || tab.isBlank()) return null;
        String key = tab.trim().toLowerCase(Locale.ROOT);
        if (mediaNav != null && mediaNav.hasTab(key)) return key;
        for (MediaTab candidate : MediaTab.values()) {
            if (candidate.getKey().equals(key)) return candidate.getKey();
        }
        return null;
    }

    @Transactional(readOnly = true)
    public List<MediaDto> byArtist(Long artistId, int limit) {
        if (artistId == null || limit < 1) return List.of();
        return mediaRepository.findDistinctByArtists_ArtistIdOrderBySortOrderAscIdAsc(artistId,
                PageRequest.of(0, Math.min(limit, 5))).stream().map(this::toDto).toList();
    }

    private static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim();
        if (value.length() >= 10 && value.charAt(4) == '.') value = value.substring(0, 10).replace('.', '-');
        try { return LocalDate.parse(value.length() >= 10 ? value.substring(0, 10) : value); }
        catch (DateTimeParseException ex) { return null; }
    }

    /** 관리자가 저장한 설명만 화면에 보인다. 유튜브에서 받아 둔 문장은 비워 둔다. */
    private static final String ADMIN_DESCRIPTION = "\u200b";

    private static String visibleDescription(String raw) {
        if (raw == null || !raw.startsWith(ADMIN_DESCRIPTION)) return "";
        return raw.substring(ADMIN_DESCRIPTION.length());
    }

    private static String storeAdminDescription(String description) {
        String text = truncateDescription(description);
        if (text.isBlank()) return "";
        return text.startsWith(ADMIN_DESCRIPTION) ? text : ADMIN_DESCRIPTION + text;
    }

    /** TEXT 컬럼 한도 안에서 저장 (유튜브 설명이 매우 긴 경우 대비) */
    private static String truncateDescription(String description) {
        if (description == null || description.isBlank()) return "";
        String trimmed = description.trim();
        final int max = 60_000;
        return trimmed.length() <= max ? trimmed : trimmed.substring(0, max);
    }
}
