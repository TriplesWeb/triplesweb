package com.example.triplesweb.service;

import com.example.triplesweb.dto.ChemistryDto;
import com.example.triplesweb.dto.EventListCard;
import com.example.triplesweb.dto.EventSectionGroupDto;
import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.dto.ShopListCard;
import com.example.triplesweb.entity.Archive;
import com.example.triplesweb.entity.Article;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.media.MediaNavLabels;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.navigation.SiteNavigation;
import com.example.triplesweb.repository.AlbumRepository.SearchTrack;
import com.example.triplesweb.util.ArchiveCardImages;
import com.example.triplesweb.util.MemberPortraitOptions;
import com.example.triplesweb.util.ImageUrls;
import com.example.triplesweb.util.MediaSearch;
import com.example.triplesweb.util.MediaOrdering;
import com.example.triplesweb.entity.UnitMember;
import java.time.format.DateTimeFormatter;
import com.example.triplesweb.util.ObjektLinks;
import com.example.triplesweb.util.ObjektSeasonCodes;
import com.example.triplesweb.util.SearchQuery;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.DateTimeException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/**
 * 헤더 전역 검색. 멤버와 사이트 각 분류의 검색 결과를 한 페이지에 모은다.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class SiteSearchService {

    public static final int LIMIT = 8;
    static final int OBJEKT_LIMIT = 5;
    static final int INFO_SCHEDULE_LIMIT = 5;
    static final int YOUTUBE_LIMIT = 5;
    static final int MAX_UNIT_CARDS = 6;
    static final List<String> TAB_IDS = List.of("media", "info", "schedule", "cosmo");
    private static final Pattern DATE = Pattern.compile("(?<!\\d)(\\d{4})[.\\-/](\\d{1,2})[.\\-/](\\d{1,2})(?!\\d)");

    private final ArtistSnapshotService artists;
    private final AlbumService albums;
    private final UnitService units;
    private final ChemistryService chemistry;
    private final ObjektService objekts;
    private final GravityService gravity;
    private final ArticleService articles;
    private final ArchiveService archives;
    private final MediaService media;
    private final EventService events;
    private final ShopService shop;
    private final SiteCalendarService calendar;
    private final CalendarDecorationService decorations;

    public record Suggestion(String label, String type, String href) {}
    private record Candidate(Suggestion suggestion, SearchQuery.IndexedField[] fields,
                             SearchQuery.IndexedField label, int typeOrder, LocalDate until) {}
    private volatile List<Candidate> suggestions = List.of();
    private volatile LocalDate suggestionDay;

    private static final List<SiteNavigation.Link> NAV_LINKS = SiteNavigation.PRIMARY.stream()
            .flatMap(section -> Stream.concat(
                    section.href().isBlank() ? Stream.empty() :
                            Stream.of(new SiteNavigation.Link(section.label(), section.href())),
                    section.items().stream().flatMap(item -> Stream.concat(
                            item.href().isBlank() ? Stream.empty() :
                                    Stream.of(new SiteNavigation.Link(item.label(), item.href())),
                            item.children().stream()))))
            .toList();

    public static List<SiteNavigation.Link> shortcuts(String keyword) {
        SearchQuery query = SearchQuery.of(keyword);
        return NAV_LINKS.stream().filter(link -> query.matches(link.label())).limit(8).toList();
    }

    public void refreshSuggestions() {
        List<Candidate> previous = suggestions;
        List<Candidate> candidates = new ArrayList<>();
        candidates.addAll(loadSuggestionGroup(previous, "멤버", this::memberSuggestions));
        candidates.addAll(loadSuggestionGroup(previous, "유닛", this::unitSuggestions));
        candidates.addAll(loadSuggestionGroup(previous, "앨범", this::albumSuggestions));
        candidates.addAll(loadSuggestionGroup(previous, "일정", this::scheduleSuggestions));
        suggestions = List.copyOf(candidates);
        suggestionDay = calendar.today();
    }

    public List<Suggestion> suggest(String keyword) {
        SearchQuery query = SearchQuery.of(keyword);
        if (query.raw().isEmpty()) return List.of();
        LocalDate today = calendar.today();
        if (suggestionDay != null && !today.equals(suggestionDay)) refreshSuggestions();
        boolean oneChar = query.raw().codePointCount(0, query.raw().length()) == 1;
        List<Candidate> matched = new ArrayList<>();
        for (SiteNavigation.Link link : shortcuts(keyword)) {
            if (oneChar && query.rank(link.label()) > 1) continue;
            SearchQuery.IndexedField label = SearchQuery.index(link.label());
            matched.add(new Candidate(new Suggestion(link.label(), "바로가기", link.href()),
                    new SearchQuery.IndexedField[]{label}, label, 0, null));
        }
        for (Candidate item : suggestions) {
            if (item.until() != null && item.until().isBefore(today)) continue;
            if (!query.matches(item.fields()) && !query.matches(item.label())) continue;
            int rank = Math.min(query.rank(item.fields()), query.rank(item.label()));
            if (oneChar && rank > 1) continue;
            matched.add(item);
        }
        return matched.stream()
                .sorted(Comparator
                        .comparingInt((Candidate item) -> Math.min(query.rank(item.fields()),
                                query.rank(item.label())))
                        .thenComparingInt(Candidate::typeOrder)
                        .thenComparing(item -> item.suggestion().label()))
                .map(Candidate::suggestion)
                .distinct()
                .limit(8).toList();
    }

    private List<Candidate> loadSuggestionGroup(List<Candidate> previous, String type,
                                                Supplier<List<Candidate>> loader) {
        try {
            return loader.get();
        } catch (RuntimeException ex) {
            log.warn("{} 자동완성 갱신 실패 ({})", type, ex.getClass().getSimpleName());
            return previous.stream().filter(item -> type.equals(item.suggestion().type())
                    || ("앨범".equals(type) && "수록곡".equals(item.suggestion().type()))
                    || ("일정".equals(type) && item.until() != null)).toList();
        }
    }

    private List<Candidate> memberSuggestions() {
        List<Candidate> candidates = new ArrayList<>();
        for (Artist artist : artists.findAll()) {
            candidates.add(candidate(new Suggestion(artist.getName(), "멤버",
                    "/about/members?tab=member-" + artist.getArtistId()), memberFields(artist), 1, null));
        }
        return candidates;
    }

    private List<Candidate> unitSuggestions() {
        List<Candidate> candidates = new ArrayList<>();
        var aliases = unitAliases();
        for (Unit unit : units.listVisible()) {
            candidates.add(candidate(new Suggestion(unit.getUnitName(), "유닛",
                    "/about/units?tab=unit-" + unit.getUnitId()), unitFields(unit, aliases), 2, null));
        }
        return candidates;
    }

    private List<Candidate> albumSuggestions() {
        List<Candidate> candidates = new ArrayList<>();
        var seenAlbums = new HashSet<Long>();
        for (var row : albums.searchTracks()) {
            String href = "/about/albums/" + row.getAlbumId();
            if (row.getTrackTitle() != null) candidates.add(candidate(
                    new Suggestion(row.getTrackTitle() + " · " + row.getAlbumName(), "수록곡", href),
                    new String[]{row.getTrackTitle()}, 4, null));
            if (seenAlbums.add(row.getAlbumId())) {
                candidates.add(candidate(new Suggestion(row.getAlbumName(), "앨범", href),
                        new String[]{row.getAlbumName()}, 3, null));
            }
        }
        return candidates;
    }

    private List<Candidate> scheduleSuggestions() {
        List<Candidate> candidates = new ArrayList<>();
        var source = calendarItems();
        for (var item : source.items()) {
            if (!item.end().isBefore(source.today()) && item.start().isBefore(source.today().plusDays(60))) {
                candidates.add(candidate(new Suggestion(item.title(), item.categoryLabel(), item.href()),
                        new String[]{item.title(), item.unitName(), item.shortTitle(), item.categoryLabel()},
                        5, item.end()));
            }
        }
        if (source.incomplete() && candidates.isEmpty()) {
            throw new IllegalStateException("일정 자동완성 자료를 가져오지 못했습니다.");
        }
        return candidates;
    }

    /** 모든 분류를 한 번에 계산한다. */
    public Page search(String keyword, String tab) {
        return buildPage(keyword, tab, false);
    }

    /**
     * 첫 응답용. About·활성 분류만 계산하고 나머지 분류는 {@link #searchTab}으로 나중에 채우도록 비워 둔다.
     * 활성 분류의 결과와 그 순서는 {@link #search}와 같다.
     */
    public Page searchInitial(String keyword, String tab) {
        return buildPage(keyword, tab, true);
    }

    /** 한 분류의 결과만 계산한다. 첫 응답에서 미룬 분류를 채울 때 쓴다. */
    public Tab searchTab(String keyword, String tabId) {
        String query = keyword == null ? "" : keyword.substring(0, Math.min(keyword.length(), 160)).strip();
        String id = tabId == null ? "" : tabId.trim().toLowerCase(Locale.ROOT);
        if (query.isEmpty() || !TAB_IDS.contains(id)) return null;
        try {
            return switch (id) {
                case "cosmo" -> {
                    CosmoResults cosmo = cosmoHits(query);
                    yield tabOf("cosmo", "코스모", cosmoMoreHref(cosmo, query), cosmo.hits(), query);
                }
                case "media" -> {
                    MediaResults results = mediaHits(query);
                    yield new Tab(id, labelOf(id), "/search?keyword=" + encode(query) + "&tab=" + id,
                            results.moreHref(), results.hits(), false, false, false,
                            results.total(), results.truncated(), results.extra());
                }
                case "info" -> tabOf("info", "정보", "", infoHits(query), query);
                default -> tabOf("schedule", "일정", "", scheduleHits(query), query);
            };
        } catch (RuntimeException ex) {
            log.warn("통합 검색 {} 조회 실패 ({})", id, ex.getClass().getSimpleName());
            return new Tab(id, labelOf(id), "/search?keyword=" + encode(query) + "&tab=" + id, "", List.of(), false, false, true);
        }
    }

    private Page buildPage(String keyword, String tab, boolean deferInactive) {
        String query = keyword == null ? "" : keyword.substring(0, Math.min(keyword.length(), 160)).strip();
        String active = normalizeTab(tab, query);
        if (query.isEmpty()) {
            return emptyPage(query, active);
        }
        List<Member> members = memberResults(query);
        CompletableFuture<AboutResults> about = CompletableFuture.supplyAsync(() -> aboutHits(query));
        Map<String, CompletableFuture<Tab>> pending = new LinkedHashMap<>();
        for (String id : TAB_IDS) {
            if (deferInactive && !id.equals(active) && !("all".equals(active) && "media".equals(id))) continue;
            pending.put(id, CompletableFuture.supplyAsync(() -> searchTab(query, id)));
        }
        AboutResults aboutResults = about.join();
        List<Tab> tabs = new ArrayList<>();
        int aboutTotal = aboutResults.totalHits() + members.size() + aboutResults.units().size();
        tabs.add(new Tab("about", "About 트리플에스", "/search?keyword=" + encode(query) + "&tab=about",
                "", aboutResults.hits(), false, false, aboutResults.failed(), aboutTotal, aboutResults.totalHits(),
                false, List.of()));
        for (String id : TAB_IDS) {
            CompletableFuture<Tab> done = pending.get(id);
            tabs.add(done != null ? done.join() : deferredTab(id, query));
        }
        String activeTab = active;
        List<Tab> marked = tabs.stream().map(item -> item.withActive(item.id.equals(activeTab)))
                .sorted(Comparator.comparingInt(item -> item.isHasHits() ? 0 : item.isDeferred() ? 1 : 2)).toList();
        return new Page(query, active, marked, members, aboutResults.units());
    }

    private Tab deferredTab(String id, String query) {
        return new Tab(id, labelOf(id), "/search?keyword=" + encode(query) + "&tab=" + id, moreOf(id, query),
                List.of(), false, true);
    }

    private Tab tabOf(String id, String label, String moreHref, List<Hit> hits, String query) {
        return new Tab(id, label, "/search?keyword=" + encode(query) + "&tab=" + id, moreHref, hits, false);
    }

    private Page emptyPage(String query, String active) {
        List<Tab> tabs = TAB_IDS.stream()
                .map(id -> new Tab(id, labelOf(id), "/search?tab=" + id, moreOf(id, query), List.of(), id.equals(active)))
                .toList();
        return new Page(query, active, tabs, List.of());
    }

    private static String labelOf(String id) {
        return switch (id) {
            case "cosmo" -> "코스모";
            case "media" -> "미디어";
            case "info" -> "정보";
            case "schedule" -> "일정";
            default -> "코스모";
        };
    }

    private static String moreOf(String id, String query) {
        String encoded = encode(query);
        return switch (id) {
            case "cosmo" -> "/cosmo/objekts?search=" + encoded;
            default -> "";
        };
    }

    private List<Member> memberResults(String query) {
        List<Artist> matched = new ArrayList<>();
        if (query.codePointCount(0, query.length()) < 2) return List.of();
        for (Artist artist : safeList(() -> artists.findAll())) {
            if (SearchQuery.of(query).matches(SearchQuery.indexAll(memberFields(artist)))) {
                matched.add(artist);
            }
        }
        matched.sort((a, b) -> Boolean.compare(exactName(b, query), exactName(a, query)));
        List<Member> members = new ArrayList<>(matched.size());
        for (Artist artist : matched) {
            members.add(new Member(
                    blankTo(artist.getName(), artist.getEngName()),
                    blankTo(artist.getEngName(), ""),
                    artist.getDisplayProfileImage(),
                    "/about/members?tab=member-" + artist.getArtistId()));
        }
        return members;
    }

    private static boolean exactName(Artist artist, String query) {
        return query != null && (query.equalsIgnoreCase(blankTo(artist.getName(), ""))
                || query.equalsIgnoreCase(blankTo(artist.getEngName(), ""))
                || query.equalsIgnoreCase(blankTo(artist.getRealName(), "")));
    }

    private static String[] memberFields(Artist artist) {
        var fields = new ArrayList<>(MemberPortraitOptions.memberSearchTerms(artist.getName()));
        fields.add(artist.getName());
        fields.add(artist.getEngName());
        fields.add(artist.getRealName());
        return fields.toArray(String[]::new);
    }

    private Map<String, List<String>> unitAliases() {
        Map<String, List<String>> result = new HashMap<>();
        for (var item : safeList(decorations::findAll)) {
            if ("UNIT".equals(item.kind()) && item.unitName() != null && item.title() != null) {
                result.computeIfAbsent(SearchQuery.normalize(item.unitName()), ignored -> new ArrayList<>())
                        .add(SiteCalendarService.shortTitle(SiteCalendarService.Kind.UNIT, item.title(), ""));
            }
        }
        return result;
    }

    private static String[] unitFields(Unit unit, Map<String, List<String>> aliases) {
        var fields = new ArrayList<>(aliases.getOrDefault(SearchQuery.normalize(unit.getUnitName()), List.of()));
        fields.add(unit.getUnitName());
        fields.add(unit.getSmallName());
        return fields.toArray(String[]::new);
    }

    public record UnitCard(String name, String abbreviation, String date, String image, String href,
                           List<UnitArtist> members, List<SiteNavigation.Link> links) {
        public boolean isHasImage() { return image != null && !image.isBlank() && !ImageUrls.PLACEHOLDER.equals(image); }
        public boolean isHasLinks() { return links != null && !links.isEmpty(); }
    }

    public record UnitArtist(String name, String image, String href, String color) {
        public boolean isHasImage() { return image != null && !image.isBlank() && !ImageUrls.PLACEHOLDER.equals(image); }
    }

    private record AboutResults(List<Hit> hits, List<UnitCard> units, int totalHits, boolean failed) {}

    private UnitCard unitCard(Unit unit, Map<String, List<String>> aliases, IndexedMedia[] mediaSnapshot,
                              List<IndexedSchedule> schedules, LocalDate today) {
        String href = "/about/units?tab=unit-" + unit.getUnitId();
        var members = unit.getUnitMembers().stream().map(UnitMember::getArtist).filter(Objects::nonNull)
                .sorted(Comparator.comparing(Artist::getArtistId, Comparator.nullsLast(Comparator.naturalOrder())))
                .map(artist -> new UnitArtist(artist.getName(), artist.getDisplayProfileImage(),
                        "/about/members?tab=member-" + artist.getArtistId(), safeColor(artist.getColor()))).toList();
        List<SiteNavigation.Link> links = new ArrayList<>();
        unit.getDisplayAlbums().stream().filter(album -> album.getAlbumId() != null)
                .findFirst().ifPresent(album -> links.add(new SiteNavigation.Link("앨범", "/about/albums/" + album.getAlbumId())));
        List<String> candidates = unitCandidateNames(unit, aliases);
        String matchedMediaQuery = findMatchingUnitMediaQuery(candidates, mediaSnapshot);
        if (!matchedMediaQuery.isEmpty()) {
            links.add(new SiteNavigation.Link("공식 미디어", "/media/official?q=" + encode(matchedMediaQuery)));
        }
        String scheduleHref = findMatchingUnitScheduleHref(unit, candidates, schedules, today);
        if (!scheduleHref.isEmpty()) {
            links.add(new SiteNavigation.Link("일정", scheduleHref));
        }
        String name = blankTo(unit.getUnitName(), "유닛");
        String abbreviation = blankTo(unit.getSmallName(), "");
        return new UnitCard(name, abbreviation.isEmpty() || name.equalsIgnoreCase(abbreviation) ? null : abbreviation,
                blankTo(unit.getFormationDate(), blankTo(unit.getDebutDate(), null)),
                unit.getDisplayUnitImage(), href, members, List.copyOf(links));
    }

    private static List<String> unitCandidateNames(Unit unit, Map<String, List<String>> aliases) {
        List<String> names = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        addCandidateName(names, seen, unit.getUnitName());
        addCandidateName(names, seen, unit.getSmallName());
        for (String alias : aliases.getOrDefault(SearchQuery.normalize(unit.getUnitName()), List.of())) {
            addCandidateName(names, seen, alias);
        }
        return names;
    }

    private static void addCandidateName(List<String> names, Set<String> seen, String value) {
        if (value == null || value.isBlank()) return;
        String trimmed = value.strip();
        if (seen.add(SearchQuery.normalize(trimmed))) names.add(trimmed);
    }

    private static String findMatchingUnitMediaQuery(List<String> candidates, IndexedMedia[] mediaSnapshot) {
        if (mediaSnapshot == null || mediaSnapshot.length == 0) return "";
        for (String candidate : candidates) {
            for (IndexedMedia indexed : mediaSnapshot) {
                MediaDto item = indexed.item();
                if (!item.isSocial() && MediaSearch.matches(item.getTitle(), candidate)) {
                    return candidate;
                }
            }
        }
        return "";
    }

    private static String findMatchingUnitScheduleHref(Unit unit, List<String> candidates,
                                                       List<IndexedSchedule> schedules, LocalDate today) {
        if (schedules == null || schedules.isEmpty() || today == null) return "";
        String normalizedUnit = SearchQuery.normalize(unit.getUnitName());
        List<SearchQuery> queries = candidates.stream()
                .filter(name -> name.codePointCount(0, name.length()) >= 2 || normalizedUnit.equals(SearchQuery.normalize(name)))
                .map(SearchQuery::of)
                .filter(parsed -> !parsed.raw().isEmpty())
                .toList();
        return schedules.stream()
                .filter(indexed -> !indexed.item().repeatYearly() || !indexed.item().start().isBefore(today))
                .filter(indexed -> (!normalizedUnit.isEmpty() && normalizedUnit.equals(SearchQuery.normalize(indexed.item().unitName())))
                        || queries.stream().anyMatch(parsed -> parsed.matches(indexed.fields())))
                .map(IndexedSchedule::item)
                .min(Comparator.comparing((SiteCalendarService.Item item) -> item.end().isBefore(today))
                        .thenComparingLong(item -> Math.abs(ChronoUnit.DAYS.between(today,
                                item.end().isBefore(today) ? item.end() : item.start()))))
                .map(SiteCalendarService.Item::href)
                .orElse("");
    }

    private static boolean unitExactMatch(Unit unit, String normalizedQuery, Map<String, List<String>> aliases) {
        if (normalizedQuery == null || normalizedQuery.isEmpty()) return false;
        return Stream.of(unitFields(unit, aliases)).filter(Objects::nonNull)
                .anyMatch(field -> normalizedQuery.equals(SearchQuery.normalize(field)));
    }

    private static Hit unitTile(Unit unit) {
        String name = blankTo(unit.getUnitName(), "유닛");
        String abbr = blankTo(unit.getSmallName(), "");
        int memberCount = unit.getUnitMembers() == null ? 0 : (int) unit.getUnitMembers().stream()
                .map(UnitMember::getArtist).filter(Objects::nonNull).count();
        String snippet = memberCount > 0
                ? (!abbr.isEmpty() && !name.equalsIgnoreCase(abbr) ? abbr + " · 멤버 " + memberCount + "명" : "멤버 " + memberCount + "명")
                : (!abbr.isEmpty() && !name.equalsIgnoreCase(abbr) ? abbr : "디멘션");
        return new Hit(name, "/about/units?tab=unit-" + unit.getUnitId(), "유닛", snippet,
                false, unit.getDisplayUnitImage());
    }

    private static String safeColor(String color) {
        return color != null && color.matches("#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})") ? color : "";
    }

    private AboutResults aboutHits(String query) {
        SearchQuery parsed = SearchQuery.of(query);
        Map<Long, Hit> albumHits = new LinkedHashMap<>();
        int failed = 0;
        try {
            for (IndexedTrack row : trackIndex(albums.searchTracks())) {
                if (parsed.matches(row.album())) {
                    albumHits.put(row.albumId(), new Hit(row.albumName(), "/about/albums/" + row.albumId(),
                            "앨범", blankTo(row.releaseDate(), "앨범"), false, row.image()));
                } else if (row.trackTitle() != null && parsed.matches(row.album(), row.track())) {
                    albumHits.putIfAbsent(row.albumId(), new Hit(row.albumName(), "/about/albums/" + row.albumId(),
                            "앨범", "수록곡 " + row.trackTitle(), false, row.image()));
                }
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("About 앨범 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        List<Hit> hits = new ArrayList<>(albumHits.values());
        List<UnitCard> unitCards = List.of();
        try {
            var aliases = unitAliases();
            String normalized = SearchQuery.normalize(query);
            boolean shortQuery = query.codePointCount(0, query.length()) < 2;
            List<Unit> matchedUnits = units.listVisible().stream()
                    .filter(unit -> parsed.matches(SearchQuery.indexAll(unitFields(unit, aliases))))
                    .sorted(Comparator.comparing(unit -> !unitExactMatch(unit, normalized, aliases)))
                    .toList();
            List<Unit> cardUnits = new ArrayList<>();
            for (Unit unit : matchedUnits) {
                boolean exact = unitExactMatch(unit, normalized, aliases);
                if ((!shortQuery || exact) && cardUnits.size() < MAX_UNIT_CARDS) {
                    cardUnits.add(unit);
                } else {
                    hits.add(unitTile(unit));
                }
            }
            if (!cardUnits.isEmpty()) {
                IndexedMedia[] mediaSnapshot = safeMediaIndex();
                CalendarSearch calendarSnapshot = safeCalendarItems();
                List<IndexedSchedule> schedules = calendarSnapshot == null ? List.of() : scheduleIndex(calendarSnapshot);
                LocalDate today = calendarSnapshot == null ? null : calendarSnapshot.today();
                unitCards = cardUnits.stream()
                        .map(unit -> unitCard(unit, aliases, mediaSnapshot, schedules, today))
                        .toList();
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("About 유닛 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        try {
            for (ChemistryDto item : chemistry.findAll()) {
                if (parsed.matches(SearchQuery.index(item.getLabel()), SearchQuery.index(item.getLabelEn()))) {
                    String pair = (blankTo(item.getMemberA(), "") + " · " + blankTo(item.getMemberB(), "")).trim();
                    String href = item.getId() == null ? "/about/chemistry" : "/about/chemistry?pair=" + item.getId();
                    hits.add(new Hit(blankTo(item.getLabel(), item.getLabelEn()), href, "케미", pair, false, item.getImageUrl()));
                }
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("About 케미 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        List<Hit> sortedHits = hits.stream().sorted(Comparator.comparing(hit -> !parsed.phraseIn(hit.getLabel()))).toList();
        List<Hit> displayHits = sortedHits.stream().limit(LIMIT).toList();
        return new AboutResults(displayHits, unitCards, sortedHits.size(),
                sortedHits.isEmpty() && unitCards.isEmpty() && failed > 0);
    }

    private IndexedMedia[] safeMediaIndex() {
        try {
            return mediaIndex();
        } catch (RuntimeException ex) {
            log.warn("유닛 공식 미디어 바로가기 확인 실패 ({})", ex.getClass().getSimpleName());
            return new IndexedMedia[0];
        }
    }

    private CalendarSearch safeCalendarItems() {
        try {
            return calendarItems();
        } catch (RuntimeException ex) {
            log.warn("유닛 일정 바로가기 확인 실패 ({})", ex.getClass().getSimpleName());
            return null;
        }
    }

    private record CosmoResults(List<Hit> hits, boolean hasMoreObjekts) {}

    private static String cosmoMoreHref(CosmoResults result, String query) {
        if (result.hits().isEmpty()) return "";
        Hit first = result.hits().get(0);
        if (first.isObjekt()) {
            SearchQuery parsed = SearchQuery.of(query);
            return result.hasMoreObjekts() && parsed.usableTokens() && parsed.tokens().size() == 1
                    ? "/cosmo/objekts?search=" + encode(query) : "";
        }
        return switch (first.getKind()) {
            case "그래비티" -> "/cosmo/gravity";
            case "교환", "분철" -> "/cosmo/trade?type=title&keyword=" + encode(query);
            case "거래" -> "/cosmo/sell?type=title&keyword=" + encode(query);
            default -> "";
        };
    }

    private volatile ObjektSearchIndex objektIndex;

    private record ObjektSearchIndex(List<Map<String, Object>> sourceRef, IndexedObjekt[] sortedDesc) {}

    private record IndexedObjekt(
            Map<String, Object> raw,
            String baseLower,
            String seasonCode,
            String composite,
            List<String> memberNumbers,
            Set<String> memberSearchTerms,
            String displayMemberLower
    ) {
        boolean matches(String q, boolean memberNumberQuery, boolean knownSeasonCode) {
            if (memberNumberQuery) return memberNumbers.contains(q);
            if (knownSeasonCode) return q.equals(seasonCode);
            if (!composite.isEmpty() && composite.contains(q)) return true;
            if (baseLower.contains(q)) return true;
            for (String term : memberSearchTerms) {
                if (term.contains(q)) return true;
            }
            return displayMemberLower.contains(q);
        }
    }

    private List<Map<String, Object>> matchTopObjekts(List<Map<String, Object>> raw, String query, int limit) {
        if (raw == null || raw.isEmpty() || query == null || query.isBlank() || limit <= 0) return List.of();
        ObjektSearchIndex index = getOrBuildObjektIndex(raw);
        SearchQuery parsed = SearchQuery.of(query);
        List<Map<String, Object>> phrases = new ArrayList<>(limit);
        List<Map<String, Object>> alternatives = new ArrayList<>(limit);
        for (IndexedObjekt item : index.sortedDesc()) {
            if (objectToken(item, parsed.phrase())) {
                phrases.add(item.raw());
                if (phrases.size() >= limit) return phrases;
            } else if (alternatives.size() < limit && !parsed.tokens().isEmpty()
                    && parsed.tokens().stream().allMatch(token -> objectToken(item, token))) {
                alternatives.add(item.raw());
            }
        }
        alternatives.stream().limit(limit - phrases.size()).forEach(phrases::add);
        return phrases;
    }

    private static boolean objectToken(IndexedObjekt item, String token) {
        if (token.isEmpty()) return false;
        if (token.matches("s[0-9]{1,2}")) return item.memberNumbers().contains(token);
        return item.matches(token, false, ObjektSeasonCodes.isKnownCode(token));
    }

    private ObjektSearchIndex getOrBuildObjektIndex(List<Map<String, Object>> raw) {
        ObjektSearchIndex existing = objektIndex;
        if (existing != null && existing.sourceRef() == raw) return existing;
        synchronized (this) {
            existing = objektIndex;
            if (existing != null && existing.sourceRef() == raw) return existing;
            List<Map<String, Object>> sorted = new ArrayList<>(raw);
            sorted.sort(Comparator.comparing((Map<String, Object> item) -> first(item, "createdAt"),
                    Comparator.reverseOrder()));
            IndexedObjekt[] entries = new IndexedObjekt[sorted.size()];
            for (int i = 0; i < sorted.size(); i++) {
                Map<String, Object> objekt = sorted.get(i);
                String season = first(objekt, "season", "seasonKey");
                String collectionNo = first(objekt, "collectionNo", "collectionNumber");
                String member = first(objekt, "member", "memberName");
                String baseLower = String.join(" ",
                        first(objekt, "searchText"), first(objekt, "collectionId"), first(objekt, "slug"),
                        first(objekt, "season"), first(objekt, "seasonKey"), first(objekt, "member"),
                        first(objekt, "memberName"), first(objekt, "artist"), first(objekt, "collectionNo"),
                        first(objekt, "class"), first(objekt, "classKey"), first(objekt, "numberValue"))
                        .toLowerCase(Locale.ROOT);
                entries[i] = new IndexedObjekt(
                        objekt,
                        baseLower,
                        ObjektSeasonCodes.code(season),
                        ObjektSeasonCodes.composite(season, collectionNo),
                        MemberPortraitOptions.objektMemberNumbers(member),
                        MemberPortraitOptions.memberSearchTerms(member),
                        MemberPortraitOptions.displayMember(member).toLowerCase(Locale.ROOT));
            }
            ObjektSearchIndex built = new ObjektSearchIndex(raw, entries);
            objektIndex = built;
            return built;
        }
    }

    private CosmoResults cosmoHits(String query) {
        List<Hit> hits = new ArrayList<>();
        int failed = 0;
        boolean hasMoreObjekts = false;
        try {
            // 멤버 상세의 오브젝트 목록과 동일하게 생성 시각이 최신인 항목부터 표시한다.
            List<Map<String, Object>> matchingObjekts = matchTopObjekts(
                    objekts.findCollections("triples"), query, OBJEKT_LIMIT + 1);
            for (Map<String, Object> objekt : matchingObjekts.stream().limit(OBJEKT_LIMIT).toList()) {
                String member = MemberPortraitOptions.displayMember(first(objekt, "member", "memberName"));
                String number = first(objekt, "collectionNo", "collectionNumber");
                String season = first(objekt, "season", "seasonKey");
                String label = (member + " " + number).trim();
                if (label.isBlank()) label = first(objekt, "collectionId", "searchText", "slug");
                String klass = first(objekt, "classKey", "class");
                String detail = klass.isBlank() ? season : season + " · " + klass;
                hits.add(new Hit(blankTo(label, "오브젝트"), ObjektLinks.detail(objekt), "오브젝트", detail,
                        true, first(objekt, "thumbnailImage", "frontImage"),
                        safeColor(first(objekt, "memberColor", "artistColor", "color")), "",
                        "", "", "", "", "", "", false, false, "", "", "", ""));
            }
            hasMoreObjekts = matchingObjekts.size() > OBJEKT_LIMIT;
        } catch (RuntimeException ex) {
            failed++;
            log.warn("오브젝트 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        try {
            for (Hit gravityHit : gravityHits(query)) {
                hits.add(gravityHit);
                if (hits.size() > LIMIT) return new CosmoResults(hits, hasMoreObjekts);
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("그래비티 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        List<String> categories = List.of("trade", "sell", "group-orders");
        List<CompletableFuture<List<Article>>> articleFutures = categories.stream()
                .map(category -> CompletableFuture.supplyAsync(() -> articleHits(category, query)))
                .toList();
        for (int i = 0; i < categories.size(); i++) {
            String category = categories.get(i);
            String kind = switch (category) {
                case "sell" -> "거래";
                case "group-orders" -> "분철";
                default -> "교환";
            };
            try {
                for (Article article : articleFutures.get(i).join()) {
                    hits.add(hit(article.getTitle(), "/cosmo/" + category + "/" + article.getId(), kind,
                            blankTo(article.getUserId(), kind)));
                    if (hits.size() > LIMIT) return new CosmoResults(hits, hasMoreObjekts);
                }
            } catch (RuntimeException ex) {
                failed++;
                log.warn("{} 검색 실패 ({})", kind, ex.getClass().getSimpleName());
            }
        }
        if (hits.isEmpty() && failed > 0) throw new IllegalStateException("코스모 검색 자료 일부를 가져오지 못했습니다.");
        return new CosmoResults(hits, hasMoreObjekts);
    }

    private volatile GravitySearch gravitySearch;
    private final Object gravityLock = new Object();
    private record GravitySearch(long expires, List<IndexedGravity> items) {}
    private record IndexedGravity(String title, SearchQuery.IndexedField titleField, String href,
                                  String statusLabel, String bannerImageUrl) {}

    private List<IndexedGravity> gravityIndex() {
        GravitySearch cached = gravitySearch;
        if (cached != null && System.nanoTime() - cached.expires() < 0) return cached.items();
        synchronized (gravityLock) {
            cached = gravitySearch;
            if (cached != null && System.nanoTime() - cached.expires() < 0) return cached.items();
            List<Map<String, Object>> source = gravity.fetchGravityList("tripleS");
            if (source == null || source.isEmpty()) return List.of();
            List<IndexedGravity> built = new ArrayList<>(source.size());
            for (Map<String, Object> item : source) {
                if (item == null) continue;
                String title = first(item, "title");
                String href = first(item, "detailUrl");
                if (href.isBlank() && item.get("id") != null) href = "/cosmo/gravity/" + item.get("id");
                built.add(new IndexedGravity(title, SearchQuery.index(title),
                        href.isBlank() ? "/cosmo/gravity" : href, first(item, "statusLabel"),
                        first(item, "bannerImageUrl")));
            }
            List<IndexedGravity> items = List.copyOf(built);
            gravitySearch = new GravitySearch(System.nanoTime() + Duration.ofMinutes(1).toNanos(), items);
            return items;
        }
    }

    private List<Hit> gravityHits(String query) {
        try {
            SearchQuery parsed = SearchQuery.of(query);
            List<Hit> hits = new ArrayList<>();
            for (IndexedGravity item : gravityIndex()) {
                if (!parsed.matches(item.titleField())) continue;
                hits.add(new Hit(blankTo(item.title(), "그래비티"), item.href(), "그래비티",
                        blankTo(item.statusLabel(), ""), false, item.bannerImageUrl()));
                if (hits.size() >= LIMIT) break;
            }
            return hits;
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    private record DatedHit(Hit hit, LocalDateTime date, int rank) {
        DatedHit(Hit hit, LocalDateTime date) { this(hit, date, 0); }
    }

    private static List<Hit> newest(List<DatedHit> hits, int limit) {
        return hits.stream()
                .sorted(Comparator.comparingInt(DatedHit::rank)
                        .thenComparing(DatedHit::date, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(limit).map(DatedHit::hit).toList();
    }

    private record MediaResults(List<Hit> hits, List<Hit> extra, String moreHref, int total, boolean truncated) {}

    record MemberSummary(String display, String full) {}

    static MemberSummary summarizeMembers(String artistNames, List<Artist> visibleArtists) {
        if (artistNames == null || artistNames.isBlank()) return new MemberSummary("아카이브", "아카이브");
        List<String> names = new ArrayList<>();
        Set<String> seenKeys = new HashSet<>();
        for (String part : artistNames.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;
            String canonical = MemberPortraitOptions.memberName(trimmed);
            String key = MediaOrdering.memberKey(canonical.isEmpty() ? trimmed : canonical);
            if (seenKeys.add(key)) names.add(trimmed);
        }
        if (names.isEmpty()) return new MemberSummary("아카이브", "아카이브");
        String full = String.join(" · ", names);
        if (isAllVisibleMembers(names, seenKeys, visibleArtists)) {
            return new MemberSummary("전원", full);
        }
        if (names.size() >= 5) {
            return new MemberSummary(names.get(0) + " 외 " + (names.size() - 1) + "명", full);
        }
        return new MemberSummary(full, full);
    }

    private static boolean isAllVisibleMembers(List<String> names, Set<String> seenKeys, List<Artist> visibleArtists) {
        int fullLineupSize = MemberPortraitOptions.koreanOrder().size();
        if (visibleArtists != null && visibleArtists.size() >= fullLineupSize) {
            Set<String> requiredKeys = new HashSet<>();
            for (Artist artist : visibleArtists) {
                if (artist == null || artist.getName() == null || artist.getName().isBlank()) continue;
                String canonical = MemberPortraitOptions.memberName(artist.getName());
                requiredKeys.add(MediaOrdering.memberKey(canonical.isEmpty() ? artist.getName() : canonical));
            }
            return !requiredKeys.isEmpty() && seenKeys.containsAll(requiredKeys);
        }
        return MemberPortraitOptions.coversFullLineup(names);
    }

    private MediaResults mediaHits(String query) {
        SearchQuery parsed = SearchQuery.of(query);
        List<Artist> visibleArtists = safeList(artists::findAll);
        String exactMember = visibleArtists.stream()
                .filter(artist -> Stream.of(memberFields(artist)).filter(Objects::nonNull)
                        .anyMatch(name -> name.equalsIgnoreCase(query)))
                .map(Artist::getName).filter(Objects::nonNull).findFirst().orElse("");
        List<DatedHit> extra = new ArrayList<>();
        List<IndexedMedia> youtubePool = new ArrayList<>();
        Set<String> seenSocial = new HashSet<>();
        boolean archiveTruncated = false;
        int failed = 0;
        for (MediaType type : List.of(MediaType.IMAGE, MediaType.VIDEO)) {
            try {
                List<Archive> found = archiveHits(type, query);
                if (found.size() >= LIMIT) archiveTruncated = true;
                for (Archive archive : found) {
                    String kind = type == MediaType.IMAGE ? "사진" : "영상";
                    String typeName = type == MediaType.IMAGE ? "image" : "video";
                    String headline = blankTo(archive.getDescription(), kind);
                    String term = headline.length() <= 255 ? headline.trim() : query;
                    String preview = type == MediaType.IMAGE
                            ? ArchiveCardImages.photoPreviewUrl(archive)
                            : archive.getThumbnailUrl();
                    MemberSummary members = summarizeMembers(archive.getArtistNames(), visibleArtists);
                    extra.add(new DatedHit(new Hit(headline, archiveHref(archive, typeName, term), kind,
                            members.display(), members.full(), false, preview),
                            dateTime(archive.getRegisteredOn())));
                }
            } catch (RuntimeException ex) {
                failed++;
                log.warn("아카이브 검색 실패 ({})", ex.getClass().getSimpleName());
            }
        }
        try {
            for (IndexedMedia indexed : mediaIndex()) {
                MediaDto item = indexed.item();
                if (item.isSocial()) {
                    if (parsed.matches(indexed.fields()) && seenSocial.add(blankTo(item.getYoutubeId(), ""))) {
                        extra.add(new DatedHit(videoHit(indexed, List.of()), firstDate(item.getPublishedOn())));
                    }
                    continue;
                }
                youtubePool.add(indexed);
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("공식 미디어 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        List<IndexedMedia> uniqueYoutube = deduplicateMedia(youtubePool);
        List<IndexedMedia> official = new ArrayList<>();
        List<IndexedMedia> fallback = new ArrayList<>();
        String matchedTitleQuery = query;
        if (!exactMember.isBlank()) {
            String memberKey = MediaOrdering.memberKey(exactMember);
            for (IndexedMedia indexed : uniqueYoutube) {
                boolean matches = Stream.of(blankTo(indexed.item().getArtistNames(), "").split(","))
                        .anyMatch(name -> MediaOrdering.memberKey(name).equals(memberKey));
                if (matches) official.add(indexed);
            }
        } else {
            for (IndexedMedia indexed : uniqueYoutube) {
                if (MediaSearch.matches(indexed.item().getTitle(), query)) {
                    official.add(indexed);
                } else if (parsed.matches(indexed.fields())) {
                    fallback.add(indexed);
                }
            }
            if (official.isEmpty()) {
                var resolvedUnit = matchExactUnitYoutube(query, uniqueYoutube);
                if (resolvedUnit != null) {
                    official = resolvedUnit.matches();
                    matchedTitleQuery = resolvedUnit.query();
                }
            }
        }
        if (official.isEmpty() && fallback.isEmpty() && extra.isEmpty() && failed > 0) {
            throw new IllegalStateException("미디어 검색 자료 일부를 가져오지 못했습니다.");
        }
        List<MediaNavService.TabDef> rawNavDefs = safeList(media::searchNavigation);
        List<MediaNavService.TabDef> navDefs = rawNavDefs.isEmpty() ? MediaNavService.defaults() : rawNavDefs;
        Comparator<IndexedMedia> newestFirst = Comparator
                .comparing((IndexedMedia indexed) -> MediaOrdering.parseDate(indexed.item().getPublishedOn()),
                        Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(indexed -> indexed.item().getId(), Comparator.nullsLast(Comparator.reverseOrder()));
        List<IndexedMedia> chosen = !official.isEmpty() ? official : fallback;
        String more = official.isEmpty() ? "" : "/media/official?" + (exactMember.isBlank()
                ? "q=" + encode(matchedTitleQuery) : "artist=" + encode(exactMember));
        List<Hit> newestVideos = chosen.stream().sorted(newestFirst).limit(YOUTUBE_LIMIT)
                .map(indexed -> videoHit(indexed, navDefs)).toList();
        List<Hit> newestExtra = newest(extra, 4);
        if (newestVideos.isEmpty() && !newestExtra.isEmpty()) {
            String encoded = encode(query);
            more = switch (newestExtra.get(0).getKind()) {
                case "사진" -> "/media/archive/all?type=image&q=" + encoded;
                case "영상" -> "/media/archive/all?type=video&q=" + encoded;
                default -> "/media/official?tab=shorts&q=" + encoded;
            };
        }
        return new MediaResults(newestVideos, newestExtra, more, chosen.size() + extra.size(), archiveTruncated);
    }

    private record UnitYoutubeMatch(String query, List<IndexedMedia> matches) {}

    private UnitYoutubeMatch matchExactUnitYoutube(String query, List<IndexedMedia> uniqueYoutube) {
        if (uniqueYoutube.isEmpty()) return null;
        String normalized = SearchQuery.normalize(query);
        if (normalized.isEmpty()) return null;
        var aliases = unitAliases();
        List<Unit> exactUnits = safeList(units::listVisible).stream()
                .filter(unit -> unitExactMatch(unit, normalized, aliases))
                .toList();
        for (Unit unit : exactUnits) {
            for (String candidate : unitCandidateNames(unit, aliases)) {
                if (normalized.equals(SearchQuery.normalize(candidate))) continue;
                List<IndexedMedia> matches = uniqueYoutube.stream()
                        .filter(indexed -> MediaSearch.matches(indexed.item().getTitle(), candidate))
                        .toList();
                if (!matches.isEmpty()) return new UnitYoutubeMatch(candidate, matches);
            }
        }
        return null;
    }

    private static List<IndexedMedia> deduplicateMedia(List<IndexedMedia> source) {
        if (source.isEmpty()) return List.of();
        Map<String, IndexedMedia> unique = new LinkedHashMap<>();
        int anon = 0;
        for (IndexedMedia indexed : source) {
            String key = indexed.item().getYoutubeId();
            unique.putIfAbsent(key == null || key.isBlank() ? "__anon_" + (anon++) : key, indexed);
        }
        return List.copyOf(unique.values());
    }

    private static Hit videoHit(IndexedMedia indexed, List<MediaNavService.TabDef> navDefs) {
        MediaDto item = indexed.item();
        if (item.isSocial()) return new Hit(blankTo(item.getTitle(), indexed.kind()),
                "/media/official/" + item.getYoutubeId(), indexed.kind(), item.getPublishedLabel(), false, item.getCoverUrl());
        MediaNavLabels.Resolved resolved = MediaNavLabels.resolve(item, navDefs);
        String tabLabel = blankTo(resolved.tabLabel(), indexed.kind());
        String subLabel = blankTo(resolved.subsectionLabel(), "");
        String tabColor = safeColor(resolved.tabColor());
        String subColor = safeColor(resolved.subsectionColor());
        String kind = subLabel.isBlank() ? tabLabel : tabLabel + " · " + subLabel;
        String accent = !subColor.isBlank() ? subColor : tabColor;
        String views = blankTo(item.getViewCountFmt(), item.getViews() == null ? "" : String.format(Locale.KOREA, "%,d", item.getViews()));
        String published = blankTo(item.getPublishedLabel(), "");
        String meta = views.isBlank() ? published
                : published.isBlank() ? "조회수 " + views : "조회수 " + views + " · " + published;
        return new Hit(blankTo(item.getTitle(), item.getYoutubeId()), "/media/official/" + item.getYoutubeId(),
                kind, meta, false, "https://img.youtube.com/vi/" + item.getYoutubeId() + "/hqdefault.jpg",
                accent, blankTo(item.getDuration(), ""),
                "", "", "", "", "", "", false, true, tabLabel, tabColor, subLabel, subColor);
    }

    private static String archiveHref(Archive archive, String type, String term) {
        String base = "/media/archive/all?type=" + type;
        if (!term.isEmpty()) return base + "&q=" + encode(term);
        return archive.getArtistNames() == null || archive.getArtistNames().isBlank() ? base
                : base + "&members=" + encode(archive.getArtistNames().split(",")[0].strip());
    }

    private static int titleRank(SearchQuery query, String title) {
        return titleRank(query, SearchQuery.index(title));
    }

    private static int titleRank(SearchQuery query, SearchQuery.IndexedField title) {
        return query.phraseIn(title) ? 0 : query.matches(title) ? 1 : 2;
    }

    private List<Archive> archiveHits(MediaType type, String query) {
        return archives.searchLatestByType(type, query, LIMIT);
    }

    private List<Hit> infoHits(String query) {
        List<DatedHit> hits = new ArrayList<>();
        int failed = 0;
        try {
            SearchQuery parsed = SearchQuery.of(query);
            List<EventSectionGroupDto> groups = events.listGroupedBySection();
            Map<Long, IndexedEvent> indexedEvents = eventIndex(groups);
            for (EventSectionGroupDto group : groups) {
                List<EventListCard> cards = group.getEvents() == null ? List.of() : group.getEvents();
                for (EventListCard card : cards) {
                    IndexedEvent event = indexedEvents.get(card.getEventId());
                    if (event == null || !parsed.matches(event.fields())) continue;
                    String detail = "";
                    for (int i = 0; i < event.details().length; i++) {
                        if (parsed.matches(event.details()[i])) {
                            detail = event.detailTexts()[i];
                            break;
                        }
                    }
                    hits.add(new DatedHit(new Hit(event.eventName(), "/info/events/" + event.eventId(), group.getName(),
                            Stream.of(event.eventDate(), card.getRegionLabel(), detail).filter(Objects::nonNull)
                                    .filter(value -> !value.isBlank()).distinct().collect(java.util.stream.Collectors.joining(" · ")),
                            false, card.getDisplayEventImage()), firstDate(event.eventDate()),
                            titleRank(parsed, event.name())));
                }
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("공연 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        try {
            for (ShopListCard card : shop.listCards()) {
                if (!contains(card.getEventName(), query)) continue;
                hits.add(new DatedHit(new Hit(card.getEventName(), "/info/goods/" + card.getId(), "굿즈",
                        blankTo(card.getSalesPeriod(), "굿즈"), false, card.getDisplayCoverImage()), firstDate(card.getSalesPeriod())));
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("굿즈 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        if (hits.isEmpty() && failed > 0) throw new IllegalStateException("정보 검색 자료 일부를 가져오지 못했습니다.");
        return newest(hits, INFO_SCHEDULE_LIMIT + 1);
    }

    private static Candidate candidate(Suggestion suggestion, String[] fields, int typeOrder, LocalDate until) {
        SearchQuery.IndexedField label = SearchQuery.index(suggestion.label());
        SearchQuery.IndexedField[] indexed = new SearchQuery.IndexedField[fields.length];
        for (int i = 0; i < fields.length; i++) {
            indexed[i] = Objects.equals(fields[i], suggestion.label()) ? label : SearchQuery.index(fields[i]);
        }
        return new Candidate(suggestion, indexed, label, typeOrder, until);
    }

    private static SearchQuery.IndexedField[] memberAliasFields(Map<String, SearchQuery.IndexedField> sharedAliases,
                                                                String artistNames, String[] repeated,
                                                                SearchQuery.IndexedField... unique) {
        var terms = MemberPortraitOptions.memberSearchTerms(artistNames);
        SearchQuery.IndexedField[] fields = new SearchQuery.IndexedField[terms.size() + repeated.length + unique.length];
        int i = 0;
        for (String term : terms) fields[i++] = sharedAliases.computeIfAbsent(term, SearchQuery::index);
        for (SearchQuery.IndexedField field : unique) fields[i++] = field;
        for (String value : repeated) {
            fields[i++] = sharedAliases.computeIfAbsent(value == null ? "" : value, SearchQuery::index);
        }
        return fields;
    }

    private volatile MediaSearchIndex mediaSearchIndex;
    private record MediaSearchIndex(List<List<MediaDto>> sources, String fingerprint, IndexedMedia[] items) {}
    private record IndexedMedia(MediaDto item, SearchQuery.IndexedField[] fields,
                                SearchQuery.IndexedField title, String kind) {}

    private IndexedMedia[] mediaIndex() {
        List<List<MediaDto>> sources = mediaSources();
        MediaSearchIndex existing = mediaSearchIndex;
        if (existing != null && sameMediaSources(existing.sources(), sources)) return existing.items();
        List<MediaDto> items = new ArrayList<>();
        List<String> kinds = new ArrayList<>();
        flattenMediaSources(sources, items, kinds);
        String fingerprint = mediaFingerprint(items, kinds);
        synchronized (this) {
            existing = mediaSearchIndex;
            if (existing != null && sameMediaSources(existing.sources(), sources)) return existing.items();
            if (existing != null && existing.fingerprint().equals(fingerprint)) {
                mediaSearchIndex = new MediaSearchIndex(List.copyOf(sources), fingerprint, existing.items());
                return existing.items();
            }
            Map<String, SearchQuery.IndexedField> sharedAliases = new HashMap<>();
            IndexedMedia[] built = new IndexedMedia[items.size()];
            for (int i = 0; i < items.size(); i++) {
                MediaDto item = items.get(i);
                SearchQuery.IndexedField title = SearchQuery.index(item.getTitle());
                String[] repeated = {item.getArtistNames(), item.getTab(), item.getSubsection(), item.getSubsectionLabel()};
                built[i] = new IndexedMedia(item,
                        memberAliasFields(sharedAliases, item.getArtistNames(), repeated, title), title, kinds.get(i));
            }
            mediaSearchIndex = new MediaSearchIndex(List.copyOf(sources), fingerprint, built);
            return built;
        }
    }

    private List<List<MediaDto>> mediaSources() {
        List<List<MediaDto>> sources = new ArrayList<>();
        for (MediaTab tab : MediaTab.values()) sources.add(media.allByTab(tab.getKey()));
        sources.add(media.listAll());
        return sources;
    }

    private static void flattenMediaSources(List<List<MediaDto>> sources, List<MediaDto> items, List<String> kinds) {
        int tabCount = MediaTab.values().length;
        MediaTab[] tabs = MediaTab.values();
        for (int t = 0; t < tabCount; t++) {
            for (MediaDto item : sources.get(t)) {
                items.add(item);
                kinds.add(item.isSocial() ? item.getProviderLabel() : tabs[t].getKor());
            }
        }
        for (MediaDto item : sources.get(tabCount)) {
            String tab = item.getTab();
            if (tab == null || MediaNavService.POOL.equals(tab)
                    || MediaTab.from(tab).getKey().equals(tab)) continue;
            items.add(item);
            kinds.add(item.isSocial() ? item.getProviderLabel() : "공식 미디어");
        }
    }

    private static String mediaFingerprint(List<MediaDto> items, List<String> kinds) {
        StringBuilder text = new StringBuilder(items.size() * 48);
        for (int i = 0; i < items.size(); i++) {
            MediaDto item = items.get(i);
            text.append(item.getYoutubeId()).append('\u0001')
                    .append(item.getTitle()).append('\u0001')
                    .append(item.getArtistNames()).append('\u0001')
                    .append(item.getTab()).append('\u0001')
                    .append(item.getSubsection()).append('\u0001')
                    .append(item.getSubsectionLabel()).append('\u0001')
                    .append(item.getPublishedOn()).append('\u0001')
                    .append(kinds.get(i)).append('\u0002');
        }
        return text.toString();
    }

    private static boolean sameMediaSources(List<List<MediaDto>> left, List<List<MediaDto>> right) {
        if (left == right) return true;
        if (left == null || right == null || left.size() != right.size()) return false;
        for (int i = 0; i < left.size(); i++) if (left.get(i) != right.get(i)) return false;
        return true;
    }

    private volatile TrackSearchIndex trackSearchIndex;
    private record TrackSearchIndex(List<?> sourceRef, String fingerprint, List<IndexedTrack> rows) {}
    private record IndexedTrack(long albumId, String albumName, String releaseDate, String trackTitle, String image,
                                SearchQuery.IndexedField album, SearchQuery.IndexedField track) {}

    private List<IndexedTrack> trackIndex(List<SearchTrack> rows) {
        TrackSearchIndex existing = trackSearchIndex;
        if (existing != null && existing.sourceRef() == rows) return existing.rows();
        String fingerprint = trackFingerprint(rows);
        synchronized (this) {
            existing = trackSearchIndex;
            if (existing != null && existing.sourceRef() == rows) return existing.rows();
            if (existing != null && existing.fingerprint().equals(fingerprint)) {
                trackSearchIndex = new TrackSearchIndex(rows, fingerprint, existing.rows());
                return existing.rows();
            }
            List<IndexedTrack> built = new ArrayList<>(rows.size());
            for (var row : rows) {
                built.add(new IndexedTrack(row.getAlbumId(), row.getAlbumName(), row.getReleaseDate(),
                        row.getTrackTitle(), row.getAlbumImage(), SearchQuery.index(row.getAlbumName()), SearchQuery.index(row.getTrackTitle())));
            }
            trackSearchIndex = new TrackSearchIndex(rows, fingerprint, List.copyOf(built));
            return trackSearchIndex.rows();
        }
    }

    private static String trackFingerprint(List<SearchTrack> rows) {
        StringBuilder text = new StringBuilder(rows.size() * 32);
        for (var row : rows) {
            text.append(row.getAlbumId()).append('\u0001').append(row.getAlbumName()).append('\u0001')
                    .append(row.getAlbumImage()).append('|').append(row.getTrackTitle()).append('\u0001').append(row.getReleaseDate()).append('\u0002');
        }
        return text.toString();
    }

    private volatile EventSearchIndex eventSearchIndex;
    private record EventSearchIndex(List<EventSectionGroupDto> sourceRef, String fingerprint,
                                    Map<Long, IndexedEvent> byId) {}
    private record IndexedEvent(long eventId, String eventName, String eventDate, String[] detailTexts,
                                SearchQuery.IndexedField name, SearchQuery.IndexedField[] details,
                                SearchQuery.IndexedField[] fields) {}

    private Map<Long, IndexedEvent> eventIndex(List<EventSectionGroupDto> groups) {
        EventSearchIndex existing = eventSearchIndex;
        if (existing != null && existing.sourceRef() == groups) return existing.byId();
        String fingerprint = eventFingerprint(groups);
        synchronized (this) {
            existing = eventSearchIndex;
            if (existing != null && existing.sourceRef() == groups) return existing.byId();
            if (existing != null && existing.fingerprint().equals(fingerprint)) {
                eventSearchIndex = new EventSearchIndex(groups, fingerprint, existing.byId());
                return existing.byId();
            }
            Map<Long, IndexedEvent> built = new HashMap<>();
            for (EventSectionGroupDto group : groups) {
                List<EventListCard> cards = group.getEvents() == null ? List.of() : group.getEvents();
                for (EventListCard card : cards) built.put(card.getEventId(), indexEvent(card));
            }
            eventSearchIndex = new EventSearchIndex(groups, fingerprint, Map.copyOf(built));
            return eventSearchIndex.byId();
        }
    }

    private IndexedEvent indexEvent(EventListCard event) {
        List<String> details = event.getSearchDetails() == null ? List.of() : event.getSearchDetails();
        SearchQuery.IndexedField[] indexedDetails = new SearchQuery.IndexedField[details.size()];
        String[] detailTexts = details.toArray(String[]::new);
        for (int i = 0; i < details.size(); i++) indexedDetails[i] = SearchQuery.index(details.get(i));
        SearchQuery.IndexedField name = SearchQuery.index(event.getEventName());
        SearchQuery.IndexedField region = SearchQuery.index(event.getRegionLabel());
        SearchQuery.IndexedField[] fields = new SearchQuery.IndexedField[indexedDetails.length + 2];
        System.arraycopy(indexedDetails, 0, fields, 0, indexedDetails.length);
        fields[indexedDetails.length] = name;
        fields[indexedDetails.length + 1] = region;
        return new IndexedEvent(event.getEventId(), event.getEventName(), event.getEventDate(),
                detailTexts, name, indexedDetails, fields);
    }

    private static String eventFingerprint(List<EventSectionGroupDto> groups) {
        StringBuilder text = new StringBuilder();
        for (EventSectionGroupDto group : groups) {
            List<EventListCard> cards = group.getEvents() == null ? List.of() : group.getEvents();
            for (EventListCard card : cards) {
                text.append(card.getEventId()).append('\u0001').append(card.getEventName()).append('\u0001')
                        .append(card.getRegionLabel()).append('\u0001').append(card.getEventDate()).append('\u0001');
                if (card.getSearchDetails() != null) {
                    for (String detail : card.getSearchDetails()) text.append(detail).append('\u0001');
                }
                text.append('\u0002');
            }
        }
        return text.toString();
    }

    private volatile ScheduleSearchIndex scheduleSearchIndex;
    private record ScheduleSearchIndex(CalendarSearch source, List<IndexedSchedule> items) {}
    private record IndexedSchedule(SiteCalendarService.Item item, SearchQuery.IndexedField[] fields) {}

    private List<IndexedSchedule> scheduleIndex(CalendarSearch source) {
        ScheduleSearchIndex existing = scheduleSearchIndex;
        if (existing != null && existing.source() == source) return existing.items();
        synchronized (this) {
            existing = scheduleSearchIndex;
            if (existing != null && existing.source() == source) return existing.items();
            Map<String, SearchQuery.IndexedField> sharedAliases = new HashMap<>();
            List<IndexedSchedule> built = new ArrayList<>(source.items().size());
            for (SiteCalendarService.Item item : source.items()) {
                String[] repeated = item.kind() == SiteCalendarService.Kind.UNIT
                        ? new String[]{item.categoryLabel(),
                        item.artistNames(), item.unitName(), "기념일"}
                        : new String[]{item.categoryLabel(),
                        item.artistNames(), item.unitName()};
                built.add(new IndexedSchedule(item, memberAliasFields(sharedAliases, item.artistNames(), repeated,
                        SearchQuery.index(item.title()), SearchQuery.index(item.description()))));
            }
            scheduleSearchIndex = new ScheduleSearchIndex(source, List.copyOf(built));
            return scheduleSearchIndex.items();
        }
    }

    private volatile CalendarSearch calendarSearch;
    private record CalendarSearch(LocalDate today, long expires, List<SiteCalendarService.Item> items, boolean incomplete) {}

    private CalendarSearch calendarItems() {
        LocalDate today = calendar.today();
        CalendarSearch cached = calendarSearch;
        if (cached != null && today.equals(cached.today()) && System.nanoTime() < cached.expires()) return cached;
        CalendarSearch built = loadCalendarSearch(today);
        synchronized (this) {
            cached = calendarSearch;
            if (cached != null && today.equals(cached.today()) && System.nanoTime() < cached.expires()) return cached;
            if (!built.incomplete()) calendarSearch = built;
            return built;
        }
    }

    private CalendarSearch loadCalendarSearch(LocalDate today) {
        var all = new LinkedHashMap<String, SiteCalendarService.Item>();
        boolean incomplete = false;
        try {
            for (var item : calendar.registeredSchedules()) all.put(item.id(), item);
        } catch (RuntimeException ex) {
            incomplete = true;
            log.warn("등록 일정 전체 조회 실패 ({})", ex.getClass().getSimpleName());
        }
        try {
            var past = calendar.readFeed(today.minusYears(1), today);
            var future = calendar.readFeed(today, today.plusYears(1).plusDays(1));
            for (var item : past.items()) all.putIfAbsent(item.id(), item);
            for (var item : future.items()) all.putIfAbsent(item.id(), item);
            incomplete = incomplete || past.failedSources() > 0 || future.failedSources() > 0;
        } catch (RuntimeException ex) {
            incomplete = true;
            log.warn("반복 일정 검색 조회 실패 ({})", ex.getClass().getSimpleName());
        }
        return new CalendarSearch(today, System.nanoTime() + Duration.ofMinutes(1).toNanos(),
                List.copyOf(all.values()), incomplete);
    }

    private List<Hit> scheduleHits(String query) {
        SearchQuery parsed = SearchQuery.of(query);
        CalendarSearch source = calendarItems();
        LocalDate today = source.today();
        Set<String> recurring = new HashSet<>();
        var hits = scheduleIndex(source).stream()
                .filter(item -> !item.item().repeatYearly() || !item.item().start().isBefore(today))
                .filter(item -> parsed.matches(item.fields()))
                .map(IndexedSchedule::item)
                .sorted(Comparator.comparing((SiteCalendarService.Item item) -> item.end().isBefore(today))
                        .thenComparingLong(item -> Math.abs(ChronoUnit.DAYS.between(today,
                                item.end().isBefore(today) ? item.end() : item.start()))))
                .filter(item -> !item.repeatYearly() || recurring.add(item.id().substring(0, item.id().lastIndexOf('-'))))
                .limit(INFO_SCHEDULE_LIMIT + 1)
                .map(item -> scheduleHit(item, today)).toList();
        if (hits.isEmpty() && source.incomplete()) throw new IllegalStateException("일정 검색 자료 일부를 가져오지 못했습니다.");
        return hits;
    }

    private static Hit scheduleHit(SiteCalendarService.Item item, LocalDate today) {
        boolean past = today.isAfter(item.end());
        long days = ChronoUnit.DAYS.between(today, item.start());
        String status = past ? "지난 일정" : days > 0 ? "D-" + days : "오늘";
        String statusKind = past ? "past" : days > 0 ? "upcoming" : "today";
        String period = item.start().equals(item.end()) ? item.start().toString() : item.start() + " ~ " + item.end();
        String dateMonth = item.start().getMonthValue() + "월";
        String dateDay = String.valueOf(item.start().getDayOfMonth());
        String dateWeekday = item.start().format(DateTimeFormatter.ofPattern("E", Locale.KOREAN));
        String dateTile = item.start().format(DateTimeFormatter.ofPattern("M월 d일 E", Locale.KOREAN));
        return new Hit(item.title(), item.href(), item.categoryLabel(), period, false,
                "", safeColor(item.color()), "",
                dateTile, dateMonth, dateDay, dateWeekday, status, statusKind, past, false,
                "", "", "", "");
    }

    private static LocalDateTime dateTime(LocalDate date) {
        return date == null ? null : date.atStartOfDay();
    }

    // 이벤트와 굿즈의 자유 형식 기간에서 시작일을 추출한다. 알 수 없는 날짜는 마지막에 둔다.
    private static LocalDateTime firstDate(String value) {
        if (value == null) return null;
        Matcher match = DATE.matcher(value);
        if (!match.find()) return null;
        try {
            return LocalDate.of(Integer.parseInt(match.group(1)), Integer.parseInt(match.group(2)),
                    Integer.parseInt(match.group(3))).atStartOfDay();
        } catch (DateTimeException ex) {
            return null;
        }
    }

    private List<Article> articleHits(String category, String query) {
        return articles.searchTitlesByTokens(category, query, LIMIT);
    }

    static boolean objektMatches(String query, Map<String, Object> objekt) {
        if (query == null || query.isBlank() || objekt == null) return false;
        String season = first(objekt, "season", "seasonKey");
        String collectionNo = first(objekt, "collectionNo", "collectionNumber");
        String base = String.join(" ",
                first(objekt, "searchText"), first(objekt, "collectionId"), first(objekt, "slug"),
                first(objekt, "season"), first(objekt, "seasonKey"), first(objekt, "member"),
                first(objekt, "memberName"), first(objekt, "artist"), first(objekt, "collectionNo"),
                first(objekt, "class"), first(objekt, "classKey"), first(objekt, "numberValue"))
                .toLowerCase(Locale.ROOT);
        return ObjektSeasonCodes.matches(query, base, season, collectionNo, first(objekt, "member", "memberName"));
    }

    private static String normalizeTab(String tab, String query) {
        String requested = tab == null ? "" : tab.trim().toLowerCase(Locale.ROOT);
        if (("about".equals(requested) && query != null && !query.isBlank()) || TAB_IDS.contains(requested)) return requested;
        return "all";
    }

    private static Hit hit(String label, String href, String kind, String snippet) {
        return new Hit(blankTo(label, kind), href == null ? "#" : href, kind, snippet == null ? "" : snippet);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static boolean contains(String value, String query) {
        return SearchQuery.of(query).matches(value);
    }

    private static String first(Map<String, Object> item, String... keys) {
        if (item == null) return "";
        for (String key : keys) {
            Object value = item.get(key);
            if (value != null && !value.toString().isBlank() && !"null".equalsIgnoreCase(value.toString())) {
                return value.toString();
            }
        }
        return "";
    }

    private static String blankTo(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static <T> List<T> safeList(SupplierList<T> supplier) {
        try {
            List<T> value = supplier.get();
            return value == null ? List.of() : value;
        } catch (RuntimeException ex) {
            log.warn("통합 검색 보조 조회 실패 ({})", ex.getClass().getSimpleName());
            return List.of();
        }
    }

    @FunctionalInterface
    private interface SupplierList<T> {
        List<T> get();
    }

    @Getter
    public static final class Page {
        private final String keyword;
        private final String activeTab;
        private final List<Tab> tabs;
        private final List<Member> members;
        private final List<UnitCard> units;

        public Page(String keyword, String activeTab, List<Tab> tabs) {
            this(keyword, activeTab, tabs, List.of());
        }

        public Page(String keyword, String activeTab, List<Tab> tabs, List<Member> members) {
            this(keyword, activeTab, tabs, members, List.of());
        }

        public Page(String keyword, String activeTab, List<Tab> tabs, List<Member> members, List<UnitCard> units) {
            this.units = List.copyOf(units);
            this.keyword = keyword;
            this.activeTab = activeTab;
            this.tabs = tabs;
            this.members = members == null ? List.of() : List.copyOf(members);
        }

        public boolean isHasAny() {
            return !units.isEmpty() || !members.isEmpty() || !shortcuts(keyword).isEmpty() || tabs.stream().anyMatch(Tab::isHasHits);
        }

        public boolean isHasMembers() {
            return !members.isEmpty();
        }

        public boolean isHasMultipleUnits() {
            return units.size() >= 2;
        }

        /** 아직 가져오지 않은 분류가 있으면 true. 이때 '결과 없음'은 아직 단정할 수 없다. */
        public boolean isHasPending() {
            return tabs.stream().anyMatch(tab -> tab.isDeferred() || tab.isFailed());
        }
    }

    @Getter
    public static final class Tab {
        private final String id;
        private final String label;
        private final String href;
        private final String moreHref;
        private final List<Hit> hits;
        private final boolean active;
        private final boolean deferred;
        private final boolean failed;
        private final boolean truncated;
        private final int total;
        private final int sectionTotal;
        private final List<Hit> extra;

        public Tab(String id, String label, String href, String moreHref, List<Hit> hits, boolean active) {
            this(id, label, href, moreHref, hits, active, false);
        }

        public Tab(String id, String label, String href, String moreHref, List<Hit> hits, boolean active, boolean deferred) {
            this(id, label, href, moreHref, hits, active, deferred, false);
        }

        public Tab(String id, String label, String href, String moreHref, List<Hit> hits, boolean active,
                   boolean deferred, boolean failed) {
            this(id, label, href, moreHref, hits, active, deferred, failed, hits == null ? 0 : hits.size(),
                    (hits == null ? 0 : hits.size()) > ("info".equals(id) || "schedule".equals(id) ? INFO_SCHEDULE_LIMIT : LIMIT),
                    List.of());
        }

        private Tab(String id, String label, String href, String moreHref, List<Hit> hits, boolean active,
                    boolean deferred, boolean failed, int total, boolean truncated, List<Hit> extra) {
            this(id, label, href, moreHref, hits, active, deferred, failed, total, total, truncated, extra);
        }

        private Tab(String id, String label, String href, String moreHref, List<Hit> hits, boolean active,
                    boolean deferred, boolean failed, int total, int sectionTotal, boolean truncated, List<Hit> extra) {
            int limit = "info".equals(id) || "schedule".equals(id) ? INFO_SCHEDULE_LIMIT : LIMIT;
            this.truncated = truncated;
            this.total = total;
            this.sectionTotal = sectionTotal;
            this.extra = extra;
            this.failed = failed;
            this.deferred = deferred;
            this.id = id;
            this.label = label;
            this.href = href;
            this.moreHref = moreHref;
            this.hits = hits == null ? List.of() : hits.stream().limit(limit).toList();
            this.active = active;
        }

        public int getCount() {
            return truncated ? ("media".equals(id) ? total : hits.size()) : total;
        }

        public String getCountLabel() { return getCount() + (truncated ? "+" : ""); }

        public int getSectionCount() {
            return truncated ? ("media".equals(id) ? sectionTotal : hits.size()) : sectionTotal;
        }

        public String getSectionCountLabel() { return getSectionCount() + (truncated ? "+" : ""); }

        public boolean isHasHits() {
            return total > 0;
        }

        public boolean isActive() {
            return active;
        }

        public boolean isHasMore() {
            return moreHref != null && !moreHref.isBlank();
        }

        /** 첫 응답에서 계산을 미룬 분류. 결과는 {@link #loadHref}로 나중에 가져온다. */
        public boolean isDeferred() {
            return deferred;
        }

        public boolean isHasCards() { return !hits.isEmpty() || !extra.isEmpty(); }

        public boolean isShowPrimary() {
            return deferred || failed || (isCosmo() ? hits.stream().anyMatch(Hit::isObjekt) : !hits.isEmpty());
        }

        public boolean isHasOtherCosmoHits() {
            return isCosmo() && hits.stream().anyMatch(hit -> !hit.isObjekt());
        }

        public boolean isEmpty() { return !isHasHits() && !deferred && !failed; }

        public boolean isHasExtra() { return !extra.isEmpty(); }

        public boolean isMedia() { return "media".equals(id); }

        public boolean isCosmo() { return "cosmo".equals(id); }

        public List<Hit> getObjektHits() { return hits.stream().filter(Hit::isObjekt).toList(); }

        public List<Hit> getOtherCosmoHits() { return hits.stream().filter(hit -> !hit.isObjekt()).toList(); }

        public String getDescription() {
            return switch (id) {
                case "about" -> "검색어와 관련된 트리플에스 소개예요.";
                case "media" -> "검색어가 들어간 공식 미디어예요.";
                case "info" -> "검색어와 관련된 소식과 행사예요.";
                case "schedule" -> "검색어와 관련된 일정이에요.";
                case "cosmo" -> "검색어와 맞는 오브젝트예요.";
                default -> "";
            };
        }

        public String getIcon() {
            return switch (id) {
                case "about" -> "groups";
                case "media" -> "play_circle";
                case "info" -> "campaign";
                case "schedule" -> "calendar_month";
                case "cosmo" -> "smartphone";
                default -> "layers";
            };
        }

        public String getLoadHref() {
            return href + "&partial=1";
        }

        private Tab(Tab tab, boolean active) {
            this.id = tab.id;
            this.label = tab.label;
            this.href = tab.href;
            this.moreHref = tab.moreHref;
            this.hits = tab.hits;
            this.active = active;
            this.deferred = tab.deferred;
            this.failed = tab.failed;
            this.truncated = tab.truncated;
            this.total = tab.total;
            this.sectionTotal = tab.sectionTotal;
            this.extra = tab.extra;
        }

        Tab withActive(boolean value) {
            return new Tab(this, value);
        }
    }

    @Getter
    public static final class Member {
        private final String name;
        private final String engName;
        private final String profileImage;
        private final String profileUrl;

        public Member(String name, String engName, String profileImage, String profileUrl) {
            this.name = name;
            this.engName = engName == null ? "" : engName;
            this.profileImage = profileImage == null ? "" : profileImage;
            this.profileUrl = profileUrl == null ? "#" : profileUrl;
        }
    }

    @Getter
    public static final class Hit {
        private final String label;
        private final String href;
        private final String kind;
        private final String snippet;
        private final String snippetTitle;
        private final boolean objekt;
        private final String color;
        private final String duration;
        private final String dateTile;
        private final String dateMonth;
        private final String dateDay;
        private final String dateWeekday;
        private final String status;
        private final String statusKind;
        private final boolean past;
        private final boolean video;
        private final String tabLabel;
        private final String tabColor;
        private final String subKind;
        private final String subKindColor;
        private final String imageUrl;

        public Hit(String label, String href, String kind, String snippet) {
            this(label, href, kind, snippet, false, "");
        }

        public Hit(String label, String href, String kind, String snippet, boolean objekt, String imageUrl) {
            this(label, href, kind, snippet, snippet, objekt, imageUrl, "", "", "", "", "", "", "", "", false, false,
                    "", "", "", "");
        }

        private Hit(String label, String href, String kind, String snippet, String snippetTitle, boolean objekt, String imageUrl) {
            this(label, href, kind, snippet, snippetTitle, objekt, imageUrl, "", "", "", "", "", "", "", "", false, false,
                    "", "", "", "");
        }

        private Hit(String label, String href, String kind, String snippet, boolean objekt, String imageUrl,
                    String color, String duration, String dateTile, String dateMonth, String dateDay, String dateWeekday,
                    String status, String statusKind, boolean past, boolean video,
                    String tabLabel, String tabColor, String subKind, String subKindColor) {
            this(label, href, kind, snippet, snippet, objekt, imageUrl, color, duration, dateTile, dateMonth, dateDay,
                    dateWeekday, status, statusKind, past, video, tabLabel, tabColor, subKind, subKindColor);
        }

        private Hit(String label, String href, String kind, String snippet, String snippetTitle, boolean objekt, String imageUrl,
                    String color, String duration, String dateTile, String dateMonth, String dateDay, String dateWeekday,
                    String status, String statusKind, boolean past, boolean video,
                    String tabLabel, String tabColor, String subKind, String subKindColor) {
            this.color = blankTo(color, null);
            this.duration = blankTo(duration, null);
            this.dateTile = blankTo(dateTile, null);
            this.dateMonth = blankTo(dateMonth, null);
            this.dateDay = blankTo(dateDay, null);
            this.dateWeekday = blankTo(dateWeekday, null);
            this.status = blankTo(status, null);
            this.statusKind = blankTo(statusKind, null);
            this.past = past;
            this.video = video;
            this.tabLabel = blankTo(tabLabel, null);
            this.tabColor = blankTo(tabColor, null);
            this.subKind = blankTo(subKind, null);
            this.subKindColor = blankTo(subKindColor, null);
            this.label = label;
            this.href = href;
            this.kind = kind;
            this.snippet = blankTo(snippet, null);
            this.snippetTitle = blankTo(snippetTitle, this.snippet);
            this.objekt = objekt;
            this.imageUrl = ImageUrls.PLACEHOLDER.equals(imageUrl) ? "" : blankTo(imageUrl, "");
        }

        public boolean isHasImage() {
            return !imageUrl.isBlank();
        }

        public boolean isTextCard() {
            return !isHasImage() && !video && !objekt && !isHasDateParts()
                    && ("교환".equals(kind) || "거래".equals(kind) || "분철".equals(kind));
        }

        public boolean isHasDateParts() {
            return dateMonth != null && dateDay != null;
        }

        public boolean isHasMediaBadges() {
            return video && tabLabel != null;
        }

        public String getFallbackIcon() {
            if (video) return "play_circle";
            if (objekt) return "layers";
            if (dateTile != null || dateDay != null) return "calendar_month";
            String k = kind == null ? "" : kind;
            if (k.contains("앨범")) return "album";
            if (k.contains("유닛")) return "groups";
            if (k.contains("케미")) return "favorite";
            if (k.contains("굿즈")) return "shopping_bag";
            if (k.contains("사진")) return "photo_library";
            if (k.contains("영상") || k.contains("릴스") || k.contains("틱톡")) return "movie";
            if (k.contains("그래비티") || k.contains("교환") || k.contains("거래") || k.contains("분철")) return "layers";
            return "campaign";
        }
    }
}
