package com.example.triplesweb.controller;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.SocialMediaLinks;
import com.example.triplesweb.repository.MediaRemovalRepository;
import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.MediaCastSuggestionService;
import com.example.triplesweb.service.MediaCastSuggestionService.Result;
import com.example.triplesweb.service.MediaCastSuggestionService.Selection;
import com.example.triplesweb.service.MediaCastSuggestionService.Suggestion;
import com.example.triplesweb.util.MediaOrdering;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/media/official")
@RequiredArgsConstructor
public class MediaCastController {
    private static final Pattern IGNORED = Pattern.compile("[\\u0000-\\u001f\\u007f-\\u009f\\u200b\\ufeff]");
    private static final Pattern WHITESPACE = Pattern.compile("\\s+", Pattern.UNICODE_CHARACTER_CLASS);
    private final AboutAdminAuth auth;
    private final MediaCastSuggestionService suggestions;
    private final MediaArchiveController archive;
    private final MediaCatalogCache cache;
    private final MediaRemovalRepository removals;

    public record Row(String youtubeId, String title, String tab, String tabLabel, String subsection,
                      String subsectionLabel, String publishedOn, long views, String duration,
                      String state, List<String> before, List<String> names, String confidence, List<String> reasons) {}
    public record Entry(String youtubeId, String state, List<String> before, List<String> names, String confidence) {}
    public record Page(List<Row> items, int total, int page, int totalPages, int pageSize, boolean lookupAvailable) {}
    private record Candidate(MediaDto video, String subsection, Entry entry, List<String> reasons) {
        Row row() {
            return new Row(entry.youtubeId(), video.getTitle(), video.getTab(), video.getTabLabel(), subsection,
                    video.getSubsectionLabel(), video.getPublishedOn(), views(video), video.getDuration(),
                    entry.state(), entry.before(), entry.names(), entry.confidence(), reasons);
        }
    }

    @GetMapping("/cast-suggestions/list")
    public ResponseEntity<Page> list(@RequestParam Map<String, String> params, HttpServletRequest request,
                                     HttpSession session) {
        auth.requireAdmin(request, session);
        List<Candidate> filtered = filtered(params);
        int size = number(params.get("size"), 20, 50);
        int totalPages = Math.max(1, (filtered.size() + size - 1) / size);
        int page = number(params.get("page"), 1, totalPages);
        int start = (page - 1) * size;
        var items = filtered.subList(start, Math.min(start + size, filtered.size())).stream()
                .map(Candidate::row).toList();
        return noStore(new Page(items, filtered.size(), page, totalPages, size, suggestions.lookupAvailable()));
    }

    @GetMapping("/cast-suggestions/ids")
    public ResponseEntity<List<Entry>> ids(@RequestParam Map<String, String> params, HttpServletRequest request,
                                          HttpSession session) {
        auth.requireAdmin(request, session);
        return noStore(filtered(params).stream().map(Candidate::entry).toList());
    }

    @GetMapping("/cast-suggestions/video")
    public ResponseEntity<Map<String, Object>> video(@RequestParam String youtubeId, HttpServletRequest request,
                                                     HttpSession session) {
        auth.requireAdmin(request, session);
        Map<String, Object> row = invalidId(youtubeId) || removals.existsById(youtubeId.toLowerCase(Locale.ROOT))
                ? null : archive.castEditRow(youtubeId);
        return row == null ? ResponseEntity.status(HttpStatus.NOT_FOUND).cacheControl(CacheControl.noStore()).build()
                : noStore(row);
    }

    public record Preview(String youtubeId, String title, String description, String publishedOn,
                          String tab, String channelId, boolean editing) {}

    @PostMapping("/cast-suggestions/preview")
    public ResponseEntity<Suggestion> preview(@RequestBody Preview body, HttpServletRequest request,
                                               HttpSession session) {
        auth.requireAdmin(request, session);
        if (body.title() == null || body.title().length() > 255
                || body.description() != null && body.description().length() > 60000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "제목과 설명을 확인해 주세요.");
        }
        return noStore(suggestions.preview(body.youtubeId(), body.title(), body.description(),
                body.publishedOn(), body.tab(), body.channelId(), body.editing()));
    }

    @PostMapping("/cast-suggestions/youtube")
    public ResponseEntity<Map<String, Suggestion>> lookup(@RequestBody List<String> ids,
                                                          HttpServletRequest request, HttpSession session) {
        auth.requireAdmin(request, session);
        if (ids.size() > 20 || ids.stream().anyMatch(MediaCastController::invalidId)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "조회할 영상을 확인해 주세요.");
        }
        if (ids.isEmpty()) return noStore(Map.of());
        Set<String> requested = Set.copyOf(ids);
        List<String> unmatched = filtered(Map.of("state", "unmatched")).stream()
                .map(candidate -> candidate.entry().youtubeId()).filter(requested::contains).toList();
        return noStore(suggestions.lookup(unmatched));
    }

    @PostMapping("/cast-suggestions")
    public List<Result> apply(@RequestBody List<Selection> body, HttpServletRequest request, HttpSession session) {
        auth.requireAdmin(request, session);
        if (body.isEmpty() || body.size() > 200 || body.stream().anyMatch(item -> item == null
                || invalidId(item.youtubeId()) || item.before() == null)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "적용할 영상을 확인해 주세요.");
        }
        return suggestions.apply(body);
    }

    private List<Candidate> filtered(Map<String, String> params) {
        String revision = cache.revision();
        List<MediaDto> videos = archive.youtubeCastVideos();
        Set<String> eligible = videos.stream().map(MediaDto::getYoutubeId).collect(Collectors.toSet());
        var inferred = suggestions.suggestions(revision, eligible);
        String query = fold(params.get("q"));
        String tab = params.getOrDefault("tab", "");
        String sub = params.getOrDefault("sub", "");
        String state = option(params, "state", Set.of("saved", "review", "suggested", "unmatched"), "all");
        String confidence = option(params, "confidence", Set.of("high", "medium", "low"), "all");
        LocalDate start = date(params.get("from"));
        LocalDate end = date(params.get("to"));
        boolean reversed = start != null && end != null && start.isAfter(end);
        LocalDate from = reversed ? end : start;
        LocalDate to = reversed ? start : end;
        return videos.stream().filter(video -> (tab.isEmpty() || tab.equals(video.getTab()))
                        && (query.isEmpty() || fold(video.getTitle()).contains(query)
                            || fold(video.getYoutubeId()).contains(query))
                        && inRange(video, from, to))
                .map(video -> candidate(video, inferred.get(video.getYoutubeId())))
                .filter(candidate -> (sub.isEmpty() || sub.equals(candidate.subsection()))
                        && ("all".equals(state) || state.equals(candidate.entry().state()))
                        && ("all".equals(confidence) || confidence.equals(candidate.entry().confidence())))
                .sorted(Comparator.comparing(Candidate::video, ordering(params.getOrDefault("sort", "latest"))))
                .toList();
    }

    private Candidate candidate(MediaDto video, Suggestion suggestion) {
        List<String> before = video.getArtistNames() == null ? List.of()
                : Arrays.stream(video.getArtistNames().split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();
        String id = video.getYoutubeId();
        String sub = archive.catalogSubsection(video);
        if (!before.isEmpty()) {
            boolean confident = suggestion != null && !suggestion.names().isEmpty()
                    && ("high".equals(suggestion.confidence()) || "medium".equals(suggestion.confidence()));
            if (confident && !Set.copyOf(before).equals(Set.copyOf(suggestion.names()))) {
                return new Candidate(video, sub, new Entry(id, "review", before, suggestion.names(),
                        suggestion.confidence()), suggestion.reasons());
            }
            return new Candidate(video, sub, new Entry(id, "saved", before, before, ""), List.of());
        }
        if (suggestion == null || suggestion.names().isEmpty()) {
            return new Candidate(video, sub, new Entry(id, "unmatched", before, List.of(), ""), List.of());
        }
        return new Candidate(video, sub, new Entry(id, "suggested", before, suggestion.names(), suggestion.confidence()),
                suggestion.reasons());
    }

    private static Comparator<MediaDto> ordering(String sort) {
        Comparator<MediaDto> id = by(MediaDto::getId, true);
        return switch (sort) {
            case "registered" -> id;
            case "oldest" -> by(v -> date(v.getPublishedOn()), false).thenComparing(id);
            case "views" -> by(MediaCastController::views, true).thenComparing(id);
            case "viewsAsc" -> by(MediaCastController::views, false).thenComparing(id);
            case "short" -> by(v -> MediaOrdering.durationSeconds(v.getDuration()), false).thenComparing(id);
            case "long" -> by(v -> MediaOrdering.durationSeconds(v.getDuration()), true).thenComparing(id);
            default -> by(v -> date(v.getPublishedOn()), true).thenComparing(id);
        };
    }

    private static <T extends Comparable<? super T>> Comparator<MediaDto> by(Function<MediaDto, T> fetch,
                                                                            boolean descending) {
        Comparator<T> order = descending ? Comparator.reverseOrder() : Comparator.naturalOrder();
        return Comparator.comparing(fetch, Comparator.nullsLast(order));
    }

    private static long views(MediaDto video) {
        return video.getViews() == null ? 0 : video.getViews();
    }

    private static LocalDate date(String value) {
        return value != null && value.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") ? MediaOrdering.parseDate(value) : null;
    }

    private static boolean inRange(MediaDto video, LocalDate from, LocalDate to) {
        if (from == null && to == null) return true;
        LocalDate date = date(video.getPublishedOn());
        return date != null && (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to));
    }

    private static String fold(String value) {
        if (value == null) return "";
        String folded = Normalizer.normalize(value, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        return WHITESPACE.matcher(IGNORED.matcher(folded).replaceAll("")).replaceAll(" ").trim();
    }

    private static int number(String value, int fallback, int max) {
        if (value == null || !value.matches("[+-]?[0-9]+")) return fallback;
        try {
            return (int) Math.max(1, Math.min(Long.parseLong(value), max));
        } catch (NumberFormatException ignored) {
            return value.startsWith("-") ? 1 : max;
        }
    }

    private static String option(Map<String, String> params, String key, Set<String> allowed, String fallback) {
        String value = params.getOrDefault(key, fallback);
        return allowed.contains(value) ? value : fallback;
    }

    private static boolean invalidId(String id) {
        return id == null || id.isBlank() || id.length() > 32 || SocialMediaLinks.isStorageKey(id);
    }

    private static <T> ResponseEntity<T> noStore(T body) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(body);
    }
}
