package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.entity.MediaRemoval;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeOembedClient;
import com.example.triplesweb.media.LocalMediaCatalog;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaHashtags;
import com.example.triplesweb.media.MediaProvider;
import com.example.triplesweb.media.SocialMediaLinks;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.media.MediaTabClassifier;
import com.example.triplesweb.repository.MediaRepository;
import com.example.triplesweb.repository.MediaRemovalRepository;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.util.ISODuration;
import com.example.triplesweb.util.MediaOrdering;
import com.example.triplesweb.util.YoutubeIdExtractor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.text.NumberFormat;
import java.time.LocalDate;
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
    private MediaShortsPolicy shortsPolicy;

    @Value("${youtube.channel.id:UCJnL-TBcsYrF2SLs7tmiC8Q}")
    private String officialChannelId;

    @Value("${youtube.mv.playlist-id:PLZlIsCBsz6M2cLA3F93I-snMa0sjAjAeY}")
    private String mvPlaylistId;

    @Transactional(readOnly = true)
    public List<MediaDto> pageByTab(String tab, int page, int size) {
        if (usesAdjustedTabs(tab)) {
            return allByTab(tab).stream().skip((long) Math.max(0, page - 1) * size).limit(size).toList();
        }
        return mediaRepository.findByTabOrderBySortOrderAscIdAsc(tab, PageRequest.of(Math.max(0,page-1),size)).map(this::toDto).getContent();
    }
    @Transactional(readOnly = true)
    public Optional<MediaDto> findOne(MediaTab tab, String youtubeId) {
        if (localCatalog.isHidden(youtubeId)) return Optional.empty();
        Optional<MediaDto> found = mediaRepository.findByTabAndYoutubeIdIgnoreCase(tab.getKey(),youtubeId).map(this::toDto);
        if (found.isPresent()) return found;
        return mediaRepository.findByYoutubeIdIgnoreCase(youtubeId).map(this::toDto)
                .or(() -> localCatalog.findOne(youtubeId)
                        .filter(video -> !removals.existsById(removalKey(youtubeId))));
    }
    @Transactional(readOnly = true)
    public List<MediaDto> related(MediaTab tab, String excludeId, int limit) {
        if (usesAdjustedTabs(tab.getKey())) {
            return allByTab(tab.getKey()).stream().filter(video -> !excludeId.equalsIgnoreCase(video.getMediaKey()))
                    .limit(limit).toList();
        }
        return mediaRepository.findByTabOrderBySortOrderAscIdAsc(tab.getKey()).stream().map(this::toDto)
                .filter(video -> !excludeId.equalsIgnoreCase(video.getMediaKey())).limit(limit).toList();
    }
    private record TabIndex(List<MediaDto> source, Map<String, List<MediaDto>> byTab) {}

    private volatile TabIndex tabIndex;

    @Transactional(propagation = Propagation.SUPPORTS)
    public List<MediaDto> allByTab(String tab) {
        if (Arrays.stream(MediaTab.values()).noneMatch(value -> value.getKey().equals(tab))) return loadTab(tab);
        List<MediaDto> all = cachedAll();
        return tabMap(all).getOrDefault(tab, List.of());
    }

    /** 앱 시작 직후 카탈로그 전체와 탭별 인덱스를 미리 채워 첫 방문자가 계산을 기다리지 않게 한다. */
    @Transactional(propagation = Propagation.SUPPORTS)
    public void warmCatalog() {
        tabMap(cachedAll());
    }

    private Map<String, List<MediaDto>> tabMap(List<MediaDto> all) {
        TabIndex current = tabIndex;
        if (current != null && current.source() == all) return current.byTab();
        Map<String, List<MediaDto>> grouped = new LinkedHashMap<>();
        for (MediaDto video : all) {
            if (video.getTab() == null) continue;
            grouped.computeIfAbsent(video.getTab(), ignored -> new ArrayList<>()).add(video);
        }
        Map<String, List<MediaDto>> immutable = new LinkedHashMap<>();
        for (var entry : grouped.entrySet()) {
            immutable.put(entry.getKey(), List.copyOf(entry.getValue()));
        }
        Map<String, List<MediaDto>> snapshot = Map.copyOf(immutable);
        tabIndex = new TabIndex(all, snapshot);
        return snapshot;
    }

    /** 화면에 붙이기 전에 캐시된 행을 복사한다. 배지처럼 요청마다 다는 값은 원본을 건드리지 않는다. */
    public List<MediaDto> detach(List<MediaDto> source) {
        if (source == null || source.isEmpty()) return List.of();
        return copyAll(source);
    }

    private List<MediaDto> loadTab(String tab) {
        List<Media> candidates = MediaTab.BEHIND.getKey().equals(tab)
                ? mediaRepository.findAllWithArtistsByTabs(List.of(MediaTab.MV.getKey(), tab))
                : mediaRepository.findAllWithArtistsByTab(tab);
        return candidates.stream().map(this::toDto)
                .filter(video -> tab.equals(video.getTab())).toList();
    }
    @Transactional(readOnly = true)
    public int totalByTab(String tab) {
        return usesAdjustedTabs(tab) ? allByTab(tab).size() : (int) mediaRepository.countByTab(tab);
    }

    private boolean usesAdjustedTabs(String tab) {
        return MediaTab.MV.getKey().equals(tab) || MediaTab.BEHIND.getKey().equals(tab) || localCatalog.affectsTab(tab);
    }

    @Transactional(propagation = Propagation.SUPPORTS)
    public List<MediaDto> listAll() {
        return cachedAll();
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
                dto = listingRow(id, (String) row[1], string(row[2]), string(row[3]), string(row[4]),
                        row[5] instanceof Number number ? number.longValue() : 0L,
                        MediaOrdering.localDate(row[6]),
                        string(row[7]), catalogSubsection(row[8]), Boolean.TRUE.equals(row[10]));
                dto.setProvider((MediaProvider) row[11]);
                dto.setProviderPostId((String) row[12]);
                dto.setSourceUrl((String) row[13]);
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
            if (!video.isAdminClassified()) localCatalog.applyTabOverride(video);
            video.setTab(visibleTab(video.getTab(), video.getTitle(), video.isAdminClassified()));
        }
        applyAdminDescriptions(byId);
        List<MediaDto> merged = localCatalog.appendMissing(List.copyOf(byId.values()));
        Set<String> removed = removals.findRemovedYoutubeIds();
        return merged.stream().filter(video -> video.isSocial() || !removed.contains(removalKey(video.getYoutubeId()))).toList();
    }

    private void applyAdminDescriptions(Map<Long, MediaDto> byId) {
        for (Object[] row : mediaRepository.findAdminDescriptions(ADMIN_DESCRIPTION)) {
            MediaDto video = byId.get(((Number) row[2]).longValue());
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
                .provider(source.getProvider())
                .providerPostId(source.getProviderPostId())
                .sourceUrl(source.getSourceUrl())
                .channelId(source.getChannelId())
                .subsection(source.getSubsection())
                .adminClassified(source.isAdminClassified())
                .title(source.getTitle())
                .views(source.getViews())
                .viewCountFmt(source.getViewCountFmt())
                .duration(source.getDuration())
                .description(source.getDescription())
                .artistNames(source.getArtistNames())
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
        if(dto==null || dto.getYoutubeId()==null || dto.getYoutubeId().isBlank()) return;
        String ytId=dto.getYoutubeId().trim();
        String storedTab = mediaTab(tab);
        if (storedTab == null) storedTab = MediaTabClassifier.tabFor(dto.getTitle());
        storedTab = visibleTab(storedTab, dto.getTitle(), true);
        Media entity = mediaRepository.findByYoutubeIdIgnoreCase(ytId)
                .orElseGet(() -> Media.builder().youtubeId(ytId).build());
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
        removals.deleteById(removalKey(ytId));
        mediaRepository.save(entity);
        evictCatalog();
    }

    public boolean remove(String youtubeId) {
        if (youtubeId == null || youtubeId.isBlank()) return false;
        String id = youtubeId.trim();
        Optional<Media> existing = mediaRepository.findByYoutubeIdIgnoreCase(id);
        if (existing.isEmpty() && localCatalog.findOne(id).isEmpty()) return false;
        removals.save(new MediaRemoval(removalKey(id)));
        existing.ifPresent(mediaRepository::delete);
        evictCatalog();
        return true;
    }

    @Transactional(readOnly = true)
    public Optional<MediaDto> findSocial(long id) {
        return mediaRepository.findById(id).filter(item -> item.getProvider() != MediaProvider.YOUTUBE).map(this::toDto);
    }

    @Transactional(readOnly = true)
    public List<MediaDto> socialPlaylistItems(Collection<Long> ids) {
        return ids.isEmpty() ? List.of() : mediaRepository.findByIdInAndProviderNot(ids, MediaProvider.YOUTUBE)
                .stream().map(this::toDto).toList();
    }

    public void saveSocial(Long id, SocialMediaLinks.Post post, MediaDto form, String artistNames) {
        String tab = MediaTab.SHORTS.getKey();
        if (mediaNav != null && !mediaNav.hasTab(tab)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Shorts & 릴스 탭을 먼저 활성화해 주세요.");
        }
        String title = form.getTitle() == null ? "" : form.getTitle().trim();
        if (title.isEmpty() || title.length() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "영상 제목을 1~200자 사이로 입력해 주세요.");
        }
        String duration = form.getDuration() == null ? "" : form.getDuration().trim();
        Integer seconds = duration.matches("[0-9]{1,2}:[0-5][0-9]") ? MediaOrdering.durationSeconds(duration) : null;
        if (!duration.isEmpty() && (seconds == null || seconds <= 0)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "길이는 분:초 형식으로 입력해 주세요.");
        }
        LocalDate date = null;
        if (form.getPublishedOn() != null && !form.getPublishedOn().isBlank()) {
            try {
                date = LocalDate.parse(form.getPublishedOn());
            } catch (DateTimeParseException ex) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "공개일을 확인해 주세요.");
            }
        }
        String subsection = adminSubsection(tab, form.getSubsection());
        if (form.getSubsection() != null && !form.getSubsection().isBlank() && subsection == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "선택한 속탭을 다시 확인해 주세요.");
        }
        Media row = id == null
                ? Media.builder().provider(post.provider()).sortOrder(mediaRepository.minSortOrder(tab) - 1).build()
                : mediaRepository.findReviewRowForUpdate(id).filter(item -> item.getProvider() == post.provider())
                        .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "영상을 찾을 수 없습니다."));
        mediaRepository.findByProviderAndProviderPostId(post.provider(), post.id())
                .filter(other -> !Objects.equals(other.getId(), row.getId())).ifPresent(other -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 등록된 영상입니다.");
                });
        row.setProviderPostId(post.id());
        row.setSourceUrl(post.url());
        row.setTab(tab);
        row.setAdminClassified(true);
        row.setMediaTitle(title);
        row.setMediaDur(duration);
        row.setDescription(storeAdminDescription(form.getDescription()));
        row.setPublishedOn(date);
        row.setSubsection(subsection == null ? "" : subsection);
        replaceArtists(row, artistNames);
        try {
            mediaRepository.saveAndFlush(row);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "이미 등록된 영상입니다.", ex);
        }
        evictCatalog();
    }

    public boolean removeSocial(long id) {
        var row = mediaRepository.findReviewRowForUpdate(id).filter(item -> item.getProvider() != MediaProvider.YOUTUBE);
        if (row.isEmpty()) return false;
        mediaRepository.delete(row.get());
        evictCatalog();
        return true;
    }

    private static String removalKey(String youtubeId) {
        return youtubeId.toLowerCase(Locale.ROOT);
    }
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
        try {
            var oe = oembed.fetch("https://www.youtube.com/watch?v=" + id);
            if (oe != null) {
                if (oe.getTitle() != null && !oe.getTitle().isBlank()) {
                    res.put("title", oe.getTitle());
                    resolved = true;
                }
                if (oe.getThumbnail_url() != null && !oe.getThumbnail_url().isBlank()) {
                    res.put("thumbnail", oe.getThumbnail_url());
                }
            }
        } catch (RuntimeException ignored) {
        }
        try {
            var vr = yt.fetchVideo(id);
            if (vr != null && vr.getItems() != null && vr.getItems().length > 0) {
                var item = vr.getItems()[0];
                if (item.getSnippet() != null) {
                    if (item.getSnippet().getTitle() != null && !item.getSnippet().getTitle().isBlank()) {
                        res.put("title", item.getSnippet().getTitle());
                        resolved = true;
                    }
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
        } catch (RuntimeException ignored) {
        }
        res.put("ok", resolved);
        if (!resolved) res.put("error", "영상 정보를 가져오지 못했습니다.");
        return res;
    }
    public void registerMedia(String tab,MediaDto form) { registerMedia(tab,form,form==null?"":form.getArtistNames()); }
    public void registerMedia(String tab,MediaDto form,String artistNames) {
        if(form==null||form.getYoutubeId()==null||form.getYoutubeId().isBlank()) return;
        String rawId=form.getYoutubeId().trim(); String ytId=YoutubeIdExtractor.extract(rawId); if(ytId==null||ytId.isBlank()) ytId="Unknown";
        String title=form.getTitle()==null?"":form.getTitle().trim(); String dur=form.getDuration()==null?"":form.getDuration().trim();
        long views=form.getViews()!=null?form.getViews():0L; String description=form.getDescription()==null?"":form.getDescription().trim();
        String publishedOn=form.getPublishedOn()==null?"":form.getPublishedOn().trim();
        boolean needsInfo = title.isBlank() || dur.isBlank() || "03:00".equals(dur) || publishedOn.isBlank() || views == 0L;
        if (ytId.matches("^[a-zA-Z0-9_-]{11}$") && needsInfo) try {
            Map<String,Object> info=makeYoutubeInfo(ytId);
            if (Boolean.TRUE.equals(info.get("ok"))) {
                if(title.isBlank()&&info.get("title")!=null)title=info.get("title").toString();
                Object duration = info.get("duration");
                if((dur.isBlank()||"03:00".equals(dur))&&duration!=null&&!duration.toString().isBlank())dur=duration.toString();
                if(views==0&&info.get("views")!=null)views=Long.parseLong(info.get("views").toString());
                if(publishedOn.isBlank()&&info.get("publishedOn")!=null)publishedOn=info.get("publishedOn").toString();
            }
        } catch(RuntimeException ignored) {}
        MediaDto dto=MediaDto.builder().youtubeId(ytId).title(title).duration(dur).views(views).viewCountFmt(NumberFormat.getInstance().format(views)).description(description).artistNames(artistNames==null?"":artistNames).publishedOn(publishedOn).subsection(form.getSubsection()).build();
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
        current.clear();
        current.addAll(next);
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
                    .id(media.getId())
                    .tab(media.getTab())
                    .youtubeId(media.getYoutubeId())
                    .provider(media.getProvider())
                    .providerPostId(media.getProviderPostId())
                    .sourceUrl(media.getSourceUrl())
                    .channelId(media.getChannelId())
                    .subsection(media.getSubsection())
                    .title(media.getMediaTitle())
                    .views(media.getProvider() == MediaProvider.YOUTUBE ? views : null)
                    .viewCountFmt(media.getProvider() == MediaProvider.YOUTUBE ? numberFormat.format(views) : "")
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

    private MediaDto toDto(Media m) {
        long views=m.getViewCount()!=null?m.getViewCount():0L;
        MediaDto dto = MediaDto.builder().id(m.getId()).tab(m.getTab()).youtubeId(m.getYoutubeId()).channelId(m.getChannelId())
                .provider(m.getProvider()).providerPostId(m.getProviderPostId()).sourceUrl(m.getSourceUrl())
                .subsection(m.getSubsection())
                .adminClassified(m.isAdminClassified())
                .title(m.getMediaTitle()).duration(m.getMediaDur()).views(views)
                .viewCountFmt(NumberFormat.getInstance().format(views)).description(visibleDescription(m.getDescription()))
                .artistNames(m.getArtistNames()).publishedOn(m.getPublishedOn()==null?"":m.getPublishedOn().toString()).build();
        if (dto.isSocial()) {
            dto.setViews(null);
            dto.setViewCountFmt("");
        }
        if (!m.isAdminClassified()) localCatalog.applyTabOverride(dto);
        dto.setTab(visibleTab(dto.getTab(), dto.getTitle(), m.isAdminClassified()));
        return dto;
    }

    private String visibleTab(String tab, String title, boolean adminClassified) {
        String corrected = adminClassified ? tab : MediaTabClassifier.correctMvTab(tab, title);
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

    public int reclassifyStoredTabs() {
        List<String> fetched = null;
        if (mvPlaylistId != null && !mvPlaylistId.isBlank() && yt.hasApiKey()) {
            fetched = yt.listUploadedVideoIds(mvPlaylistId.trim(), 0);
        }
        boolean enforceMvPlaylist = fetched != null;
        Set<String> mvIds = new LinkedHashSet<>();
        if (enforceMvPlaylist) {
            for (String id : fetched) {
                if (id != null && !id.isBlank()) mvIds.add(id);
            }
        }
        Set<String> shortsIds = shortsFormatIds();
        Set<String> externalMemberTags = MediaHashtags.externalMemberTags(artistRepository.findAll());
        String external = MediaTab.EXTERNAL.getKey();
        List<Media> all = mediaRepository.findAll();
        var promotions = all.stream().filter(row -> !row.isAdminClassified()
                        && !MediaNavService.POOL.equals(row.getTab()) && !MediaTab.SHORTS.getKey().equals(row.getTab())
                        && inShortsFormat(shortsIds, row.getYoutubeId()))
                .toList();
        Set<String> approvedShorts = promotions.isEmpty() ? Set.of()
                : shortsPolicy.approvedPromotions(promotions, externalMemberTags);
        int changed = 0;
        for (Media media : all) {
            if (media.isAdminClassified() || MediaNavService.POOL.equals(media.getTab())) continue;
            if (inShortsFormat(shortsIds, media.getYoutubeId())) {
                if ((MediaTab.SHORTS.getKey().equals(media.getTab()) || approvedShorts.contains(media.getYoutubeId()))
                        && preferShorts(media)) changed++;
                continue;
            }
            String member = MediaSubsection.memberKey(media.getChannelId());
            if (member != null) {
                if (MediaTab.SHORTS.getKey().equals(media.getTab())) continue;
                if (!external.equals(media.getTab())
                        && !MediaHashtags.qualifiesExternal(media.getMediaTitle(), media.getDescription(), externalMemberTags)) continue;
                if ("".equals(media.getSubsection())) {
                    if (!MediaTab.EXTERNAL.getKey().equals(media.getTab())) {
                        media.setTab(MediaTab.EXTERNAL.getKey());
                        changed++;
                    }
                    continue;
                }
                boolean rowChanged = false;
                if (!MediaTab.EXTERNAL.getKey().equals(media.getTab())) {
                    media.setTab(MediaTab.EXTERNAL.getKey());
                    rowChanged = true;
                }
                String stored = member;
                if (mediaNav != null && mediaNav.state().ready()) {
                    stored = mediaNav.storedSubsection(MediaTab.EXTERNAL.getKey(), member);
                }
                if (stored == null) {
                    if (media.getSubsection() != null) {
                        media.setSubsection(null);
                        rowChanged = true;
                    }
                } else if (!stored.equals(media.getSubsection())) {
                    media.setSubsection(stored);
                    rowChanged = true;
                }
                if (rowChanged) changed++;
                continue;
            }
            if (media.isCuratedTab() || MediaTab.SHORTS.getKey().equals(media.getTab())) continue;
            boolean official = MediaTabClassifier.legacyOfficial(media.getChannelId(), officialChannelId);
            boolean musicShow = !official && MediaTabClassifier.isMusicShow(media.getMediaTitle())
                    && !MediaTabClassifier.isFancam(media.getMediaTitle());
            boolean inMv = enforceMvPlaylist && containsMvId(mvIds, media.getYoutubeId());
            boolean namuExternal = MediaTab.EXTERNAL.getKey().equals(media.getTab());
            String next = !enforceMvPlaylist && MediaTab.MV.getKey().equals(media.getTab())
                    ? MediaTabClassifier.correctMvTab(media.getTab(), media.getMediaTitle())
                    : MediaTabClassifier.tabFor(
                    media.getMediaTitle(), media.getMediaDur(), official, musicShow,
                    inMv, namuExternal, false);
            String placed = mediaNav == null ? next : mediaNav.place(next);
            if (placed.equals(media.getTab())) continue;
            if (external.equals(placed)
                    && !MediaHashtags.qualifiesExternal(media.getMediaTitle(), media.getDescription(), externalMemberTags)) continue;
            media.setTab(placed);
            if (MediaNavService.POOL.equals(placed)) media.setSubsection(null);
            changed++;
        }
        if (changed > 0) evictCatalog();
        return changed;
    }

    /** 쇼츠 목록은 멤버 채널·제목·MV 규칙보다 먼저 적용한다. */
    private Set<String> shortsFormatIds() {
        if (yt == null || !yt.hasApiKey()) return Set.of();
        Set<String> ids = new LinkedHashSet<>();
        List<String> channels = new ArrayList<>();
        if (officialChannelId != null && !officialChannelId.isBlank()) channels.add(officialChannelId.trim());
        channels.add(MediaSubsection.CHAEYEON_CHANNEL);
        channels.add(MediaSubsection.HAYEON_CHANNEL);
        for (String channel : channels) {
            List<String> found = yt.listUploadFormatVideoIds(channel, true, 0);
            if (found == null) continue;
            for (String id : found) {
                if (id != null && !id.isBlank()) ids.add(id);
            }
        }
        return ids;
    }

    private static boolean inShortsFormat(Set<String> shortsIds, String youtubeId) {
        return youtubeId != null && shortsIds.contains(youtubeId);
    }

    /** 쇼츠 형식이면 저장된 탭과 채연·하연 속탭보다 쇼츠 탭을 우선한다. */
    private static boolean preferShorts(Media media) {
        boolean rowChanged = false;
        if (!MediaTab.SHORTS.getKey().equals(media.getTab())) {
            media.setTab(MediaTab.SHORTS.getKey());
            rowChanged = true;
            if (media.getSubsection() != null) media.setSubsection(null);
        } else if (memberSubsection(media.getSubsection())) {
            media.setSubsection(null);
            rowChanged = true;
        }
        return rowChanged;
    }

    private static boolean memberSubsection(String subsection) {
        return "chaeyeon".equals(subsection) || "hayeon".equals(subsection);
    }

    /**
     * 쇼츠 목록에 없는 기존 영상도 썸네일이 쇼츠 형식이면 Shorts 탭으로 보낸다.
     * 이미지 조회는 요청 처리와 분리하고, 바뀐 행만 저장한다.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int promoteThumbnailShorts() {
        if (yt == null) return 0;
        var candidates = mediaRepository.findAll().stream().filter(MediaService::thumbnailCandidate)
                .filter(media -> yt.shortsThumbnail(media.getYoutubeId())).toList();
        if (candidates.isEmpty()) return 0;
        Set<String> approved = shortsPolicy.approvedPromotions(candidates,
                MediaHashtags.externalMemberTags(artistRepository.findAll()));
        List<Media> changed = candidates.stream().filter(media -> approved.contains(media.getYoutubeId()))
                .filter(MediaService::preferShorts).toList();
        if (changed.isEmpty()) return 0;
        mediaRepository.saveAll(changed);
        evictCatalog();
        return changed.size();
    }

    private static boolean thumbnailCandidate(Media media) {
        if (media == null || media.getYoutubeId() == null || media.getYoutubeId().isBlank()) return false;
        if (media.isAdminClassified()) return false;
        if (MediaNavService.POOL.equals(media.getTab()) || MediaTab.SHORTS.getKey().equals(media.getTab())) return false;
        Integer seconds = MediaOrdering.durationSeconds(media.getMediaDur());
        return seconds == null || (seconds > 0 && seconds < 180);
    }

    /**
     * 속탭이 비어 있는 기존 영상을 분류 기준에 맞춰 넣고, 그 속탭이 없으면 만든다.
     * 전체를 저장한 영상과 이미 속탭이 있는 영상은 그대로 둔다. 한 번만 실행한다.
     */
    public int classifyInitializedSubsections() {
        if (mediaNav == null || !mediaNav.state().ready() || mediaNav.subsectionsClassified()) return 0;
        int changed = 0;
        for (Media media : mediaRepository.findAll()) {
            if (media.isAdminClassified() || media.getSubsection() != null || MediaNavService.POOL.equals(media.getTab())) continue;
            String key = MediaSubsection.automaticKey(
                    media.getTab(), media.getMediaTitle(), media.getChannelId(), media.getPublishedOn());
            if (key == null) continue;
            String stored = mediaNav.ensureClassificationSubsection(media.getTab(), key);
            if (stored == null) continue;
            media.setSubsection(stored);
            changed++;
        }
        mediaNav.markSubsectionsClassified();
        if (changed > 0) evictCatalog();
        return changed;
    }

    private static boolean containsMvId(Set<String> mvIds, String youtubeId) {
        if (youtubeId == null || youtubeId.isBlank() || mvIds == null || mvIds.isEmpty()) return false;
        if (mvIds.contains(youtubeId)) return true;
        return mvIds.contains(youtubeId.toLowerCase(Locale.ROOT));
    }

    public boolean updateDetails(String youtubeId, String description, String publishedOn, String artistNames, String tab, String subsection) {
        if (youtubeId == null || youtubeId.isBlank()) return false;
        Optional<Media> existing = mediaRepository.findByYoutubeIdIgnoreCase(youtubeId.trim());
        if (existing.isEmpty()) return false;
        Media media = existing.get();
        String nextTab = mediaTab(tab);
        media.setDescription(storeAdminDescription(description));
        media.setPublishedOn(parseDate(publishedOn));
        replaceArtists(media, artistNames);
        if (nextTab != null) {
            media.setTab(visibleTab(nextTab, media.getMediaTitle(), true));
            media.setAdminClassified(true);
        }
        media.setSubsection(adminSubsection(media.getTab(), subsection));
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
            row.setTab(visibleTab(next, row.getMediaTitle(), true));
            row.setAdminClassified(true);
            String kept = adminSubsection(row.getTab(), subsection == null ? row.getSubsection() : subsection);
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
