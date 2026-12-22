package com.example.triplesweb.controller;

import com.example.triplesweb.dto.ChemistryDto;
import com.example.triplesweb.dto.ChemistryGroupDto;
import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Schedule;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaCastNames;
import com.example.triplesweb.media.MediaRecommendations;
import com.example.triplesweb.media.MediaViewerProfile;
import com.example.triplesweb.media.MediaSignalEra;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.MediaProvider;
import com.example.triplesweb.media.SocialMediaLinks;
import com.example.triplesweb.media.FileStorageException;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.media.MediaTabClassifier;
import com.example.triplesweb.repository.AlbumRepository;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.ScheduleRepository;
import com.example.triplesweb.service.SocialMediaUploadFiles;
import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.ArtistSnapshotService;
import com.example.triplesweb.service.ChemistryGroupService;
import com.example.triplesweb.service.ChemistryService;
import com.example.triplesweb.service.MediaChannelSyncService;
import com.example.triplesweb.service.MediaGroupCast;
import com.example.triplesweb.service.MediaNavService;
import com.example.triplesweb.service.MediaService;
import com.example.triplesweb.service.MediaViewCountService;
import com.example.triplesweb.service.MediaYoutubeCastService;
import com.example.triplesweb.service.UnitService;
import com.example.triplesweb.util.ImageUrls;
import com.example.triplesweb.util.MediaOrdering;
import com.example.triplesweb.util.MediaSearch;
import com.example.triplesweb.util.MemberTextLinks;
import com.example.triplesweb.util.MemberPortraitOptions;
import com.example.triplesweb.util.MemberSetCatalogJson;
import com.example.triplesweb.util.YoutubeIdExtractor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.dao.DataAccessException;
import org.springframework.http.ResponseEntity;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.transaction.TransactionException;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.Locale;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Controller
@RequiredArgsConstructor
@Slf4j
public class MediaArchiveController {
    private static final String MISSING_TITLE = "제목을 가져오지 못했습니다. 제목을 직접 입력하세요.";
    private static final String LONG_TITLE = "제목을 255자 이내로 입력하세요.";
    private static final int PAGE_SIZE = 24;
    private static final int FIVE_COLUMN_PAGE_SIZE = 30;
    private static final int SHORTS_PREVIEW = 5;

    private final MediaService media;
    private final MediaViewCountService mediaViewCounts;
    private final MediaYoutubeCastService youtubeCast;
    private final MediaChannelSyncService youtubeSync;
    private final ArtistRepository artistRepository;
    private final AlbumRepository albumRepository;
    private final ObjectProvider<ArtistSnapshotService> artistSnapshot;
    private final ScheduleRepository scheduleRepository;
    private final AboutAdminAuth aboutAdminAuth;
    private final ObjectMapper objectMapper;
    private final UnitService unitService;
    private final ChemistryService chemistryService;
    private final ChemistryGroupService chemistryGroupService;
    private final MediaGroupCast groupCast;
    private final MediaCatalogCache catalogCache;
    private final MediaNavService mediaNav;
    private final SocialMediaUploadFiles socialFiles;

    private final java.util.concurrent.ConcurrentHashMap<String, SortedSplit> sortedSplitCache = new java.util.concurrent.ConcurrentHashMap<>();

    private record SortedSplit(List<MediaDto> sourceRef, List<MediaDto> longForm, List<MediaDto> shortForm) {}

    private List<Artist> loadArtists() {
        ArtistSnapshotService snapshot = artistSnapshot.getIfAvailable();
        return snapshot != null ? snapshot.findAll() : artistRepository.findAll();
    }

    @GetMapping({"/media/official", "/media"})
    public String mediaPage(@RequestParam(name = "tab", defaultValue = "all") String tab,
                            @RequestParam(name = "sort", defaultValue = "latest") String sort,
                            @RequestParam(required = false) String artist,
                            @RequestParam(required = false) List<String> members,
                            @RequestParam(required = false) String q,
                            @RequestParam(required = false) String from,
                            @RequestParam(required = false) String to,
                            @RequestParam(required = false) String kind,
                            @RequestParam(required = false) Integer go,
                            @RequestParam(required = false) String add,
                            @RequestParam(required = false) List<String> era,
                            @RequestParam(required = false) List<String> shortsCategory,
                            @RequestParam(required = false) List<String> sub,
                            @RequestParam(required = false) String partial,
                            @RequestParam(required = false) String cols,
                            @RequestParam(name = "video", required = false) String openVideo,
                            @RequestParam(name = "page", defaultValue = "1") int page,
                            HttpServletRequest request,
                            HttpServletResponse response,
                            Model model) {
        if (go != null) return mediaPageJump(go, request);
        boolean resultsPartial = fragmentRequest(partial, request);
        response.setHeader("Cache-Control", "no-store");
        model.addAttribute("mediaCatalogRevision", catalogCache.revision());
        model.addAttribute("resultsPartial", resultsPartial);
        List<MediaNavService.TabDef> navDefs = visibleTabs();
        tab = normalizeTab(tab, navDefs);
        boolean all = "all".equals(tab);
        boolean shortsTab = "shorts".equals(tab);
        String sortKey = normalizeSort(sort);
        boolean legacyShortsFilter = all && "shorts".equalsIgnoreCase(kind);
        boolean shortsOnly = shortsTab || legacyShortsFilter;
        boolean fiveColumns = !shortsOnly && "5".equals(cols);
        int pageSize = fiveColumns ? FIVE_COLUMN_PAGE_SIZE : PAGE_SIZE;
        model.addAttribute("legacyShortsFilter", legacyShortsFilter);

        boolean isAdmin = aboutAdminAuth.isAdmin(request, request.getSession(false));
        model.addAttribute("isAdmin", isAdmin);
        model.addAttribute("currentTab", tab);
        model.addAttribute("isAll", all);
        model.addAttribute("isMV", "mv".equals(tab));
        model.addAttribute("isSIGNAL", "signal".equals(tab));
        model.addAttribute("isBehind", "behind".equals(tab));
        model.addAttribute("isSecret", "secret".equals(tab));
        model.addAttribute("isShorts", shortsTab);
        model.addAttribute("isMusic", "music".equals(tab));
        model.addAttribute("isFancam", "fancam".equals(tab));
        model.addAttribute("isContents", "contents".equals(tab));
        model.addAttribute("isExternal", "external".equals(tab));
        model.addAttribute("sort", sortKey);
        model.addAttribute("sortOptions", sortOptions(sortKey));
        model.addAttribute("dateFilterLabel", "전체 기간");
        model.addAttribute("shortsOnly", shortsOnly);

        LocalDate fromDate = parseDate(from);
        LocalDate toDate = parseDate(to);
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            LocalDate swap = fromDate;
            fromDate = toDate;
            toDate = swap;
        }
        final LocalDate rangeStart = fromDate;
        final LocalDate rangeEnd = toDate;
        List<String> selectedMembers = selectedMembers(members, artist);
        boolean memberFiltered = !selectedMembers.isEmpty();
        String query = q == null ? "" : q.trim();
        boolean dateFiltered = rangeStart != null || rangeEnd != null;
        if (shortsTab && !resultsPartial) youtubeSync.importFreshShorts();
        List<Artist> artists = loadArtists();
        List<MediaDto> source = all ? media.listAll() : media.allByTab(tab);
        final String activeTab = tab;
        final List<String> eraKeys = "signal".equals(tab) ? knownSubList(navDefs, "signal", era) : List.of();
        final List<String> shortsKeys = shortsTab ? knownSubList(navDefs, "shorts", shortsCategory) : List.of();
        final List<String> subKeys = !"signal".equals(tab) && !shortsTab
                ? knownSubList(navDefs, activeTab, sub) : List.of();
        final Set<String> activeSubs = new LinkedHashSet<>();
        activeSubs.addAll(eraKeys);
        activeSubs.addAll(shortsKeys);
        activeSubs.addAll(subKeys);
        boolean unfiltered = !memberFiltered && query.isEmpty() && !dateFiltered && activeSubs.isEmpty();
        boolean useSortedCache = unfiltered && isImmutableList(source);
        List<MediaDto> longForm;
        List<MediaDto> shortForm;
        if (useSortedCache) {
            SortedSplit split = cachedSortedSplit(source, tab, all, sortKey);
            longForm = split.longForm();
            shortForm = split.shortForm();
        } else {
            List<MediaDto> filtered = new ArrayList<>(source);
            if (!all) {
                String selectedTab = tab;
                filtered.removeIf(video -> !belongsToTab(video, selectedTab));
            }
            if (memberFiltered) {
                filtered.removeIf(v -> !matchesMembers(v.getArtistNames(), selectedMembers));
            }
            if (!query.isEmpty()) {
                filtered.removeIf(v -> !MediaSearch.matches(v.getTitle(), query));
            }
            if (dateFiltered) {
                filtered.removeIf(v -> !matchesPublished(v.getPublishedOn(), rangeStart, rangeEnd));
            }
            if (!activeSubs.isEmpty()) {
                filtered.removeIf(video -> !matchesActiveSub(video, activeSubs, navDefs));
            }
            MediaOrdering.sort(filtered, sortKey);
            longForm = new ArrayList<>();
            shortForm = new ArrayList<>();
            for (MediaDto video : filtered) {
                if (shortForm(video)) shortForm.add(video);
                else longForm.add(video);
            }
        }
        MediaDto featured = null;
        List<MediaDto> recommendations = List.of();
        List<MediaDto> archive = shortsOnly ? shortForm : longForm;
        List<MediaDto> suggestions = List.of();
        int total = archive.size();
        int totalPages = Math.max(1, (int) Math.ceil(total / (double) pageSize));
        int requestedPage = Math.max(1, page);
        boolean keepPage = resultsPartial && !shortsOnly && "1".equals(request.getHeader("X-Media-Keep-Page"));
        int current = keepPage ? requestedPage : Math.min(totalPages, requestedPage);
        model.addAttribute("mediaCurrentPage", current);
        int fromIdx = (Math.min(current, totalPages) - 1) * pageSize;
        int toIdx = Math.min(fromIdx + pageSize, total);
        List<MediaDto> pageItems = total == 0 || current > totalPages ? List.of() : archive.subList(fromIdx, toIdx);
        List<MediaDto> videos = shortsOnly ? List.of() : media.detach(pageItems);
        List<MediaDto> shorts = List.of();
        if (shortsOnly) {
            shorts = media.detach(pageItems);
        } else if (all) {
            List<MediaDto> preview = shortForm;
            if (!"latest".equals(sortKey)) {
                if (useSortedCache) {
                    preview = cachedSortedSplit(source, tab, all, "latest").shortForm();
                } else {
                    preview = new ArrayList<>(shortForm);
                    MediaOrdering.sort(preview, "latest");
                }
            }
            shorts = media.detach(preview.subList(0, Math.min(SHORTS_PREVIEW, preview.size())));
        }
        List<MediaDto> shown = new ArrayList<>(videos);
        shown.addAll(shorts);
        mediaViewCounts.apply(shown);
        attachMemberBadges(shown, artists);
        applyNavLabels(shown, navDefs);
        model.addAttribute("featured", featured);
        model.addAttribute("hasFeatured", featured != null);
        model.addAttribute("recommendations", recommendations);
        model.addAttribute("hasRecommendations", !recommendations.isEmpty());
        model.addAttribute("recommendationCount", String.format("%02d", recommendations.size()));
        model.addAttribute("suggestions", suggestions);
        model.addAttribute("hasSuggestions", !suggestions.isEmpty());
        model.addAttribute("shorts", shorts);
        model.addAttribute("hasShorts", shortsOnly || !shorts.isEmpty());
        model.addAttribute("shortsPreview", all && !shortsOnly && !shorts.isEmpty());
        String edit = request.getParameter("edit");
        if (!resultsPartial && edit != null && isAdmin) {
            media.findOne(MediaTab.MV, edit).ifPresent(video ->
                    model.addAttribute("mediaEditVideoJson", catalogJson(List.of(video), true)));
        }
        List<MediaDto> catalog = new ArrayList<>(visibleCatalog(featured, recommendations, suggestions, shorts, videos));
        String openVideoId = youtubeKey(openVideo);
        if (openVideoId != null && catalog.stream().noneMatch(item -> openVideoId.equals(item.getYoutubeId()))) {
            media.findOne(MediaTab.MV, openVideoId).ifPresent(found -> {
                List<MediaDto> extra = List.of(found);
                attachMemberBadges(extra, artists);
                applyNavLabels(extra, navDefs);
                mediaViewCounts.apply(extra);
                catalog.add(found);
            });
        }
        List<MemberTextLinks.Alias> nameAliases = MemberTextLinks.aliases(artists);
        for (MediaDto item : catalog) MemberTextLinks.apply(item, nameAliases);
        if (openVideoId != null && catalog.stream().anyMatch(item -> openVideoId.equals(item.getYoutubeId()))) {
            model.addAttribute("openMediaVideo", openVideoId);
        }
        model.addAttribute("mediaCatalogJson", catalogJson(catalog, true));
        model.addAttribute("mediaPickCatalogJson", "[]");
        var emptyDateFilter = Map.of("from", "", "to", "", "hasDateFilter", false);
        model.addAttribute("pickDateFilter", emptyDateFilter);
        model.addAttribute("castDateFilter", emptyDateFilter);
        List<Map<String, Object>> unitOptions = resultsPartial ? List.of() : safeUnitOptions();
        List<ChemistryDto> chemistries = resultsPartial ? List.of() : safeChemistries();
        List<ChemistryGroupDto> chemistryGroups = resultsPartial ? List.of() : safeChemistryGroups();
        model.addAttribute("unitCheckboxOptions", unitOptions);
        model.addAttribute("unitFieldHint",
                "유닛을 고르면 소속 멤버 전원이 선택됩니다. 그 상태에서 해당 유닛의 멤버 한 명을 누르면 그 멤버만 선택됩니다.");
        model.addAttribute("chemistryNamesJson", MemberSetCatalogJson.chemistry(chemistries, chemistryGroups));
        model.addAttribute("unitRosterJson", MemberSetCatalogJson.units(unitOptions));
        model.addAttribute("openMediaAdd", add != null && (add.equals("1") || add.equalsIgnoreCase("true")));
        bindPager(model, total, shortsOnly ? shorts.size() : videos.size(), current, totalPages);
        String filterQuery = mediaQuery(tab, sortKey, query, selectedMembers, rangeStart, rangeEnd, legacyShortsFilter, null);
        StringBuilder subsectionQuery = new StringBuilder();
        for (String key : eraKeys) subsectionQuery.append("&era=").append(encode(key));
        for (String key : shortsKeys) subsectionQuery.append("&shortsCategory=").append(encode(key));
        for (String key : subKeys) subsectionQuery.append("&sub=").append(encode(key));
        filterQuery += subsectionQuery;
        model.addAttribute("fiveMediaColumns", fiveColumns);
        model.addAttribute("mediaArchiveColumns", fiveColumns ? 5 : 3);
        model.addAttribute("mediaQuery", fiveColumns ? filterQuery + "&cols=5" : filterQuery);
        String requestQuery = request.getQueryString();
        model.addAttribute("mediaEditReturnTo", requestQuery == null ? "/media/official" : "/media/official?" + requestQuery);
        model.addAttribute("shortsTabHref", "/media/official?tab=shorts" + mediaQuery("", sortKey, query, selectedMembers, rangeStart, rangeEnd, false, null));
        model.addAttribute("selectedEras", eraKeys);
        model.addAttribute("selectedShorts", shortsKeys);
        model.addAttribute("selectedSubs", subKeys);
        bindNavigation(model, navDefs, tab, sortKey, query, selectedMembers, rangeStart, rangeEnd, fiveColumns,
                activeSubs);

        String fromText = rangeStart == null ? "" : rangeStart.toString();
        String toText = rangeEnd == null ? "" : rangeEnd.toString();
        model.addAttribute("from", fromText);
        model.addAttribute("to", toText);
        model.addAttribute("hasDateFilter", dateFiltered);
        model.addAttribute("selectedMembers", selectedMembers);
        model.addAttribute("hasSelectedMembers", memberFiltered);
        model.addAttribute("selectedMemberCount", selectedMembers.size());
        model.addAttribute("memberToggleLabel", MemberSetCatalogJson.toggleLabel(
                selectedMembers,
                MemberSetCatalogJson.chemistrySets(chemistries, chemistryGroups),
                MemberSetCatalogJson.unitSets(unitOptions)));
        model.addAttribute("query", query);
        model.addAttribute("hasSearchQuery", !query.isEmpty());
        model.addAttribute("memberPickerOptions", resultsPartial ? List.of() : portraitOptions(artists, selectedMembers));
        model.addAttribute("editMemberOptions", resultsPartial ? List.of() : portraitOptions(artists, List.of()));
        model.addAttribute("hasActiveFilters", memberFiltered || dateFiltered || !query.isEmpty() || !"latest".equals(sortKey) || legacyShortsFilter || !activeSubs.isEmpty());
        model.addAttribute("videos", videos);
        model.addAttribute("hasVideos", total > 0);
        model.addAttribute("total", total);
        model.addAttribute("socialVideoMaxBytes", socialFiles.maxVideoBytes());
        model.addAttribute("socialCoverMaxBytes", socialFiles.maxCoverBytes());
        return "archive/media";
    }

    // TODO: 다음 PR에서 이전 API 주소 매핑을 제거한다.
    @GetMapping(value = "/api/media/official/view-counts", produces = "application/json")
    @ResponseBody
    public List<MediaViewCountService.ViewCount> viewCounts(@RequestParam(name = "id", required = false) List<String> ids) {
        return mediaViewCounts.published(ids);
    }

    @GetMapping(value = "/api/media/official/catalog-revision", produces = "application/json")
    @ResponseBody
    public ResponseEntity<Map<String, String>> catalogRevision() {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore())
                .body(Map.of("revision", catalogCache.revision()));
    }

    @GetMapping(value = {"/api/media/official/pick-catalog", "/media/pick-catalog.json"}, produces = "application/json")
    @ResponseBody
    public String pickCatalogJson(@RequestParam(defaultValue = "false") boolean includeShorts,
                                  HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return catalogCache.getOrLoadText(includeShorts ? "pick-shorts" : "pick-long",
                () -> pickJson(includeShorts));
    }

    List<MediaDto> pickVideos(boolean includeShorts) {
        List<MediaDto> videos = new ArrayList<>();
        for (MediaDto video : media.listAll()) {
            boolean isShort = shortForm(video);
            if (isShort && !includeShorts) continue;
            MediaDto copy = MediaService.copyOf(video);
            if (isShort) copy.setTab(MediaTab.SHORTS.getKey());
            videos.add(copy);
        }
        applyNavLabels(videos, visibleTabs());
        return videos;
    }

    List<MediaDto> youtubeCastVideos() {
        return catalogCache.getOrLoad("youtube-cast",
                () -> pickVideos(true).stream().filter(video -> !video.isSocial()).toList());
    }

    Map<String, Object> castEditRow(String youtubeId) {
        return media.findOneForCastEdit(youtubeId).map(video -> {
            List<MediaDto> single = List.of(video);
            List<Artist> artists = loadArtists();
            applyNavLabels(single, visibleTabs());
            attachMemberBadges(single, artists);
            MemberTextLinks.apply(video, MemberTextLinks.aliases(artists));
            return catalogRow(video, true);
        }).orElse(null);
    }

    private String pickJson(boolean includeShorts) {
        List<MediaDto> videos = pickVideos(includeShorts);
        List<Map<String, Object>> rows = new ArrayList<>(videos.size());
        for (MediaDto video : videos) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", video.getId() == null ? 0L : video.getId());
            row.put("youtubeId", video.getYoutubeId());
            putSource(row, video);
            if (video.isSocial()) row.put("description", video.getDescription());
            row.put("tab", video.getTab());
            row.put("tabLabel", video.getTabLabel());
            row.put("subsection", catalogSubsection(video));
            row.put("subsectionLabel", video.getSubsectionLabel());
            if (MediaTab.SIGNAL.getKey().equals(video.getTab())) {
                MediaSignalEra pinned = MediaSignalEra.fromKey(video.getSubsection());
                row.put("signalEra", pinned != null ? pinned.getKey()
                        : MediaSignalEra.from(video.getPublishedOn(), video.getTitle()).getKey());
            }
            row.put("title", video.getTitle() == null ? "" : video.getTitle());
            row.put("publishedOn", video.getPublishedOn() == null ? "" : video.getPublishedOn());
            row.put("publishedLabel", video.getPublishedLabel());
            row.put("duration", video.getDuration() == null ? "" : video.getDuration());
            row.put("views", video.getViews() == null && !video.isSocial() ? Long.valueOf(0) : video.getViews());
            row.put("viewCountFmt", video.getViewCountFmt() == null ? "" : video.getViewCountFmt());
            String cast = video.getArtistNames() == null ? "" : video.getArtistNames();
            row.put("artistNames", cast);
            if (MemberPortraitOptions.coversFullLineup(splitNames(cast))) row.put("fullLineup", true);
            rows.add(row);
        }
        try {
            return objectMapper.writeValueAsString(rows).replace("<", "\\u003c");
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }

    @GetMapping(value = {"/api/media/official/recommendations", "/media/recommendations.json"}, produces = "application/json")
    @ResponseBody
    public String playlistRecommendations(@RequestParam String youtubeId,
                                          @RequestParam(defaultValue = "") String tab,
                                          @RequestParam(defaultValue = "") String history,
                                          @RequestParam(defaultValue = "") String playlist,
                                          HttpServletResponse response) {
        if (!history.isBlank() || !playlist.isBlank()) response.setHeader("Cache-Control", "private, no-store");
        if (!RECOMMENDATION_ID.matcher(youtubeId).matches() && !SocialMediaLinks.isStorageKey(youtubeId)) return "[]";
        MediaDto anchor = media.findOne(MediaTab.from(tab), youtubeId).orElse(null);
        if (anchor == null) return "[]";
        List<MediaDto> candidates = media.allByTab(anchor.getTab()).stream()
                .filter(video -> belongsToTab(video, anchor.getTab()))
                .toList();
        List<String> historyIds = recommendationIds(history);
        List<String> playlistIds = recommendationIds(playlist);
        Set<String> signalIds = new LinkedHashSet<>(historyIds);
        signalIds.addAll(playlistIds);
        MediaViewerProfile profile = signalIds.isEmpty() ? null
                : new MediaViewerProfile(historyIds, playlistIds, media.catalogByYoutubeId(signalIds));
        List<MediaDto> chosen = media.detach(MediaRecommendations.choose(anchor, candidates, profile));
        if (chosen.isEmpty()) return "[]";
        attachMemberBadges(chosen, loadArtists());
        return catalogJson(chosen, true);
    }

    private static final java.util.regex.Pattern RECOMMENDATION_ID = java.util.regex.Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final int RECOMMENDATION_SIGNAL_LIMIT = 30;

    private static List<String> recommendationIds(String value) {
        Set<String> ids = new LinkedHashSet<>();
        for (String id : value.split(",")) {
            if (RECOMMENDATION_ID.matcher(id).matches() || SocialMediaLinks.isStorageKey(id)) ids.add(id);
            if (ids.size() == RECOMMENDATION_SIGNAL_LIMIT) break;
        }
        return List.copyOf(ids);
    }

    @GetMapping(value = {"/api/media/official/youtube-members", "/media/youtube-members.json"}, produces = "application/json")
    @ResponseBody
    public List<Map<String, Object>> youtubeMembers(@RequestParam String youtubeId,
                                                    @RequestParam(defaultValue = "") String tab) {
        if (!youtubeId.matches("[A-Za-z0-9_-]{11}")) return List.of();
        MediaDto video = media.findOne(MediaTab.from(tab), youtubeId).orElse(null);
        if (video == null) return List.of();

        List<String> saved = splitNames(video.getArtistNames());
        if (MemberPortraitOptions.coversFullLineup(saved)) return List.of();
        String liveDescription = youtubeCast.description(video.getYoutubeId());
        List<String> cast = new ArrayList<>(splitNames(expandedCast(video, liveDescription)));
        Set<String> existing = new LinkedHashSet<>();
        for (String name : cast) existing.add(MediaOrdering.memberKey(MemberPortraitOptions.memberName(name)));
        for (String name : youtubeCast.findMembers(video.getYoutubeId())) {
            if (existing.add(MediaOrdering.memberKey(MemberPortraitOptions.memberName(name)))) cast.add(name);
        }
        if (cast.size() == saved.size()) return List.of();
        Set<String> savedKeys = new LinkedHashSet<>();
        for (String name : saved) savedKeys.add(MediaOrdering.memberKey(MemberPortraitOptions.memberName(name)));
        List<Map<String, Object>> badges = memberBadges(String.join(",", cast), artistRepository.findAll());
        for (Map<String, Object> badge : badges) {
            badge.put("inferred", !savedKeys.contains(
                    MediaOrdering.memberKey(MemberPortraitOptions.memberName((String) badge.get("name")))));
        }
        return badges;
    }

    @GetMapping("/media/official/{youtubeId}")
    public String mediaDetail(@PathVariable String youtubeId,
                              Model model) throws IOException {
        MediaDto video = media.findOne(MediaTab.MV, youtubeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "영상이 없습니다."));
        MediaTab videoTab = MediaTab.from(video.getTab());
        String detailTab = video.isSocial() && !blank(video.getTab()) ? video.getTab() : videoTab.getKey();
        boolean legacyCustomTab = video.isSocial() && !videoTab.getKey().equals(detailTab);
        String detailLabel = legacyCustomTab ? visibleTabs().stream()
                .filter(def -> def.key().equals(detailTab)).map(MediaNavService.TabDef::label)
                .findFirst().orElse(videoTab.getKor()) : videoTab.getKor();
        List<MediaDto> relatedVideos = legacyCustomTab
                ? media.allByTab(detailTab).stream().filter(row -> !youtubeId.equalsIgnoreCase(row.getYoutubeId()))
                        .limit(8).toList()
                : media.related(videoTab, youtubeId, 8);
        List<MediaDto> liveTargets = new ArrayList<>();
        liveTargets.add(video);
        liveTargets.addAll(relatedVideos);
        mediaViewCounts.apply(liveTargets);
        model.addAttribute("currentTab", detailTab);
        model.addAttribute("tabNameKo", detailLabel);
        model.addAttribute("shortsVideo", videoTab == MediaTab.SHORTS);
        model.addAttribute("video", video);
        model.addAttribute("related", relatedVideos);

        List<String> names = splitNames(video.getArtistNames());
        List<Schedule> relatedSchedules = names.isEmpty()
                ? List.of()
                : scheduleRepository.findDistinctByArtistNames(names);
        model.addAttribute("relatedSchedules", relatedSchedules);
        List<Artist> detailArtists = artistRepository.findAll();
        List<MemberTextLinks.Alias> nameAliases = MemberTextLinks.aliases(detailArtists);
        MemberTextLinks.apply(video, nameAliases);
        for (MediaDto relatedVideo : relatedVideos) MemberTextLinks.apply(relatedVideo, nameAliases);
        if (!video.isSocial()) attachAlbumLinks(List.of(video));
        model.addAttribute("taggedArtists", detailArtists.stream()
                .filter(a -> names.contains(a.getName()))
                .toList());
        return "archive/media_detail";
    }

    @GetMapping("/media/official/new")
    public String newMediaForm(@RequestParam(defaultValue = "mv") String tab,
                               HttpServletRequest request,
                               HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        String key = normalizeTab(tab, visibleTabs());
        if ("all".equals(key) || MediaNavService.POOL.equals(key)) key = "mv";
        return "redirect:/media/official?tab=" + key + "&add=1";
    }

    @PostMapping({"/media/official/new", "/media_new"})
    public Object createNewMedia(@ModelAttribute("form") MediaDto form,
                                 BindingResult binding,
                                 @RequestParam(value = "artistNames", required = false) List<String> artistNames,
                                 @RequestParam(required = false) String returnTo,
                                 HttpServletRequest request,
                                 HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);

        List<String> selectedArtists = artistNames == null ? List.of() : artistNames.stream()
                .filter(name -> name != null && !name.isBlank())
                .map(String::trim)
                .distinct()
                .toList();
        if (binding.hasFieldErrors("provider")) {
            return socialWriteError(HttpStatus.BAD_REQUEST, "미디어 플랫폼을 선택해 주세요.", request);
        }
        if (SocialMediaLinks.supports(form.getProvider())) {
            return ResponseEntity.badRequest().contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                    .body("릴스·TikTok은 「릴스·틱톡 업로드」 버튼으로 등록해 주세요.");
        }
        form.setVideoUrl(null);
        form.setCoverUrl(null);
        form.setProviderPostId(null);
        form.setSourceUrl(null);
        String tab = normalizeTab(form != null ? form.getTab() : "mv", visibleTabs());
        if ("all".equals(tab) || MediaNavService.POOL.equals(tab)) tab = "mv";
        String rawId = form != null && form.getYoutubeId() != null ? form.getYoutubeId() : "";
        String ytId = YoutubeIdExtractor.extract(rawId);
        if (ytId == null || ytId.isBlank() || !ytId.matches("^[a-zA-Z0-9_-]{11}$")) {
            binding.rejectValue("youtubeId", "invalid", "유효한 유튜브 ID 또는 URL을 입력하세요.");
        } else {
            form.setYoutubeId(ytId);
            boolean needsLookup = YoutubeIdExtractor.missingTitle(form.getTitle())
                    || blank(form.getDuration()) || "03:00".equals(form.getDuration())
                    || form.getViews() == null || form.getViews() == 0L
                    || blank(form.getPublishedOn());
            Map<String, Object> info = needsLookup ? media.makeYoutubeInfo(ytId) : Map.of();
            if (info == null) info = Map.of();
            if (YoutubeIdExtractor.missingTitle(form.getTitle())) {
                Object title = info.get("title");
                if (title != null && !title.toString().isBlank()) form.setTitle(title.toString());
            }
            if (blank(form.getDuration()) || "03:00".equals(form.getDuration())) {
                Object duration = info.get("duration");
                if (duration != null && !duration.toString().isBlank()) form.setDuration(duration.toString());
            }
            if (form.getViews() == null || form.getViews() == 0L) {
                Object views = info.get("views");
                if (views != null) {
                    try {
                        form.setViews(Long.parseLong(views.toString()));
                    } catch (NumberFormatException ignored) {
                        form.setViews(0L);
                    }
                }
            }
            if (blank(form.getPublishedOn())) {
                Object publishedOn = info.get("publishedOn");
                if (publishedOn != null && !publishedOn.toString().isBlank()) {
                    form.setPublishedOn(publishedOn.toString());
                }
            }
        }

        if (YoutubeIdExtractor.missingTitle(form.getTitle())) {
            binding.rejectValue("title", "required", MISSING_TITLE);
        } else if (form.getTitle().length() > 255) {
            binding.rejectValue("title", "length", LONG_TITLE);
        }

        if (binding.hasErrors()) {
            String message = firstBindingMessage(binding, "영상을 등록하지 못했습니다.");
            if (wantsAjax(request)) {
                return invalidMedia(message);
            }
            return "redirect:/media/official?tab=" + tab + "&add=1";
        }

        media.registerMedia(tab, form, String.join(",", selectedArtists));
        if (wantsAjax(request)) return org.springframework.http.ResponseEntity.noContent().build();
        return "redirect:" + (isMediaListLocation(returnTo) ? returnTo : "/media/official?tab=" + tab);
    }

    @PostMapping(value = "/media/official/social/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseBody
    public ResponseEntity<String> uploadSocial(@ModelAttribute MediaDto form, BindingResult binding,
                                               @RequestParam(required = false) MultipartFile video,
                                               @RequestParam(required = false) MultipartFile cover,
                                               @RequestParam(required = false) List<String> artistNames,
                                               HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        form.setVideoUrl(null);
        form.setCoverUrl(null);
        form.setYoutubeId(null);
        form.setProviderPostId(null);
        form.setViews(null);
        form.setViewCountFmt(null);
        String tab = form.getTab() == null || form.getTab().isBlank()
                ? MediaTab.SHORTS.getKey() : form.getTab().strip().toLowerCase(Locale.ROOT);
        if (!MediaTab.SHORTS.getKey().equals(tab)) {
            return invalidMedia("릴스·틱톡은 Shorts & 릴스 탭에만 올릴 수 있습니다.");
        }
        form.setTab(tab);
        form.setDescription(null);
        if (binding.hasErrors() || !SocialMediaLinks.supports(form.getProvider())) {
            return invalidMedia("TikTok 또는 Instagram 릴스를 선택해 주세요.");
        }
        List<String> names = artistNames == null ? List.of() : artistNames.stream()
                .map(String::strip).filter(name -> !name.isEmpty()).distinct().toList();
        if (names.size() > 24 || !validUploadArtists(names)) {
            return invalidMedia("출연 멤버는 등록된 이름으로 최대 24명까지 선택해 주세요.");
        }

        String videoUrl = null;
        String coverUrl = null;
        boolean registered = false;
        try {
            form.setSourceUrl(SocialMediaLinks.sourceUrl(form.getProvider(), form.getSourceUrl()));
            socialFiles.validate(video, false);
            socialFiles.validate(cover, true);
            videoUrl = socialFiles.save(video);
            coverUrl = socialFiles.save(cover);
            String token = SocialMediaLinks.newToken();
            form.setProviderPostId(token);
            form.setYoutubeId(SocialMediaLinks.storageKey(form.getProvider(), token));
            form.setVideoUrl(videoUrl);
            form.setCoverUrl(coverUrl);
            form.setAddFirst(true);
            media.registerMedia(tab, form, String.join(",", names));
            registered = true;
            return ResponseEntity.noContent().build();
        } catch (IllegalArgumentException ex) {
            return invalidMedia(ex.getMessage());
        } catch (ResponseStatusException ex) {
            return ResponseEntity.status(ex.getStatusCode())
                    .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8)).body(ex.getReason());
        } catch (IOException | FileStorageException | DataAccessException | TransactionException ex) {
            log.warn("릴스·틱톡 업로드를 저장하지 못했습니다.", ex);
            return ResponseEntity.internalServerError()
                    .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8))
                    .body("업로드를 저장하지 못했습니다. 다시 시도해 주세요.");
        } finally {
            if (!registered) socialFiles.delete(videoUrl, coverUrl);
        }
    }

    private boolean validUploadArtists(List<String> names) {
        if (names.isEmpty()) return true;
        Set<String> registered = loadArtists().stream().map(Artist::getName).collect(Collectors.toSet());
        return registered.containsAll(names);
    }

    @PostMapping({"/media/official/{youtubeId}/delete", "/media_delete"})
    public Object deleteMedia(@RequestParam(defaultValue = "all") String tab,
                              @PathVariable(required = false) String youtubeId,
                              @RequestParam(name = "youtubeId", required = false) String legacyYoutubeId,
                              @RequestParam(required = false) String returnTo,
                              HttpServletRequest request,
                              HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        String t = MediaNavService.POOL.equalsIgnoreCase(tab) ? MediaNavService.POOL : normalizeTab(tab, visibleTabs());
        if ("all".equals(t)) t = MediaTab.MV.getKey();
        media.remove(writeYoutubeId(youtubeId, legacyYoutubeId));
        if (wantsAjax(request)) return org.springframework.http.ResponseEntity.noContent().build();
        if (isMediaListLocation(returnTo)) return "redirect:" + returnTo;
        return "redirect:/media/official?tab=" + t;
    }

    @GetMapping("/media/official/{youtubeId}/edit")
    public String editMediaForm(@PathVariable String youtubeId, HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        MediaDto video = media.findOne(MediaTab.MV, youtubeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "영상이 없습니다."));
        String listTab = video.isSocial() && video.getTab() != null && !video.getTab().isBlank()
                ? video.getTab() : video.normalizedTab();
        return "redirect:/media/official?tab=" + listTab + "&edit=" + video.getYoutubeId();
    }

    @PostMapping("/api/media/official/bulk-tab")
    @ResponseBody
    public ResponseEntity<Void> assignTabs(@RequestParam String tab,
                                           @RequestParam(required = false) String subsection,
                                           @RequestParam(name = "youtubeId") List<String> youtubeIds,
                                           HttpServletRequest request,
                                           HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        if (youtubeIds == null || youtubeIds.isEmpty() || youtubeIds.size() > 200) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "옮길 영상을 확인해 주세요.");
        }
        if (!media.assignTabs(youtubeIds, tab, subsection)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "옮길 탭을 확인해 주세요.");
        }
        return ResponseEntity.noContent().build();
    }

    @PostMapping({"/media/official/{youtubeId}/edit", "/media_update"})
    public Object updateMedia(@PathVariable(required = false) String youtubeId,
                              @RequestParam(name = "youtubeId", required = false) String legacyYoutubeId,
                              @RequestParam(required = false) String title,
                              @RequestParam(required = false) String duration,
                              @RequestParam(required = false) String sourceUrl,
                              @RequestParam(required = false) String description,
                              @RequestParam(required = false) String publishedOn,
                              @RequestParam(value = "artistNames", required = false) List<String> artistNames,
                              @RequestParam(defaultValue = "all") String tab,
                              @RequestParam(required = false) String subsection,
                              @RequestParam(required = false) String returnTo,
                              HttpServletRequest request,
                              HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        String names = artistNames == null ? "" : String.join(",", artistNames);
        String id = writeYoutubeId(youtubeId, legacyYoutubeId);
        if (SocialMediaLinks.isStorageKey(id)) {
            try {
                if (!media.updateDetails(id, description, publishedOn, names, tab, subsection, title, duration, sourceUrl)) {
                    return socialWriteError(HttpStatus.NOT_FOUND, "수정할 영상을 찾을 수 없습니다.", request);
                }
                return socialWriteSuccess(returnTo, request);
            } catch (ResponseStatusException ex) {
                return socialWriteError(ex.getStatusCode(), ex.getReason(), request);
            }
        }
        if (title != null && YoutubeIdExtractor.missingTitle(title)) {
            title = (String) media.makeYoutubeInfo(id).get("title");
            if (YoutubeIdExtractor.missingTitle(title)) {
                return invalidMedia(MISSING_TITLE);
            }
        }
        if (title != null && title.length() > 255) {
            return invalidMedia(LONG_TITLE);
        }
        boolean updated = title == null
                ? media.updateDetails(id, description, publishedOn, names, tab, subsection)
                : media.updateDetails(id, description, publishedOn, names, tab, subsection, title);
        if (wantsAjax(request)) {
            return updated ? org.springframework.http.ResponseEntity.noContent().build()
                    : org.springframework.http.ResponseEntity.status(404).body("수정할 영상을 찾을 수 없습니다.");
        }
        if (isMediaListLocation(returnTo)) return "redirect:" + returnTo;
        String next = normalizeTab(tab, visibleTabs());
        if (MediaNavService.POOL.equals(next)) next = "all";
        return "redirect:/media/official?tab=" + next;
    }

    private static Object socialWriteSuccess(String returnTo, HttpServletRequest request) {
        if (wantsAjax(request)) return ResponseEntity.noContent().build();
        return "redirect:" + (isMediaListLocation(returnTo) ? returnTo : "/media/official?tab=shorts");
    }

    private static Object socialWriteError(org.springframework.http.HttpStatusCode status, String message,
                                           HttpServletRequest request) {
        if (wantsAjax(request)) return ResponseEntity.status(status)
                .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8)).body(message);
        throw new ResponseStatusException(status, message);
    }

    private static ResponseEntity<String> invalidMedia(String message) {
        return ResponseEntity.badRequest()
                .contentType(new MediaType(MediaType.TEXT_PLAIN, StandardCharsets.UTF_8)).body(message);
    }

    private static String writeYoutubeId(String youtubeId, String legacyYoutubeId) {
        if (youtubeId != null) return youtubeId;
        if (legacyYoutubeId != null) return legacyYoutubeId;
        throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "youtubeId is required");
    }

    private static boolean isMediaListLocation(String value) {
        if (value == null || value.isBlank()) return false;
        try {
            URI uri = URI.create(value);
            return !uri.isAbsolute() && uri.getRawAuthority() == null
                    && "/media/official".equals(uri.getRawPath()) && uri.getRawFragment() == null;
        } catch (IllegalArgumentException ignored) {
            return false;
        }
    }

    private static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try { return LocalDate.parse(raw.trim()); }
        catch (DateTimeParseException ex) { return null; }
    }

    private static boolean matchesPublished(String publishedOn, LocalDate from, LocalDate to) {
        if (from == null && to == null) return true;
        LocalDate day = MediaOrdering.parseDate(publishedOn);
        if (day == null) return false;
        if (from != null && day.isBefore(from)) return false;
        return to == null || !day.isAfter(to);
    }

    private static String normalizeSort(String sort) {
        if (sort == null) return "latest";
        return switch (sort.toLowerCase()) {
            case "oldest", "views", "short", "long", "registered" -> sort.toLowerCase();
            case "viewsasc" -> "viewsAsc";
            case "popular" -> "views";
            default -> "latest";
        };
    }

    private List<Map<String, Object>> sortOptions(String selected) {
        List<Map<String, Object>> options = new ArrayList<>();
        for (String[] row : new String[][]{
                {"latest", "최신순"},
                {"registered", "등록순"},
                {"oldest", "오래된순"},
                {"views", "조회 많은 순"},
                {"viewsAsc", "조회 적은 순"},
                {"short", "영상 짧은순"},
                {"long", "긴 영상 순"}
        }) {
            Map<String, Object> option = new LinkedHashMap<>();
            option.put("value", row[0]);
            option.put("label", row[1]);
            option.put("selected", row[0].equals(selected));
            options.add(option);
        }
        return options;
    }

    private List<Map<String, Object>> portraitOptions(List<Artist> artists, List<String> selectedNames) {
        List<String> selected = selectedNames == null ? List.of() : selectedNames;
        List<Map<String, Object>> options = MemberPortraitOptions.fromArtists(artists, false);
        for (Map<String, Object> option : options) {
            option.put("keepOption", true);
            option.put("active", selected.contains(String.valueOf(option.get("value"))));
        }
        return options;
    }

    private SortedSplit cachedSortedSplit(List<MediaDto> source, String tab, boolean all, String sortKey) {
        String key = tab + "|" + sortKey;
        SortedSplit existing = sortedSplitCache.get(key);
        if (existing != null && existing.sourceRef() == source) {
            return existing;
        }
        List<MediaDto> filtered = new ArrayList<>(source);
        if (!all) {
            filtered.removeIf(video -> !belongsToTab(video, tab));
        }
        MediaOrdering.sort(filtered, sortKey);
        List<MediaDto> longForm = new ArrayList<>();
        List<MediaDto> shortForm = new ArrayList<>();
        for (MediaDto video : filtered) {
            if (shortForm(video)) shortForm.add(video);
            else longForm.add(video);
        }
        SortedSplit built = new SortedSplit(source, List.copyOf(longForm), List.copyOf(shortForm));
        sortedSplitCache.put(key, built);
        return built;
    }

    private static boolean isImmutableList(List<?> list) {
        return list != null && list.getClass().getName().startsWith("java.util.ImmutableCollections");
    }

    private static List<String> selectedMembers(List<String> members, String artist) {
        LinkedHashSet<String> names = new LinkedHashSet<>();
        if (members != null) {
            for (String member : members) {
                if (member != null && !member.isBlank()) names.add(member.trim());
            }
        }
        if (names.isEmpty() && artist != null && !artist.isBlank()) names.add(artist.trim());
        return List.copyOf(names);
    }

    private static boolean matchesMembers(String artistNames, List<String> selected) {
        if (selected == null || selected.isEmpty()) return true;
        Set<String> names = new LinkedHashSet<>();
        for (String name : splitNames(artistNames)) names.add(MediaOrdering.memberKey(name));
        if (names.isEmpty()) return false;
        for (String member : selected) {
            if (names.contains(MediaOrdering.memberKey(member))) return true;
        }
        return false;
    }

    private void attachMemberBadges(List<MediaDto> videos, List<Artist> artists) {
        for (MediaDto video : videos) {
            video.setMemberBadges(memberBadges(video.getArtistNames(), artists));
        }
    }

    /** 저장된 출연에 제목·설명·해시태그의 멤버, 케미, 유닛 구성원을 보탠다. */
    private String expandedCast(MediaDto video, String extraDescription) {
        return MediaCastNames.expand(video, extraDescription, groupCast::membersMentioned);
    }

    private List<Map<String, Object>> memberBadges(String artistNames, List<Artist> artists) {
        List<String> names = splitNames(artistNames).stream()
                .map(MemberPortraitOptions::memberName)
                .distinct()
                .sorted(Comparator.comparingInt(MemberPortraitOptions::memberIndex))
                .toList();
        List<Map<String, Object>> badges = new ArrayList<>();
        for (String name : names) {
            int memberIndex = MemberPortraitOptions.memberIndex(name);
            Artist matched = null;
            for (Artist artist : artists) {
                if (memberIndex < MemberPortraitOptions.koreanOrder().size()
                        && (MemberPortraitOptions.memberIndex(artist.getName()) == memberIndex
                        || MemberPortraitOptions.memberIndex(artist.getEngName()) == memberIndex)) {
                    matched = artist;
                    break;
                }
                if (artist.getName() != null && artist.getName().trim().equalsIgnoreCase(name)) { matched = artist; break; }
                if (artist.getEngName() != null && artist.getEngName().trim().equalsIgnoreCase(name)) { matched = artist; break; }
            }
            String symbol = MemberPortraitOptions.archiveSymbolLogo(name);
            String portrait = portraitUrl(matched);
            String image = !symbol.isBlank() ? symbol : portrait;
            String color = matched == null || matched.getColor() == null || !matched.getColor().matches("#[0-9a-fA-F]{6}")
                    ? "#b9cac4" : matched.getColor();
            Map<String, Object> badge = new LinkedHashMap<>();
            badge.put("name", name);
            if (matched != null && matched.getArtistId() != null) badge.put("artistId", matched.getArtistId());
            badge.put("hasArtist", matched != null && matched.getArtistId() != null);
            badge.put("color", color);
            badge.put("image", image);
            badge.put("hasImage", !image.isBlank());
            badge.put("portrait", portrait);
            badge.put("hasPortrait", !portrait.isBlank());
            badge.put("hasSymbol", !symbol.isBlank());
            badges.add(badge);
        }
        return badges;
    }

    private static String portraitUrl(Artist artist) {
        return artist == null ? "" : usableImage(artist.getProfileImage());
    }

    private static String usableImage(String raw) {
        if (raw == null) return "";
        String image = raw.trim();
        if (image.isEmpty() || image.equals(ImageUrls.PLACEHOLDER) || image.endsWith("/images/image-upload-pending.png")) {
            return "";
        }
        return image;
    }

    private void bindPager(Model model, int total, int pageCount, int current, int totalPages) {
        boolean pastEnd = current > totalPages;
        int lastValidPage = Math.min(current, totalPages);
        model.addAttribute("hasMediaPager", totalPages > 1 || pastEnd);
        model.addAttribute("mediaPastEnd", pastEnd);
        model.addAttribute("mediaTotal", total);
        model.addAttribute("mediaPageCount", pageCount);
        model.addAttribute("mediaPageDisplay", current);
        model.addAttribute("mediaPageJumpValue", lastValidPage);
        model.addAttribute("mediaTotalPages", totalPages);
        model.addAttribute("hasMediaPrev", current > 1);
        model.addAttribute("hasMediaNext", current < totalPages);
        model.addAttribute("mediaPrevPage", Math.min(totalPages, Math.max(1, current - 1)));
        model.addAttribute("mediaNextPage", current < totalPages ? current + 1 : totalPages);
        List<Map<String, Object>> pages = new ArrayList<>();
        int start = Math.max(1, lastValidPage - 2);
        int end = Math.min(totalPages, start + 4);
        start = Math.max(1, end - 4);
        for (int i = start; i <= end; i++) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("num", i);
            row.put("active", i == current);
            pages.add(row);
        }
        model.addAttribute("mediaPages", pages);
    }

    private static String mediaQuery(String tab, String sort, String query, List<String> members,
                                     LocalDate from, LocalDate to, boolean shortsOnly, String era) {
        StringBuilder queryString = new StringBuilder();
        if (tab != null && !tab.isBlank()) queryString.append("&tab=").append(encode(tab));
        if (sort != null && !sort.isBlank() && !"latest".equals(sort)) queryString.append("&sort=").append(encode(sort));
        if (query != null && !query.isBlank()) queryString.append("&q=").append(encode(query));
        if (members != null) {
            for (String member : members) {
                if (member != null && !member.isBlank()) queryString.append("&members=").append(encode(member));
            }
        }
        if (from != null) queryString.append("&from=").append(from);
        if (to != null) queryString.append("&to=").append(to);
        if (shortsOnly) queryString.append("&kind=shorts");
        if (era != null && !era.isBlank()) queryString.append("&era=").append(encode(era));
        return queryString.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    private static List<MediaDto> visibleCatalog(MediaDto featured, List<MediaDto> recommendations,
                                                 List<MediaDto> suggestions, List<MediaDto> shorts,
                                                 List<MediaDto> videos) {
        List<MediaDto> catalog = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        addCatalog(catalog, seen, featured);
        addCatalog(catalog, seen, recommendations);
        addCatalog(catalog, seen, suggestions);
        addCatalog(catalog, seen, shorts);
        addCatalog(catalog, seen, videos);
        return catalog;
    }

    private static void addCatalog(List<MediaDto> catalog, Set<String> seen, List<MediaDto> videos) {
        if (videos == null) return;
        for (MediaDto video : videos) addCatalog(catalog, seen, video);
    }

    private static void addCatalog(List<MediaDto> catalog, Set<String> seen, MediaDto video) {
        if (video == null || video.getYoutubeId() == null || video.getYoutubeId().isBlank()) return;
        if (!seen.add(video.getYoutubeId().toLowerCase(Locale.ROOT))) return;
        catalog.add(video);
    }

    private String catalogJson(List<MediaDto> videos, boolean includeDescription) {
        List<Map<String, Object>> rows = videos.stream().map(video -> catalogRow(video, includeDescription)).toList();
        try {
            return objectMapper.writeValueAsString(rows).replace("<", "\\u003c");
        } catch (JsonProcessingException ex) {
            return "[]";
        }
    }

    private Map<String, Object> catalogRow(MediaDto video, boolean includeDescription) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("id", video.getId() == null ? 0L : video.getId());
        row.put("youtubeId", video.getYoutubeId());
        putSource(row, video);
        row.put("channelId", video.getChannelId() == null ? "" : video.getChannelId());
        row.put("tab", video.getTab());
        row.put("subsection", catalogSubsection(video));
        row.put("tabLabel", video.getTabLabel());
        row.put("subsectionLabel", video.getSubsectionLabel());
        row.put("tabColor", video.getTabColor());
        row.put("subsectionColor", video.getSubsectionColor());
        if (MediaTab.SIGNAL.getKey().equals(video.getTab())) {
            MediaSignalEra pinned = MediaSignalEra.fromKey(video.getSubsection());
            row.put("signalEra", pinned != null ? pinned.getKey()
                    : MediaSignalEra.from(video.getPublishedOn(), video.getTitle()).getKey());
        }
        row.put("title", video.getTitle() == null ? "" : video.getTitle());
        if (includeDescription) {
            row.put("description", video.getDescription() == null ? "" : video.getDescription());
        }
        row.put("publishedOn", video.getPublishedOn() == null ? "" : video.getPublishedOn());
        row.put("publishedLabel", video.getPublishedLabel());
        row.put("duration", video.getDuration() == null ? "" : video.getDuration());
        row.put("views", video.getViews() == null && !video.isSocial() ? Long.valueOf(0) : video.getViews());
        row.put("viewCountFmt", video.getViewCountFmt() == null ? "" : video.getViewCountFmt());
        row.put("artistNames", video.getArtistNames() == null ? "" : video.getArtistNames());
        row.put("memberBadges", video.getMemberBadges() == null ? List.of() : video.getMemberBadges());
        row.put("linkedHeading", video.getLinkedHeading() == null ? "" : video.getLinkedHeading());
        row.put("linkedDescription", video.getLinkedDescription() == null ? "" : video.getLinkedDescription());
        return row;
    }

    private static void putSource(Map<String, Object> row, MediaDto video) {
        row.put("social", video.isSocial());
        row.put("provider", video.isSocial() ? video.getProvider() : MediaProvider.YOUTUBE);
        row.put("providerLabel", video.getProviderLabel());
        row.put("providerPostId", video.getProviderPostId());
        row.put("sourceUrl", video.getSourceUrl());
        row.put("videoUrl", video.getVideoUrl());
        row.put("coverUrl", video.getCoverUrl());
    }

    private void attachAlbumLinks(List<MediaDto> videos) {
        if (videos == null || videos.isEmpty()) return;
        List<String> ids = videos.stream()
                .map(MediaDto::getYoutubeId)
                .filter(id -> id != null && !id.isBlank())
                .distinct()
                .toList();
        if (ids.isEmpty()) return;
        Map<String, AlbumRepository.AlbumVideoRef> found = new HashMap<>();
        List<AlbumRepository.AlbumVideoRef> trackLinks = albumRepository.findAlbumLinksByTracks(ids);
        if (trackLinks != null) {
            for (AlbumRepository.AlbumVideoRef row : trackLinks) {
                if (row.getYoutubeId() != null) found.putIfAbsent(row.getYoutubeId(), row);
            }
        }
        List<AlbumRepository.AlbumVideoRef> musicLinks = albumRepository.findAlbumLinksByMusicVideos(ids);
        if (musicLinks != null) {
            for (AlbumRepository.AlbumVideoRef row : musicLinks) {
                if (row.getYoutubeId() != null) found.put(row.getYoutubeId(), row);
            }
        }
        for (MediaDto item : videos) {
            AlbumRepository.AlbumVideoRef row = found.get(item.getYoutubeId());
            if (row == null) continue;
            item.setAlbumId(row.getAlbumId());
            item.setAlbumName(row.getAlbumName());
        }
    }

    private static String youtubeKey(String raw) {
        if (raw == null) return null;
        String value = raw.trim();
        return value.matches("[A-Za-z0-9_-]{11}") || SocialMediaLinks.isStorageKey(value) ? value : null;
    }

    private static List<String> splitNames(String names) {
        if (names == null || names.isBlank()) return List.of();
        return Arrays.stream(names.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();
    }

    private static String mediaPageJump(int go, HttpServletRequest request) {
        int target = Math.max(1, go);
        UriComponentsBuilder builder = UriComponentsBuilder.fromPath("/media/official");
        request.getParameterMap().forEach((name, values) -> {
            if (name == null || values == null || "go".equals(name) || "page".equals(name)) return;
            for (String value : values) {
                if (value != null && !value.isBlank()) builder.queryParam(name, value);
            }
        });
        if (target > 1) builder.queryParam("page", target);
        return "redirect:" + builder.build().encode().toUriString();
    }

    private List<MediaNavService.TabDef> visibleTabs() {
        MediaNavService.NavState state = mediaNav.state();
        if (state == null || !state.ready()) return MediaNavService.defaults();
        return state.tabs();
    }

    private static String normalizeTab(String tab, List<MediaNavService.TabDef> defs) {
        if (tab == null || tab.isBlank()) return "mv";
        String key = tab.trim().toLowerCase(Locale.ROOT);
        if ("all".equals(key) || MediaNavService.POOL.equals(key)) return key;
        if ("allhaus".equals(key)) key = "allHaus";
        for (MediaNavService.TabDef def : defs) {
            if (def.key().equalsIgnoreCase(key)) return def.key();
        }
        return "all";
    }

    private static String knownSub(List<MediaNavService.TabDef> defs, String tab, String raw) {
        if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw)) return null;
        for (MediaNavService.TabDef def : defs) {
            if (!def.key().equals(tab)) continue;
            for (MediaNavService.SubDef sub : def.subsections()) {
                if (sub.key().equalsIgnoreCase(raw)) return sub.key();
            }
        }
        return null;
    }

    private void bindNavigation(Model model, List<MediaNavService.TabDef> defs, String tab,
                                String sort, String query, List<String> members,
                                LocalDate from, LocalDate to, boolean fiveColumns,
                                Set<String> selectedSubs) {
        String suffix = mediaQuery("", sort, query, members, from, to, false, null) + (fiveColumns ? "&cols=5" : "");
        List<Map<String, Object>> items = new ArrayList<>();
        items.add(tabLink("전체", "/media/official?tab=all", "all".equals(tab), null));
        List<Map<String, Object>> formTabs = new ArrayList<>();
        Map<String, List<Map<String, String>>> choices = new LinkedHashMap<>();
        for (MediaNavService.TabDef def : defs) {
            boolean active = def.key().equals(tab);
            Map<String, Object> item = tabLink(def.label(), "/media/official?tab=" + def.key(), active, def.color());
            item.put("hasSubs", !def.subsections().isEmpty());
            if (def.subParam() != null) item.put("subParam", def.subParam());
            if (active && !def.subsections().isEmpty()) {
                List<Map<String, Object>> subs = new ArrayList<>();
                boolean whole = selectedSubs.isEmpty();
                subs.add(tabLink("전체", "/media/official?tab=" + def.key() + suffix, whole, whole, false, null));
                String param = def.subParam() == null ? "sub" : def.subParam();
                for (MediaNavService.SubDef sub : def.subsections()) {
                    boolean on = selectedSubs.contains(sub.key());
                    subs.add(tabLink(sub.label(),
                            "/media/official?tab=" + def.key() + "&" + param + "=" + encode(sub.key()) + suffix,
                            on, on && selectedSubs.size() == 1, on && selectedSubs.size() > 1, sub.color()));
                }
                model.addAttribute("subtabMenu", Map.of(
                        "spanClass", def.spanClass() == null ? "media-subtabs" : def.spanClass(),
                        "groupLabel", def.groupLabel() == null ? def.label() : def.groupLabel(),
                        "subs", subs));
            }
            if (!def.subsections().isEmpty()) {
                List<Map<String, String>> rows = new ArrayList<>();
                for (MediaNavService.SubDef sub : def.subsections()) {
                    rows.add(Map.of("key", sub.key(), "label", sub.label(), "color", sub.color()));
                }
                choices.put(def.key(), rows);
            }
            boolean selectedTab = def.key().equals(tab) || ("all".equals(tab) && "mv".equals(def.key()));
            Map<String, Object> option = new LinkedHashMap<>();
            option.put("key", def.key());
            option.put("label", def.label());
            option.put("color", def.color());
            if (selectedTab) option.put("selected", true);
            formTabs.add(option);
            items.add(item);
        }
        model.addAttribute("navItems", items);
        model.addAttribute("formTabs", formTabs);
        try {
            model.addAttribute("mediaNavChoicesJson", objectMapper.writeValueAsString(choices).replace("<", "\\u003c"));
        } catch (JsonProcessingException ex) {
            model.addAttribute("mediaNavChoicesJson", "{}");
        }
    }

    private static List<String> knownSubList(List<MediaNavService.TabDef> defs, String tab, List<String> raws) {
        if (raws == null || raws.isEmpty()) return List.of();
        List<String> keys = new ArrayList<>();
        int total = 0;
        for (MediaNavService.TabDef def : defs) {
            if (!def.key().equals(tab)) continue;
            total = def.subsections().size();
            for (String raw : raws) {
                if (raw == null) continue;
                for (String piece : raw.split(",")) {
                    String key = knownSub(defs, tab, piece);
                    if (key != null && !keys.contains(key)) keys.add(key);
                }
            }
            break;
        }
        if (total > 1 && keys.size() >= total) return List.of();
        return List.copyOf(keys);
    }

    private static Map<String, Object> tabLink(String label, String href, boolean active, String color) {
        return tabLink(label, href, active, active, false, color);
    }

    private static Map<String, Object> tabLink(String label, String href, boolean active, boolean current,
                                              boolean pressed, String color) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("label", label);
        row.put("href", href);
        row.put("active", active);
        if (current) row.put("current", true);
        if (pressed) row.put("pressed", true);
        row.put("color", color);
        return row;
    }

    private static void applyNavLabels(List<MediaDto> videos, List<MediaNavService.TabDef> defs) {
        for (MediaDto video : videos) {
            MediaNavService.TabDef def = null;
            for (MediaNavService.TabDef candidate : defs) {
                if (candidate.key().equals(video.getTab())) def = candidate;
            }
            boolean builtin = false;
            for (MediaTab candidate : MediaTab.values()) {
                if (candidate.getKey().equals(video.getTab())) builtin = true;
            }
            if (!builtin) {
                video.setDisplayTab(def == null ? "미분류" : def.label());
            } else if (def != null) {
                String original = defaultLabel(video.getTab());
                if (original != null && !original.equals(def.label())) video.setDisplayTab(def.label());
            }
            video.setTabColor(def == null ? null : def.color());
            video.setSubsectionColor(null);
            List<String> chosen = chosenSubKeys(video, defs);
            if (!chosen.isEmpty() && def != null) {
                List<String> labels = new ArrayList<>();
                for (String key : chosen) {
                    for (MediaNavService.SubDef sub : def.subsections()) {
                        if (!sub.key().equals(key)) continue;
                        labels.add(sub.label());
                        if (video.getSubsectionColor() == null) video.setSubsectionColor(sub.color());
                    }
                }
                video.setDisplaySubsection(String.join(" · ", labels));
                video.setAppliedSubsection(String.join(",", chosen));
                continue;
            }
            String key = resolvedSubKey(video, defs);
            String navLabel = null;
            if (def != null && key != null && !key.isBlank()) {
                for (MediaNavService.SubDef sub : def.subsections()) {
                    if (sub.key().equals(key)) {
                        navLabel = sub.label();
                        video.setSubsectionColor(sub.color());
                    }
                }
            }
            video.setDisplaySubsection(navLabel == null ? "" : navLabel);
            video.setAppliedSubsection(key);
        }
    }

    /** 관리자가 쉼표로 저장한 속탭 중 이 탭에 아직 있는 키. 없거나 전체면 빈 목록이다. */
    private static List<String> chosenSubKeys(MediaDto video, List<MediaNavService.TabDef> defs) {
        String stored = video.getSubsection();
        if (stored == null || stored.isBlank()) return List.of();
        MediaNavService.TabDef def = null;
        for (MediaNavService.TabDef candidate : defs) {
            if (candidate.key().equals(video.getTab())) def = candidate;
        }
        if (def == null) return List.of();
        List<String> keys = new ArrayList<>();
        for (String piece : stored.split(",")) {
            String key = piece.trim();
            if (key.isEmpty()) continue;
            for (MediaNavService.SubDef sub : def.subsections()) {
                if (sub.key().equals(key) && !keys.contains(key)) keys.add(key);
            }
        }
        return keys;
    }

    private static boolean matchesActiveSub(MediaDto video, Set<String> activeSubs, List<MediaNavService.TabDef> defs) {
        if (explicitlyWhole(video)) return false;
        List<String> chosen = chosenSubKeys(video, defs);
        if (!chosen.isEmpty()) {
            for (String key : chosen) {
                if (activeSubs.contains(key)) return true;
            }
            return false;
        }
        return activeSubs.contains(resolvedSubKey(video, defs));
    }

    String catalogSubsection(MediaDto video) {
        if (video.getAppliedSubsection() != null) return video.getAppliedSubsection();
        if (video.getSubsection() != null) return video.getSubsection();
        MediaNavService.NavState state = mediaNav.state();
        List<MediaNavService.TabDef> tabs = state == null || !state.ready()
                ? MediaNavService.defaults() : state.tabs();
        return resolvedSubKey(video, tabs);
    }

    private static String defaultLabel(String key) {
        for (MediaNavService.TabDef def : MediaNavService.defaults()) {
            if (def.key().equals(key)) return def.label();
        }
        return null;
    }

    private static String defaultSubLabel(String tab, String key) {
        for (MediaNavService.TabDef def : MediaNavService.defaults()) {
            if (!def.key().equals(tab)) continue;
            for (MediaNavService.SubDef sub : def.subsections()) {
                if (sub.key().equals(key)) return sub.label();
            }
        }
        return null;
    }

    /** 기준에 맞는 속탭이 있으면 그 키. 없으면 기타 속탭. 전체를 저장한 영상은 비운다. */
    private static String resolvedSubKey(MediaDto video, List<MediaNavService.TabDef> defs) {
        if (explicitlyWhole(video)) return "";
        MediaNavService.TabDef def = null;
        for (MediaNavService.TabDef candidate : defs) {
            if (candidate.key().equals(video.getTab())) def = candidate;
        }
        if (def == null || def.subsections().isEmpty()) return "";
        String key = subsectionKey(video);
        if (key != null && !key.isBlank()) {
            for (MediaNavService.SubDef sub : def.subsections()) {
                if (sub.key().equals(key)) return sub.key();
            }
        }
        String misc = miscSubKey(def);
        return misc == null ? "" : misc;
    }

    private static String miscSubKey(MediaNavService.TabDef def) {
        String labeled = null;
        for (MediaNavService.SubDef sub : def.subsections()) {
            if ("other".equals(sub.key())) return sub.key();
            if (labeled == null && sub.label() != null && "기타".equals(sub.label().trim())) labeled = sub.key();
        }
        return labeled;
    }

    private static boolean explicitlyWhole(MediaDto video) {
        String stored = video.getSubsection();
        return stored != null && stored.isEmpty();
    }

    private static String subsectionKey(MediaDto video) {
        String stored = video.getSubsection();
        if (stored != null && stored.isEmpty()) return "";
        if (stored != null && !stored.isBlank() && !"all".equalsIgnoreCase(stored)) return stored.trim();
        String key = MediaSubsection.automaticKey(
                video.getTab(), video.getTitle(), video.getChannelId(),
                MediaOrdering.parseDate(video.getPublishedOn()));
        return key == null ? "" : key;
    }

    private List<Map<String, Object>> safeUnitOptions() {
        try {
            List<Map<String, Object>> options = unitService.listUnitCheckboxOptions();
            return options == null ? List.of() : options;
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private List<ChemistryDto> safeChemistries() {
        try {
            List<ChemistryDto> items = chemistryService.findAll();
            return items == null ? List.of() : items;
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private List<ChemistryGroupDto> safeChemistryGroups() {
        try {
            List<ChemistryGroupDto> items = chemistryGroupService.findAll();
            return items == null ? List.of() : items;
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    /** 필터 요청만 머리글 없는 조각으로 돌려준다. 주소창으로 열면 전체 화면이다. */
    private static boolean fragmentRequest(String partial, HttpServletRequest request) {
        if (!"1".equals(partial)) return false;
        String dest = request.getHeader("Sec-Fetch-Dest");
        if (dest != null && !dest.isBlank()) return !"document".equalsIgnoreCase(dest);
        String mode = request.getHeader("Sec-Fetch-Mode");
        return mode == null || !"navigate".equalsIgnoreCase(mode);
    }

    private static boolean shortForm(MediaDto video) {
        return video != null && MediaTab.SHORTS.getKey().equals(video.getTab());
    }

    private static boolean belongsToTab(MediaDto video, String tab) {
        if (!tab.equals(video.getTab())) return false;
        return video.isAdminClassified() || video.getSubsection() != null || !MediaTab.SIGNAL.getKey().equals(tab)
                || tab.equals(MediaTabClassifier.tabFor(video.getTitle(), video.getDuration()));
    }

    private static boolean wantsAjax(HttpServletRequest request) {
        String requested = request.getHeader("X-Requested-With");
        if (requested != null && requested.equalsIgnoreCase("XMLHttpRequest")) return true;
        String accept = request.getHeader("Accept");
        return accept != null && accept.contains("application/json");
    }

    private static boolean blank(String value) {
        return value == null || value.isBlank();
    }

    private static String firstBindingMessage(BindingResult binding, String fallback) {
        if (binding == null || !binding.hasErrors()) return fallback;
        var error = binding.getFieldError();
        if (error != null && error.getDefaultMessage() != null && !error.getDefaultMessage().isBlank()) {
            return error.getDefaultMessage();
        }
        var global = binding.getGlobalError();
        if (global != null && global.getDefaultMessage() != null && !global.getDefaultMessage().isBlank()) {
            return global.getDefaultMessage();
        }
        return fallback;
    }
}
