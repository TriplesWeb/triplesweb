package com.example.triplesweb.controller;

import com.example.triplesweb.dto.ChemistryDto;
import com.example.triplesweb.dto.ChemistryGroupDto;
import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Schedule;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaCastNames;
import com.example.triplesweb.media.MediaRecommendations;
import com.example.triplesweb.media.MediaShortsCategory;
import com.example.triplesweb.media.MediaSignalEra;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.media.MediaTabClassifier;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.ScheduleRepository;
import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.ArtistSnapshotService;
import com.example.triplesweb.service.ChemistryGroupService;
import com.example.triplesweb.service.ChemistryService;
import com.example.triplesweb.service.MediaChannelSyncService;
import com.example.triplesweb.service.MediaGroupCast;
import com.example.triplesweb.service.MediaService;
import com.example.triplesweb.service.MediaViewCountService;
import com.example.triplesweb.service.MediaYoutubeCastService;
import com.example.triplesweb.service.UnitService;
import com.example.triplesweb.util.ImageUrls;
import com.example.triplesweb.util.MediaOrdering;
import com.example.triplesweb.util.MediaSearch;
import com.example.triplesweb.util.MemberPortraitOptions;
import com.example.triplesweb.util.MemberSetCatalogJson;
import com.example.triplesweb.util.YoutubeIdExtractor;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Locale;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Controller
@RequiredArgsConstructor
public class MediaArchiveController {
    private static final int PAGE_SIZE = 24;
    private static final int FIVE_COLUMN_PAGE_SIZE = 30;
    private static final int SHORTS_PREVIEW = 8;

    private final MediaService media;
    private final MediaViewCountService mediaViewCounts;
    private final MediaYoutubeCastService youtubeCast;
    private final MediaChannelSyncService youtubeSync;
    private final ArtistRepository artistRepository;
    private final ObjectProvider<ArtistSnapshotService> artistSnapshot;
    private final ScheduleRepository scheduleRepository;
    private final AboutAdminAuth aboutAdminAuth;
    private final ObjectMapper objectMapper;
    private final UnitService unitService;
    private final ChemistryService chemistryService;
    private final ChemistryGroupService chemistryGroupService;
    private final MediaGroupCast groupCast;
    private final MediaCatalogCache catalogCache;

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
                            @RequestParam(required = false) String era,
                            @RequestParam(required = false) String shortsCategory,
                            @RequestParam(required = false) String sub,
                            @RequestParam(required = false) String partial,
                            @RequestParam(required = false) String cols,
                            @RequestParam(name = "page", defaultValue = "1") int page,
                            HttpServletRequest request,
                            Model model) {
        if (go != null) return mediaPageJump(go, request);
        boolean resultsPartial = fragmentRequest(partial, request);
        model.addAttribute("resultsPartial", resultsPartial);
        if (!resultsPartial) youtubeSync.ensureExternalSearch();
        tab = normalizeTab(tab);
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
        List<Artist> artists = loadArtists();
        List<MediaDto> source = all ? media.listAll() : media.allByTab(tab);
        MediaSignalEra selectedEra = "signal".equals(tab) ? MediaSignalEra.fromKey(era) : null;
        final String activeTab = tab;
        final String subKey = MediaSubsection.normalize(activeTab, sub);
        MediaShortsCategory selectedShortsCategory = shortsTab ? MediaShortsCategory.fromKey(shortsCategory) : null;
        boolean unfiltered = !memberFiltered && query.isEmpty() && !dateFiltered
                && selectedEra == null && subKey == null && selectedShortsCategory == null;
        List<MediaDto> longForm;
        List<MediaDto> shortForm;
        if (unfiltered && isImmutableList(source)) {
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
                boolean allMembersSelected = MemberPortraitOptions.coversFullLineup(selectedMembers);
                filtered.removeIf(v -> !matchesMembers(expandedCast(v, null), selectedMembers, allMembersSelected));
            }
            if (!query.isEmpty()) {
                filtered.removeIf(v -> !MediaSearch.matches(v.getTitle(), query));
            }
            if (dateFiltered) {
                filtered.removeIf(v -> !matchesPublished(v.getPublishedOn(), rangeStart, rangeEnd));
            }
            if (selectedEra != null) {
                filtered.removeIf(v -> !MediaSignalEra.matches(v.getPublishedOn(), v.getTitle(), selectedEra.getKey(), v.getSubsection()));
            }
            if (subKey != null) {
                filtered.removeIf(video -> !MediaSubsection.matches(
                        activeTab, subKey, video.getTitle(), video.getChannelId(), video.getSubsection()));
            }
            if (selectedShortsCategory != null) {
                filtered.removeIf(video -> MediaShortsCategory.effective(
                        video.getTitle(), video.getChannelId(), video.getSubsection()) != selectedShortsCategory);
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
        int current = Math.min(totalPages, Math.max(1, page));
        int fromIdx = (current - 1) * pageSize;
        int toIdx = Math.min(fromIdx + pageSize, total);
        List<MediaDto> pageItems = total == 0 ? List.of() : archive.subList(fromIdx, toIdx);
        List<MediaDto> videos = shortsOnly ? List.of() : media.detach(pageItems);
        List<MediaDto> shorts = List.of();
        if (shortsOnly) {
            shorts = media.detach(pageItems);
        } else if (all) {
            List<MediaDto> latestShorts;
            if (!"latest".equals(sortKey)) {
                latestShorts = new ArrayList<>(shortForm);
                MediaOrdering.sort(latestShorts, "latest");
            } else {
                latestShorts = shortForm;
            }
            shorts = media.detach(latestShorts.subList(0, Math.min(SHORTS_PREVIEW, latestShorts.size())));
        }
        List<MediaDto> shown = new ArrayList<>(videos);
        shown.addAll(shorts);
        attachMemberBadges(shown, artists);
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
        model.addAttribute("mediaCatalogJson", catalogJson(visibleCatalog(featured, recommendations, suggestions, shorts, videos), true));
        model.addAttribute("mediaPickCatalogJson", "[]");
        model.addAttribute("pickDateFilter", Map.of("from", "", "to", "", "hasDateFilter", false));
        List<Map<String, Object>> unitOptions = resultsPartial ? List.of() : safeUnitOptions();
        List<ChemistryDto> chemistries = resultsPartial ? List.of() : safeChemistries();
        List<ChemistryGroupDto> chemistryGroups = resultsPartial ? List.of() : safeChemistryGroups();
        model.addAttribute("unitCheckboxOptions", unitOptions);
        model.addAttribute("chemistryNamesJson", MemberSetCatalogJson.chemistry(chemistries, chemistryGroups));
        model.addAttribute("unitRosterJson", MemberSetCatalogJson.units(unitOptions));
        model.addAttribute("openMediaAdd", add != null && (add.equals("1") || add.equalsIgnoreCase("true")));
        bindPager(model, total, shortsOnly ? shorts.size() : videos.size(), current, totalPages);
        String eraKey = selectedEra == null ? null : selectedEra.getKey();
        String shortsKey = selectedShortsCategory == null ? "" : selectedShortsCategory.getKey();
        String filterQuery = mediaQuery(tab, sortKey, query, selectedMembers, rangeStart, rangeEnd, legacyShortsFilter, eraKey);
        if (selectedShortsCategory != null) filterQuery += "&shortsCategory=" + shortsKey;
        if (subKey != null) filterQuery += "&sub=" + encode(subKey);
        model.addAttribute("fiveMediaColumns", fiveColumns);
        model.addAttribute("mediaArchiveColumns", fiveColumns ? 5 : 3);
        model.addAttribute("mediaQuery", fiveColumns ? filterQuery + "&cols=5" : filterQuery);
        String requestQuery = request.getQueryString();
        model.addAttribute("mediaEditReturnTo", requestQuery == null ? "/media/official" : "/media/official?" + requestQuery);
        model.addAttribute("shortsTabHref", "/media/official?tab=shorts" + mediaQuery("", sortKey, query, selectedMembers, rangeStart, rangeEnd, false, null));
        model.addAttribute("signalEra", selectedEra == null ? "" : selectedEra.getKey());
        model.addAttribute("hasSignalEra", selectedEra != null);
        model.addAttribute("signalEras", signalEraTabs(sortKey, query, selectedMembers, rangeStart, rangeEnd, selectedEra, fiveColumns));
        model.addAttribute("shortsCategory", shortsKey);
        model.addAttribute("hasShortsCategory", selectedShortsCategory != null);
        if (shortsTab) {
            String suffix = mediaQuery("", sortKey, query, selectedMembers, rangeStart, rangeEnd, false, null);
            model.addAttribute("shortsCategories", shortsCategoryTabs(selectedShortsCategory, suffix));
        }
        boolean subsectionTab = MediaSubsection.supported(tab);
        model.addAttribute("hasSubsections", subsectionTab);
        model.addAttribute("subsectionLabel", subsectionTab ? MediaSubsection.groupLabel(tab) : "");
        model.addAttribute("subsections", subsectionTab
                ? subsectionTabs(tab, sortKey, query, selectedMembers, rangeStart, rangeEnd, subKey, fiveColumns) : List.of());
        model.addAttribute("subsection", subKey == null ? "" : subKey);
        model.addAttribute("hasSubsection", subKey != null);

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
        model.addAttribute("memberPickerOptions", resultsPartial ? List.of() : portraitOptions(artists, selectedMembers));
        model.addAttribute("editMemberOptions", resultsPartial ? List.of() : portraitOptions(artists, List.of()));
        model.addAttribute("hasActiveFilters", memberFiltered || dateFiltered || !query.isEmpty() || !"latest".equals(sortKey) || legacyShortsFilter || subKey != null);
        model.addAttribute("videos", videos);
        model.addAttribute("hasVideos", total > 0);
        model.addAttribute("total", total);
        return "archive/media";
    }

    // TODO: 다음 PR에서 이전 API 주소 매핑을 제거한다.
    @GetMapping(value = {"/api/media/official/pick-catalog", "/media/pick-catalog.json"}, produces = "application/json")
    @ResponseBody
    public String pickCatalogJson(@RequestParam(defaultValue = "false") boolean includeShorts) {
        return catalogCache.getOrLoadText(includeShorts ? "pick-shorts" : "pick-long",
                () -> pickJson(includeShorts));
    }

    private String pickJson(boolean includeShorts) {
        List<MediaDto> videos = new ArrayList<>();
        for (MediaDto video : media.listAll()) {
            boolean isShort = shortForm(video);
            if (isShort && !includeShorts) continue;
            MediaDto copy = MediaService.copyOf(video);
            if (isShort) copy.setTab(MediaTab.SHORTS.getKey());
            videos.add(copy);
        }
        List<Map<String, Object>> rows = new ArrayList<>(videos.size());
        for (MediaDto video : videos) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", video.getId() == null ? 0L : video.getId());
            row.put("youtubeId", video.getYoutubeId());
            row.put("tab", video.getTab());
            row.put("tabLabel", video.getTabLabel());
            if (MediaTab.SIGNAL.getKey().equals(video.getTab())) {
                MediaSignalEra pinned = MediaSignalEra.fromKey(video.getSubsection());
                row.put("signalEra", pinned != null ? pinned.getKey()
                        : MediaSignalEra.from(video.getPublishedOn(), video.getTitle()).getKey());
            }
            row.put("title", video.getTitle() == null ? "" : video.getTitle());
            row.put("publishedOn", video.getPublishedOn() == null ? "" : video.getPublishedOn());
            row.put("publishedLabel", video.getPublishedLabel());
            row.put("duration", video.getDuration() == null ? "" : video.getDuration());
            row.put("views", video.getViews() == null ? 0L : video.getViews());
            row.put("viewCountFmt", video.getViewCountFmt() == null ? "" : video.getViewCountFmt());
            String cast = expandedCast(video, null);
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
                                          @RequestParam(defaultValue = "") String tab) {
        if (!youtubeId.matches("[A-Za-z0-9_-]{11}")) return "[]";
        MediaDto anchor = media.findOne(MediaTab.from(tab), youtubeId).orElse(null);
        if (anchor == null) return "[]";
        List<MediaDto> candidates = media.allByTab(anchor.getTab()).stream()
                .filter(video -> belongsToTab(video, anchor.getTab()))
                .toList();
        List<MediaDto> chosen = media.detach(MediaRecommendations.choose(anchor, candidates));
        if (chosen.isEmpty()) return "[]";
        attachMemberBadges(chosen, loadArtists());
        return catalogJson(chosen, true);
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
        return memberBadges(String.join(",", cast), artistRepository.findAll());
    }

    @GetMapping("/media/official/{youtubeId}")
    public String mediaDetail(@PathVariable String youtubeId,
                              Model model) throws IOException {
        MediaDto video = media.findOne(MediaTab.MV, youtubeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "영상이 없습니다."));
        MediaTab videoTab = MediaTab.from(video.getTab());
        model.addAttribute("currentTab", videoTab.getKey());
        model.addAttribute("tabNameKo", videoTab.getKor());
        model.addAttribute("shortsVideo", videoTab == MediaTab.SHORTS);
        model.addAttribute("video", video);
        model.addAttribute("related", media.related(videoTab, youtubeId, 8));

        List<String> names = splitNames(video.getArtistNames());
        List<Schedule> relatedSchedules = names.isEmpty()
                ? List.of()
                : scheduleRepository.findDistinctByArtistNames(names);
        model.addAttribute("relatedSchedules", relatedSchedules);
        model.addAttribute("taggedArtists", artistRepository.findAll().stream()
                .filter(a -> names.contains(a.getName()))
                .toList());
        return "archive/media_detail";
    }

    @GetMapping("/media/official/new")
    public String newMediaForm(@RequestParam(defaultValue = "mv") String tab,
                               HttpServletRequest request,
                               HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        String key = MediaTab.from(tab).getKey();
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
        String tab = form != null ? form.normalizedTab() : "mv";
        String rawId = form != null && form.getYoutubeId() != null ? form.getYoutubeId() : "";
        String ytId = YoutubeIdExtractor.extract(rawId);
        String lookupError = null;
        if (ytId == null || ytId.isBlank() || !ytId.matches("^[a-zA-Z0-9_-]{11}$")) {
            binding.rejectValue("youtubeId", "invalid", "유효한 유튜브 ID 또는 URL을 입력하세요.");
        } else {
            form.setYoutubeId(ytId);
            boolean needsLookup = blank(form.getTitle())
                    || blank(form.getDuration()) || "03:00".equals(form.getDuration())
                    || form.getViews() == null || form.getViews() == 0L
                    || blank(form.getPublishedOn());
            Map<String, Object> info = needsLookup ? media.makeYoutubeInfo(ytId) : Map.of();
            if (info == null) info = Map.of();
            if (blank(form.getTitle())) {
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
            if (Boolean.FALSE.equals(info.get("ok")) && info.get("error") != null) {
                lookupError = info.get("error").toString();
            }
        }

        if (form.getTitle() == null || form.getTitle().isBlank()) {
            binding.rejectValue("title", "required",
                    lookupError != null ? lookupError : "영상 제목을 확인한 뒤 다시 저장해 주세요.");
        }

        if (binding.hasErrors()) {
            String message = firstBindingMessage(binding, "영상을 등록하지 못했습니다.");
            if (wantsAjax(request)) {
                return org.springframework.http.ResponseEntity.badRequest()
                        .contentType(org.springframework.http.MediaType.TEXT_PLAIN)
                        .body(message);
            }
            return "redirect:/media/official?tab=" + tab + "&add=1";
        }

        media.registerMedia(tab, form, String.join(",", selectedArtists));
        if (wantsAjax(request)) return org.springframework.http.ResponseEntity.noContent().build();
        return "redirect:" + (isMediaListLocation(returnTo) ? returnTo : "/media/official?tab=" + tab);
    }

    @PostMapping({"/media/official/{youtubeId}/delete", "/media_delete"})
    public String deleteMedia(@RequestParam String tab,
                              @PathVariable(required = false) String youtubeId,
                              @RequestParam(name = "youtubeId", required = false) String legacyYoutubeId,
                              HttpServletRequest request,
                              HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        String t = MediaTab.from(tab).getKey();
        media.remove(t, writeYoutubeId(youtubeId, legacyYoutubeId));
        return "redirect:/media/official?tab=" + t;
    }

    @GetMapping("/media/official/{youtubeId}/edit")
    public String editMediaForm(@PathVariable String youtubeId, HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        MediaDto video = media.findOne(MediaTab.MV, youtubeId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "영상이 없습니다."));
        return "redirect:/media/official?tab=" + video.normalizedTab() + "&edit=" + video.getYoutubeId();
    }

    @PostMapping({"/media/official/{youtubeId}/edit", "/media_update"})
    public Object updateMedia(@PathVariable(required = false) String youtubeId,
                              @RequestParam(name = "youtubeId", required = false) String legacyYoutubeId,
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
        boolean updated = media.updateDetails(writeYoutubeId(youtubeId, legacyYoutubeId), description, publishedOn, names, tab, subsection);
        if (wantsAjax(request)) {
            return updated ? org.springframework.http.ResponseEntity.noContent().build()
                    : org.springframework.http.ResponseEntity.status(404).body("수정할 영상을 찾을 수 없습니다.");
        }
        if (isMediaListLocation(returnTo)) return "redirect:" + returnTo;
        return "redirect:/media/official?tab=" + normalizeTab(tab);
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
                {"views", "조회순"},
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

    private static boolean matchesMembers(String artistNames, List<String> selected, boolean allMembersSelected) {
        if (selected == null || selected.isEmpty()) return true;
        List<String> cast = splitNames(artistNames);
        if (MemberPortraitOptions.coversFullLineup(cast)) return allMembersSelected;
        Set<String> names = new LinkedHashSet<>();
        for (String name : cast) names.add(MediaOrdering.memberKey(name));
        for (String member : selected) {
            if (names.contains(MediaOrdering.memberKey(member))) return true;
        }
        return false;
    }

    private void attachMemberBadges(List<MediaDto> videos, List<Artist> artists) {
        for (MediaDto video : videos) {
            video.setMemberBadges(memberBadges(expandedCast(video, null), artists));
        }
    }

    /** 저장된 출연에 제목·설명·해시태그의 멤버, 케미, 유닛 구성원을 보탠다. */
    private String expandedCast(MediaDto video, String extraDescription) {
        return MediaCastNames.expand(video, extraDescription, groupCast::membersMentioned);
    }

    private List<Map<String, Object>> memberBadges(String artistNames, List<Artist> artists) {
        List<String> names = splitNames(artistNames);
        if (MemberPortraitOptions.coversFullLineup(names)) {
            return List.of(fullLineupBadge());
        }
        List<Map<String, Object>> badges = new ArrayList<>();
        for (String name : names) {
            Artist matched = null;
            for (Artist artist : artists) {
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

    private static Map<String, Object> fullLineupBadge() {
        return Map.of("name", MemberSetCatalogJson.GROUP_LABEL, "fullLineup", true);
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
        model.addAttribute("hasMediaPager", totalPages > 1);
        model.addAttribute("mediaTotal", total);
        model.addAttribute("mediaPageCount", pageCount);
        model.addAttribute("mediaPageDisplay", current);
        model.addAttribute("mediaTotalPages", totalPages);
        model.addAttribute("hasMediaPrev", current > 1);
        model.addAttribute("hasMediaNext", current < totalPages);
        model.addAttribute("mediaPrevPage", Math.max(1, current - 1));
        model.addAttribute("mediaNextPage", current + 1);
        List<Map<String, Object>> pages = new ArrayList<>();
        int start = Math.max(1, current - 2);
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
        List<Map<String, Object>> rows = new ArrayList<>();
        for (MediaDto video : videos) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", video.getId() == null ? 0L : video.getId());
            row.put("youtubeId", video.getYoutubeId());
            row.put("channelId", video.getChannelId() == null ? "" : video.getChannelId());
            row.put("tab", video.getTab());
            row.put("subsection", video.getSubsection() == null ? "" : video.getSubsection());
            row.put("tabLabel", video.getTabLabel());
            row.put("subsectionLabel", video.getSubsectionLabel());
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
            row.put("views", video.getViews() == null ? 0L : video.getViews());
            row.put("viewCountFmt", video.getViewCountFmt() == null ? "" : video.getViewCountFmt());
            row.put("artistNames", video.getArtistNames() == null ? "" : video.getArtistNames());
            row.put("memberBadges", video.getMemberBadges() == null ? List.of() : video.getMemberBadges());
            rows.add(row);
        }
        try {
            return objectMapper.writeValueAsString(rows).replace("<", "\\u003c");
        } catch (JsonProcessingException ex) {
            return "[]";
        }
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

    private static List<Map<String, Object>> signalEraTabs(
            String sort,
            String query,
            List<String> members,
            LocalDate from,
            LocalDate to,
            MediaSignalEra selected,
            boolean fiveColumns
    ) {
        String suffix = mediaQuery("", sort, query, members, from, to, false, null) + (fiveColumns ? "&cols=5" : "");
        List<Map<String, Object>> tabs = new ArrayList<>();
        tabs.add(subTab("전체", "/media/official?tab=signal" + suffix, selected == null));
        for (MediaSignalEra era : MediaSignalEra.values()) {
            tabs.add(subTab(era.getLabel(), "/media/official?tab=signal&era=" + era.getKey() + suffix, selected == era));
        }
        return tabs;
    }

    private static List<Map<String, Object>> subsectionTabs(
            String tab,
            String sort,
            String query,
            List<String> members,
            LocalDate from,
            LocalDate to,
            String selected,
            boolean fiveColumns
    ) {
        String suffix = mediaQuery("", sort, query, members, from, to, false, null) + (fiveColumns ? "&cols=5" : "");
        List<Map<String, Object>> tabs = new ArrayList<>();
        tabs.add(subTab("전체", "/media/official?tab=" + tab + suffix, selected == null));
        for (MediaSubsection.Choice choice : MediaSubsection.choices(tab)) {
            tabs.add(subTab(choice.label(), "/media/official?tab=" + tab + "&sub=" + choice.key() + suffix, choice.key().equals(selected)));
        }
        return tabs;
    }

    private static List<Map<String, Object>> shortsCategoryTabs(MediaShortsCategory selected, String suffix) {
        List<Map<String, Object>> tabs = new ArrayList<>();
        String base = "/media/official?tab=shorts";
        tabs.add(subTab("전체", base + suffix, selected == null));
        for (MediaShortsCategory category : MediaShortsCategory.values()) {
            tabs.add(subTab(category.getLabel(), base + "&shortsCategory=" + category.getKey() + suffix, selected == category));
        }
        return tabs;
    }

    private static Map<String, Object> subTab(String label, String href, boolean active) {
        Map<String, Object> row = new LinkedHashMap<>();
        row.put("label", label);
        row.put("href", href);
        row.put("active", active);
        return row;
    }

    private String normalizeTab(String tab) {
        return switch (tab.toLowerCase()) {
            case "all", "mv", "signal", "behind", "secret", "shorts", "music", "fancam", "contents", "external" -> tab.toLowerCase();
            default -> "mv";
        };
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
        return !MediaTab.SIGNAL.getKey().equals(tab)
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
