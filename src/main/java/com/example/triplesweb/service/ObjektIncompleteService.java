package com.example.triplesweb.service;

import com.example.triplesweb.dto.ObjektCatalogDto;
import com.example.triplesweb.entity.ObjektCatalog;
import com.example.triplesweb.repository.ObjektCatalogRepository;
import com.example.triplesweb.repository.ObjektDescriptionRepository;
import com.example.triplesweb.util.MemberPortraitOptions;
import com.example.triplesweb.util.ObjektDescriptionKeys;
import com.example.triplesweb.util.TripleSMembers;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ObjektIncompleteService {
    private static final int PAGE_SIZE = 20;
    private static final int MAX_APPLY = 20000;
    private static final long CACHE_NANOS = Duration.ofMinutes(10).toNanos();
    private static final long FAIL_CACHE_NANOS = Duration.ofMinutes(1).toNanos();
    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private final ObjektCatalogRepository catalog;
    private final ObjektDescriptionRepository descriptions;
    private final ObjektDescriptionEditor editor;
    private final ObjektService objekts;
    private final ObjektBackImageFiles files;
    private CandidateCache cache;

    public record Card(long id, String member, String english, String memberSlug, String slug, String front) {}
    public record Group(long anchor, String season, String number, String cardClass, Instant issued,
                        int count, List<Card> descriptionCards, List<Card> backCards) {
        public boolean needsDescription() { return !descriptionCards.isEmpty(); }
        public boolean needsBack() { return !backCards.isEmpty(); }
        public int descriptionCount() { return descriptionCards.size(); }
        public int backCount() { return backCards.size(); }
        public String issuedLabel() {
            return Instant.MIN.equals(issued) ? "발행일 미상" : issued.atZone(SEOUL).toLocalDate().toString();
        }
    }
    public record Page(List<Group> groups, int groupCount, int cardCount, int page, int pageCount) {}
    public record Result(int saved, int skipped, int failed) {}
    private record CandidateCache(long loadedAt, Map<String, String> images, boolean unavailable) {}
    private record GroupKey(String season, String number, Long standalone) {}

    public Page page(String filter, boolean allDates, int page) {
        Set<String> described = descriptions.findDescriptionTexts().stream()
                .filter(row -> !row.getDescription().isBlank())
                .map(ObjektDescriptionRepository.KeyAndText::getObjektKey).collect(Collectors.toSet());
        Map<GroupKey, List<ObjektCatalog>> grouped = stored().stream()
                .collect(Collectors.groupingBy(row -> new GroupKey(normalize(row.getSeason()),
                        normalize(row.getCollectionNo()), groupable(row) ? null : row.getId())));
        Instant cutoff = Instant.now().minus(Duration.ofDays(60));
        List<Group> groups = new ArrayList<>();
        for (List<ObjektCatalog> rows : grouped.values()) {
            ObjektCatalog latest = rows.stream().max(Comparator.comparing(ObjektIncompleteService::issued)).orElseThrow();
            if (!allDates && issued(latest).isBefore(cutoff)) continue;
            List<Card> missingDescriptions = new ArrayList<>();
            List<Card> missingBacks = new ArrayList<>();
            int count = 0;
            rows.sort(Comparator.comparing(ObjektCatalog::getId));
            for (ObjektCatalog row : rows) {
                Map<String, Object> view = ObjektCatalogDto.toView(row);
                boolean description = ObjektDescriptionKeys.readKeys(view, "").stream().noneMatch(described::contains);
                boolean back = missingBack(row);
                if (("back".equals(filter) && !back) || ("description".equals(filter) && !description)
                        || (!description && !back)) continue;
                Card card = card(row, view);
                if (description && !"back".equals(filter)) missingDescriptions.add(card);
                if (back && !"description".equals(filter)) missingBacks.add(card);
                count++;
            }
            if (count > 0) {
                groups.add(new Group(rows.get(0).getId(), value(latest.getSeason()), value(latest.getCollectionNo()),
                        value(latest.getObjektClass()), issued(latest), count, missingDescriptions, missingBacks));
            }
        }
        groups.sort(Comparator.comparing(Group::issued).reversed().thenComparingLong(Group::anchor));
        int pages = Math.max(1, (groups.size() + PAGE_SIZE - 1) / PAGE_SIZE);
        int current = Math.min(Math.max(page, 0), pages - 1);
        int start = current * PAGE_SIZE;
        return new Page(groups.subList(start, Math.min(start + PAGE_SIZE, groups.size())), groups.size(),
                groups.stream().mapToInt(Group::count).sum(), current, pages);
    }

    public Result fillDescription(long anchor, Collection<Long> keys, String text) {
        Set<Long> requested = keys(keys, MAX_APPLY);
        if (text == null || text.isBlank() || text.length() > 10000) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "설명을 1~10,000자로 입력해 주세요.");
        }
        List<Map<String, Object>> cards = group(anchor).stream().map(row -> {
            Map<String, Object> item = new LinkedHashMap<>(ObjektCatalogDto.toView(row));
            item.put("catalogId", row.getId());
            return item;
        }).toList();
        if (!cards.stream().map(card -> card.get("catalogId")).collect(Collectors.toSet()).containsAll(requested)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "선택한 묶음의 카드만 저장할 수 있습니다.");
        }
        try {
            var result = editor.fillMissing(cards, requested, text.strip());
            return new Result(result.saved(), result.skipped(), 0);
        } catch (RuntimeException ex) {
            log.warn("오브젝트 설명 저장 실패 (묶음 {})", anchor, ex);
            return new Result(0, 0, requested.size());
        }
    }

    public Map<Long, String> findCandidates() {
        Map<String, String> images = candidates(true);
        Map<Long, String> matches = new LinkedHashMap<>();
        for (ObjektCatalog row : stored()) {
            String image = images.get(collectionKey(row.getCollectionId()));
            if (image != null && missingBack(row)) matches.put(row.getId(), image);
        }
        return matches;
    }

    public Result applyCandidates(Collection<Long> keys) {
        Set<Long> requested = keys(keys, MAX_APPLY);
        Map<String, String> images = candidates(false);
        Map<Long, ObjektCatalog> rows = catalog.findAllById(requested).stream()
                .filter(ObjektIncompleteService::isTripleS)
                .collect(Collectors.toMap(ObjektCatalog::getId, row -> row));
        return fillBacks(requested, id -> {
            ObjektCatalog row = rows.get(id);
            if (row == null) throw new IOException("카드를 찾을 수 없습니다.");
            String url = images.get(collectionKey(row.getCollectionId()));
            if (url == null) throw new IOException("후보가 없습니다.");
            return missingBack(row) ? url : null;
        }, false);
    }

    public Result upload(long anchor, List<Long> keys, List<MultipartFile> uploads) {
        Set<Long> requested = keys(keys, 30);
        if (requested.size() != keys.size() || keys.size() != uploads.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "파일마다 서로 다른 카드를 선택해 주세요.");
        }
        Map<Long, ObjektCatalog> rows = group(anchor).stream()
                .collect(Collectors.toMap(ObjektCatalog::getId, row -> row));
        if (!rows.keySet().containsAll(requested)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Map<Long, MultipartFile> byKey = new HashMap<>();
        for (int i = 0; i < keys.size(); i++) byKey.put(keys.get(i), uploads.get(i));
        return fillBacks(requested, id -> missingBack(rows.get(id)) ? files.save(byKey.get(id)) : null, true);
    }

    @FunctionalInterface
    private interface ImageSource {
        String image(long id) throws IOException;
    }

    private Result fillBacks(Set<Long> keys, ImageSource source, boolean upload) {
        int saved = 0;
        int skipped = 0;
        int failed = 0;
        for (long id : keys) {
            String image = null;
            boolean updated = false;
            try {
                image = source.image(id);
                updated = image != null && catalog.fillMissingBackImage(id, image) == 1;
                if (updated) saved++;
                else skipped++;
            } catch (IOException | RuntimeException ex) {
                failed++;
                log.warn("오브젝트 뒷면 저장 실패 (카드 {})", id, ex);
            } finally {
                if (upload && image != null && !updated) {
                    try {
                        files.delete(image);
                    } catch (RuntimeException ex) {
                        log.warn("오브젝트 미사용 업로드 삭제 실패 (카드 {})", id, ex);
                    }
                }
            }
        }
        if (saved > 0) objekts.reloadStoredCatalog();
        return new Result(saved, skipped, failed);
    }

    private synchronized Map<String, String> candidates(boolean allowFetch) {
        long ttl = cache != null && cache.unavailable() ? FAIL_CACHE_NANOS : CACHE_NANOS;
        if (cache == null || System.nanoTime() - cache.loadedAt() >= ttl) {
            if (!allowFetch) throw new ResponseStatusException(HttpStatus.CONFLICT, "공개 목록에서 다시 찾아 주세요.");
            try {
                Map<String, String> images = new HashMap<>();
                Set<String> ambiguous = new HashSet<>();
                for (ObjektCatalog row : objekts.fetchExternalCatalog()) {
                    String key = collectionKey(row.getCollectionId());
                    String image = row.getBackImage();
                    if (key.isEmpty() || !validCandidate(image)) continue;
                    if (images.putIfAbsent(key, image) != null) ambiguous.add(key);
                }
                ambiguous.forEach(images::remove);
                cache = new CandidateCache(System.nanoTime(), Map.copyOf(images), false);
            } catch (RuntimeException ex) {
                log.warn("오브젝트 공개 목록 읽기 실패", ex);
                cache = new CandidateCache(System.nanoTime(), Map.of(), true);
            }
        }
        if (cache.unavailable()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "지금은 공개 목록을 읽을 수 없습니다.");
        }
        return cache.images();
    }

    private List<ObjektCatalog> stored() {
        // mintPending views exist only in the in-memory catalog, outside this table.
        return catalog.findByArtistIgnoreCaseOrderByNumberValueAsc("triples");
    }

    private List<ObjektCatalog> group(long anchor) {
        ObjektCatalog row = catalog.findById(anchor).filter(ObjektIncompleteService::isTripleS)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
        return groupable(row) ? catalog.findTripleSGroup(row.getSeason().strip(), row.getCollectionNo().strip())
                : List.of(row);
    }

    private static Set<Long> keys(Collection<Long> raw, int max) {
        if (raw == null || raw.isEmpty() || raw.size() > max || raw.stream().anyMatch(Objects::isNull)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "카드를 선택해 주세요.");
        }
        return new LinkedHashSet<>(raw);
    }

    private static Card card(ObjektCatalog row, Map<String, Object> view) {
        String member = MemberPortraitOptions.displayMember((String) view.get("member"));
        String token = ObjektDescriptionKeys.memberOf(view);
        String english = TripleSMembers.NAME_EN_BY_KO.getOrDefault(member, "");
        return new Card(row.getId(), member, english, token, value(row.getSlug()),
                blank(row.getThumbnailImage()) ? value(row.getFrontImage()) : row.getThumbnailImage());
    }

    private static Instant issued(ObjektCatalog row) {
        String date = value(row.getCreatedAt());
        try {
            return Instant.parse(date);
        } catch (DateTimeParseException ex) {
            try {
                return LocalDate.parse(date).atStartOfDay(SEOUL).toInstant();
            } catch (DateTimeParseException ignored) {
                return Instant.MIN;
            }
        }
    }

    private static boolean validCandidate(String image) {
        if (blank(image) || image.length() > 500) return false;
        try {
            URI uri = URI.create(image);
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getUserInfo() == null;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static boolean missingBack(ObjektCatalog row) { return blank(row.getBackImage()) && blank(row.getOriginalBackImage()); }
    private static boolean isTripleS(ObjektCatalog row) { return "triples".equalsIgnoreCase(row.getArtist()); }
    private static boolean groupable(ObjektCatalog row) { return !blank(row.getSeason()) && !blank(row.getCollectionNo()); }
    private static boolean blank(String value) { return value == null || value.isBlank(); }
    private static String value(String value) { return value == null ? "" : value; }
    private static String normalize(String value) { return value(value).strip().toLowerCase(Locale.ROOT); }
    private static String collectionKey(String value) { return value(value).toLowerCase(Locale.ROOT); }
}
