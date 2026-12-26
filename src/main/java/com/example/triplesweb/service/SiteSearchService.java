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
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.navigation.SiteNavigation;
import com.example.triplesweb.repository.AlbumRepository.SearchTrack;
import com.example.triplesweb.util.MemberPortraitOptions;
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
    static final List<String> TAB_IDS = List.of("cosmo", "media", "info", "schedule");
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
                    yield tabOf("cosmo", "코스모", cosmo.hasMoreObjekts() && SearchQuery.of(query).usableTokens()
                            && SearchQuery.of(query).tokens().size() == 1
                            ? "/cosmo/objekts?search=" + encode(query) : "", cosmo.hits(), query);
                }
                case "media" -> {
                    List<Hit> hits = mediaHits(query);
                    SearchQuery parsed = SearchQuery.of(query);
                    String more = hits.size() > LIMIT && hits.stream().limit(LIMIT).allMatch(hit ->
                            hit.getHref().startsWith("/media/official/") && parsed.phraseIn(hit.getLabel()))
                            && hits.stream().limit(LIMIT).allMatch(hit -> hit.getLabel().toLowerCase(Locale.ROOT)
                                    .contains(query.toLowerCase(Locale.ROOT)))
                            ? "/media/official?q=" + encode(query) : "";
                    yield tabOf("media", "미디어", more, hits, query);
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
            if (deferInactive && !id.equals(active) && !(id.equals("cosmo") && "about".equals(active))) continue;
            pending.put(id, CompletableFuture.supplyAsync(() -> searchTab(query, id)));
        }
        AboutResults aboutResults = about.join();
        List<Tab> tabs = new ArrayList<>();
        if (!aboutResults.hits().isEmpty()) {
            tabs.add(tabOf("about", "About 트리플에스", "", aboutResults.hits(), query));
        } else if (aboutResults.failed()) {
            tabs.add(new Tab("about", "About 트리플에스", "/search?keyword=" + encode(query) + "&tab=about",
                    "", List.of(), false, false, true));
        } else if ("about".equals(active)) {
            active = "cosmo";
        }
        for (String id : TAB_IDS) {
            CompletableFuture<Tab> done = pending.get(id);
            tabs.add(done != null ? done.join() : deferredTab(id, query));
        }
        String activeTab = active;
        List<Tab> marked = tabs.stream().map(item -> item.withActive(item.id.equals(activeTab)))
                .sorted(Comparator.comparingInt(item -> item.isHasHits() ? 0 : item.isDeferred() ? 1 : 2)).toList();
        return new Page(query, active, marked, members);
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
                    "/about/members?tab=member-" + artist.getArtistId(), memberLinks(artist.getName())));
        }
        return members;
    }

    private static List<SiteNavigation.Link> memberLinks(String name) {
        String encoded = encode(name);
        return List.of(new SiteNavigation.Link("오브젝트", "/cosmo/objekts?member=" +
                        encoded),
                new SiteNavigation.Link("아카이브", "/media/archive?members=" + encoded),
                new SiteNavigation.Link("공식 미디어", "/media/official?artist=" + encoded),
                new SiteNavigation.Link("일정", "/schedule?artist=" + encoded));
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

    private record AboutResults(List<Hit> hits, boolean failed) {}

    private AboutResults aboutHits(String query) {
        SearchQuery parsed = SearchQuery.of(query);
        Map<Long, Hit> albumHits = new LinkedHashMap<>();
        int failed = 0;
        try {
            for (IndexedTrack row : trackIndex(albums.searchTracks())) {
                if (parsed.matches(row.album())) {
                    albumHits.put(row.albumId(), hit(row.albumName(), "/about/albums/" + row.albumId(),
                            "앨범", blankTo(row.releaseDate(), "앨범")));
                } else if (row.trackTitle() != null && parsed.matches(row.album(), row.track())) {
                    albumHits.putIfAbsent(row.albumId(), hit(row.albumName(), "/about/albums/" + row.albumId(),
                            "앨범", "수록곡 " + row.trackTitle()));
                }
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("About 앨범 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        List<Hit> hits = new ArrayList<>(albumHits.values());
        try {
            var aliases = unitAliases();
            for (Unit unit : units.listVisible()) {
                if (parsed.matches(SearchQuery.indexAll(unitFields(unit, aliases)))) {
                    hits.add(hit(unit.getUnitName(), "/about/units?tab=unit-" + unit.getUnitId(), "유닛",
                            blankTo(unit.getSmallName(), "디멘션")));
                }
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
                    hits.add(hit(blankTo(item.getLabel(), item.getLabelEn()), href, "케미", pair));
                }
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("About 케미 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        List<Hit> ranked = hits.stream().sorted(Comparator.comparing(hit -> !parsed.phraseIn(hit.getLabel())))
                .limit(LIMIT + 1).toList();
        return new AboutResults(ranked, ranked.isEmpty() && failed > 0);
    }

    private record CosmoResults(List<Hit> hits, boolean hasMoreObjekts) {}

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
                hits.add(new Hit(blankTo(label, "오브젝트"), ObjektLinks.detail(objekt), "오브젝트", season,
                        true, first(objekt, "thumbnailImage", "frontImage")));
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
    private record IndexedGravity(String title, SearchQuery.IndexedField titleField, String href, String statusLabel) {}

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
                        href.isBlank() ? "/cosmo/gravity" : href, first(item, "statusLabel")));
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
                hits.add(hit(item.title(), item.href(), "그래비티", item.statusLabel()));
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

    private List<Hit> mediaHits(String query) {
        SearchQuery parsed = SearchQuery.of(query);
        List<DatedHit> hits = new ArrayList<>();
        int failed = 0;
        try {
            for (Archive archive : archiveHits(MediaType.IMAGE, query)) {
                String headline = blankTo(archive.getDescription(), "");
                String searchTerm = headline.length() <= 255 ? headline.trim() : "";
                hits.add(new DatedHit(hit(headline, archiveHref(archive, "image", searchTerm), "사진",
                        blankTo(archive.getArtistNames(), "아카이브")), dateTime(archive.getRegisteredOn()), titleRank(parsed, headline)));
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("아카이브 사진 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        try {
            for (Archive archive : archiveHits(MediaType.VIDEO, query)) {
                String headline = blankTo(archive.getDescription(), "");
                // 긴 설명 전체를 검색 URL에 넣지 않는다.
                String searchTerm = headline.length() <= 255 ? headline.trim() : query;
                hits.add(new DatedHit(hit(headline, archiveHref(archive, "video", searchTerm), "영상",
                        blankTo(archive.getArtistNames(), "아카이브")), dateTime(archive.getRegisteredOn()), titleRank(parsed, headline)));
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("아카이브 영상 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        try {
            for (IndexedMedia indexed : mediaIndex()) {
                MediaDto item = indexed.item();
                if (!parsed.matches(indexed.fields())) continue;
                String kind = indexed.kind();
                hits.add(new DatedHit(hit(blankTo(item.getTitle(), item.getYoutubeId()),
                        "/media/official/" + item.getYoutubeId(), kind,
                        blankTo(item.getArtistNames(), kind)), firstDate(item.getPublishedOn()),
                        titleRank(parsed, indexed.title())));
            }
        } catch (RuntimeException ex) {
            failed++;
            log.warn("공식 미디어 검색 실패 ({})", ex.getClass().getSimpleName());
        }
        if (hits.isEmpty() && failed > 0) throw new IllegalStateException("미디어 검색 자료 일부를 가져오지 못했습니다.");
        return newest(hits, LIMIT + 1);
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
                    hits.add(new DatedHit(hit(event.eventName(), "/info/events/" + event.eventId(), "공연/이벤트",
                            blankTo(detail, blankTo(event.eventDate(), group.getName()))), firstDate(event.eventDate()),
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
                hits.add(new DatedHit(hit(card.getEventName(), "/info/goods/" + card.getId(), "굿즈",
                        blankTo(card.getSalesPeriod(), "굿즈")), firstDate(card.getSalesPeriod())));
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
            if (!item.isSocial() || tab == null || MediaNavService.POOL.equals(tab)
                    || MediaTab.from(tab).getKey().equals(tab)) continue;
            items.add(item);
            kinds.add(item.getProviderLabel());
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
    private record IndexedTrack(long albumId, String albumName, String releaseDate, String trackTitle,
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
                        row.getTrackTitle(), SearchQuery.index(row.getAlbumName()), SearchQuery.index(row.getTrackTitle())));
            }
            trackSearchIndex = new TrackSearchIndex(rows, fingerprint, List.copyOf(built));
            return trackSearchIndex.rows();
        }
    }

    private static String trackFingerprint(List<SearchTrack> rows) {
        StringBuilder text = new StringBuilder(rows.size() * 32);
        for (var row : rows) {
            text.append(row.getAlbumId()).append('\u0001').append(row.getAlbumName()).append('\u0001')
                    .append(row.getTrackTitle()).append('\u0001').append(row.getReleaseDate()).append('\u0002');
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
                .map(item -> hit(item.title(), item.href(), item.categoryLabel(), item.start().toString())).toList();
        if (hits.isEmpty() && source.incomplete()) throw new IllegalStateException("일정 검색 자료 일부를 가져오지 못했습니다.");
        return hits;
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
        return "cosmo";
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

        public Page(String keyword, String activeTab, List<Tab> tabs) {
            this(keyword, activeTab, tabs, List.of());
        }

        public Page(String keyword, String activeTab, List<Tab> tabs, List<Member> members) {
            this.keyword = keyword;
            this.activeTab = activeTab;
            this.tabs = tabs;
            this.members = members == null ? List.of() : List.copyOf(members);
        }

        public boolean isHasAny() {
            return !members.isEmpty() || !shortcuts(keyword).isEmpty() || tabs.stream().anyMatch(Tab::isHasHits);
        }

        public boolean isHasMembers() {
            return !members.isEmpty();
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

        public Tab(String id, String label, String href, String moreHref, List<Hit> hits, boolean active) {
            this(id, label, href, moreHref, hits, active, false);
        }

        public Tab(String id, String label, String href, String moreHref, List<Hit> hits, boolean active, boolean deferred) {
            this(id, label, href, moreHref, hits, active, deferred, false);
        }

        public Tab(String id, String label, String href, String moreHref, List<Hit> hits, boolean active,
                   boolean deferred, boolean failed) {
            int limit = "info".equals(id) || "schedule".equals(id) ? INFO_SCHEDULE_LIMIT : LIMIT;
            this.truncated = hits != null && hits.size() > limit;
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
            return hits.size();
        }

        public String getCountLabel() { return getCount() + (truncated ? "+" : ""); }

        public boolean isHasHits() {
            return !hits.isEmpty();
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
        private final List<SiteNavigation.Link> links;

        public Member(String name, String engName, String profileImage, String profileUrl) {
            this(name, engName, profileImage, profileUrl, List.of());
        }

        public Member(String name, String engName, String profileImage, String profileUrl, List<SiteNavigation.Link> links) {
            this.name = name;
            this.links = links;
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
        private final boolean objekt;
        private final String imageUrl;

        public Hit(String label, String href, String kind, String snippet) {
            this(label, href, kind, snippet, false, "");
        }

        public Hit(String label, String href, String kind, String snippet, boolean objekt, String imageUrl) {
            this.label = label;
            this.href = href;
            this.kind = kind;
            this.snippet = snippet;
            this.objekt = objekt;
            this.imageUrl = imageUrl == null ? "" : imageUrl;
        }

        public boolean isHasImage() {
            return !imageUrl.isBlank();
        }
    }
}
