package com.example.triplesweb.service;

import com.example.triplesweb.dto.ChemistryDto;
import com.example.triplesweb.dto.ChemistryGroupDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.entity.UnitMember;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaGroupMentions;
import com.example.triplesweb.media.MediaHashtags;
import com.example.triplesweb.media.MediaStoredCast;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRepository;
import com.example.triplesweb.repository.UnitRepository;
import com.example.triplesweb.util.MediaOrdering;
import com.example.triplesweb.util.MemberPortraitOptions;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 관리자가 검토하는 제안이다. 목록을 열거나 동기화할 때 저장하지 않는다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaCastSuggestionService {
    private static final Pattern NAME_ENDING = Pattern.compile(
            "(?<=[가-힣])(?:이의|이와|이도|이가|이는|이를|이한테|님과|님이|님을|님은)(?![가-힣])");
    private static final Pattern LYNN = Pattern.compile("(?<![가-힣])린(?:이|의|과|은|을|도)?(?![가-힣])");
    private final MediaRepository media;
    private final ArtistRepository artists;
    private final UnitRepository units;
    private final ChemistryService chemistryService;
    private final ChemistryGroupService chemistryGroupService;
    private final PlatformTransactionManager transactionManager;
    private final NamedParameterJdbcTemplate jdbc;
    private final MediaCatalogCache cache;
    private final YoutubeDataApiClient youtube;

    public record Suggestion(List<String> names, List<String> reasons, String confidence) {}
    public record Selection(String youtubeId, List<String> names, List<String> before) {}
    public record Result(String youtubeId, boolean applied, String reason) {}
    public record Labels(String tab, String subsection) {}
    private record GroupHit(String kind, String label, List<String> members, LocalDate formedOn) {}
    private record MatchGroup(GroupHit hit, MediaGroupMentions.Prepared aliases) {}
    private record Snapshot(String revision, Map<String, Suggestion> suggestions) {}
    private Snapshot snapshot;

    @Transactional(readOnly = true)
    public synchronized Map<String, Suggestion> suggestions(String revision, Map<String, Labels> labels) {
        if (snapshot != null && Objects.equals(revision, snapshot.revision())) return snapshot.suggestions();
        List<Artist> roster = artists.findAll();
        List<MatchGroup> groups = loadGroups(roster.size());
        Map<String, Suggestion> result = media.findEmptyCast().stream()
                .filter(row -> labels.containsKey(row.getYoutubeId()))
                .collect(Collectors.toUnmodifiableMap(Media::getYoutubeId, row -> {
                    Labels label = labels.get(row.getYoutubeId());
                    return suggest(row, label.tab(), label.subsection(), roster, groups);
                }));
        snapshot = new Snapshot(revision, result);
        return result;
    }

    public Map<String, Suggestion> lookup(List<String> ids) {
        if (ids.isEmpty()) return Map.of();
        List<Media> candidates = media.findEmptyCastByIds(ids);
        Set<String> eligible = candidates.stream().map(Media::getYoutubeId).collect(Collectors.toSet());
        if (eligible.isEmpty()) return Map.of();
        Map<String, String> snippets = youtube.castSnippets(ids.stream().filter(eligible::contains).toList());
        if (snippets.isEmpty()) return Map.of();
        List<Artist> roster = artists.findAll();
        List<MatchGroup> groups = loadGroups(roster.size());
        Map<String, Suggestion> found = new LinkedHashMap<>();
        for (Media row : candidates) {
            String extra = snippets.get(row.getYoutubeId());
            if (extra == null) continue;
            Media copy = Media.builder().youtubeId(row.getYoutubeId()).mediaTitle(row.getMediaTitle())
                    .description(extra).publishedOn(row.getPublishedOn()).subsection(row.getSubsection())
                    .channelId(row.getChannelId()).tab(row.getTab()).build();
            Suggestion inferred = suggest(copy, "", "", roster, groups);
            if (!inferred.names().isEmpty()) {
                found.put(row.getYoutubeId(), new Suggestion(inferred.names(),
                        List.of("YouTube 추가 조회 · " + String.join(" · ", inferred.reasons())), "medium"));
            }
        }
        return found;
    }

    public boolean lookupAvailable() {
        return youtube.hasApiKey();
    }

    Suggestion suggest(Media row, String tab, String sub, List<Artist> roster) {
        return suggest(row, tab, sub, roster, loadGroups(roster.size()));
    }

    private Suggestion suggest(Media row, String tab, String sub, List<Artist> roster, List<MatchGroup> groups) {
        String title = row.getMediaTitle();
        String description = row.getDescription();
        List<String> reasons = new ArrayList<>();
        Set<String> names = new LinkedHashSet<>();
        addMatches("제목", title, roster, names, reasons);
        addMatches("설명", description, roster, names, reasons);
        addMatches("하위 탭", sub, roster, names, reasons);
        addMatches("탭", tab, roster, names, reasons);

        int directCount = names.size();
        if (MediaSubsection.isMemberChannel(row.getChannelId())) {
            String host = "chaeyeon".equals(MediaSubsection.memberKey(row.getChannelId())) ? "김채연" : "정하연";
            if (roster.stream().anyMatch(a -> host.equals(a.getName())) && names.add(host)) {
                reasons.add("지정 채널: " + host);
            }
        }
        if (MediaSubsection.NASEOJIYU_CHANNEL.equals(row.getChannelId())) {
            for (String host : List.of("김나경", "윤서연", "이지우", "공유빈")) {
                if (roster.stream().anyMatch(a -> host.equals(a.getName()))) names.add(host);
            }
            reasons.add("지정 채널: 나서지유");
        }
        // 직접 이름·지정 채널 단서가 있으면 유닛·케미·그룹 전원으로 넓히지 않는다.
        if (!names.isEmpty()) {
            List<String> sorted = names.stream().sorted(Comparator.comparingInt(MemberPortraitOptions::memberIndex)).toList();
            return suggestion(sorted, reasons, directCount > 0 && names.size() <= 4 ? "high" : "medium");
        }

        var matches = MediaGroupMentions.matcher(title, description);
        List<GroupHit> hits = groups.stream()
                .filter(group -> matches.test(group.aliases()))
                .map(MatchGroup::hit).toList();
        List<GroupHit> unitsHit = hits.stream().filter(hit -> "유닛".equals(hit.kind())).toList();
        List<GroupHit> chemHits = hits.stream().filter(hit -> "케미".equals(hit.kind())).toList();
        if (!unitsHit.isEmpty() || !chemHits.isEmpty()) {
            Set<String> expanded = new LinkedHashSet<>();
            for (GroupHit hit : hits) {
                List<String> members = expand(roster, row.getPublishedOn(), hit.members());
                if (members.isEmpty()) continue;
                expanded.addAll(members);
                reasons.add(hit.kind() + ": " + hit.label());
            }
            names.addAll(expanded);
            boolean high = unitsHit.size() == 1 && chemHits.isEmpty() && row.getPublishedOn() != null
                    && formedBy(unitsHit.get(0), row.getPublishedOn()) && !names.isEmpty();
            List<String> sorted = names.stream().sorted(Comparator.comparingInt(MemberPortraitOptions::memberIndex)).toList();
            return suggestion(sorted, reasons, high ? "high" : "medium");
        }
        if (MediaHashtags.mentionsTripleS(title, description)
                && !MediaHashtags.looksFanMade(title, description) && !"solo".equals(row.getSubsection())
                && !"개인".equals(sub)) {
            names.addAll(expand(roster, row.getPublishedOn(), MemberPortraitOptions.koreanOrder()));
            reasons.add(row.getPublishedOn() == null ? "그룹 언급: tripleS 전원 (공개일 미상)"
                    : "그룹 언급: tripleS 전원 (" + row.getPublishedOn() + " 기준)");
        }
        List<String> sorted = names.stream().sorted(Comparator.comparingInt(MemberPortraitOptions::memberIndex)).toList();
        return suggestion(sorted, reasons, "low");
    }

    private static Suggestion suggestion(List<String> names, List<String> reasons, String confidence) {
        return new Suggestion(names, List.copyOf(reasons), names.isEmpty() ? "" : confidence);
    }

    private List<MatchGroup> loadGroups(int rosterSize) {
        List<MatchGroup> hits = new ArrayList<>();
        List<Unit> loaded = units.findAllForUnitPage();
        Set<Long> containers = new HashSet<>(jdbc.getJdbcTemplate().query(
                "select distinct parent_unit_id from unit where parent_unit_id is not null",
                (rs, row) -> rs.getLong(1)));
        for (Unit unit : loaded) {
            if (unit.getUnitId() != null && containers.contains(unit.getUnitId())) continue;
            List<String> members = unitMembers(unit);
            if (members.isEmpty() || members.size() >= rosterSize) continue;
            hits.add(matchGroup(new GroupHit("유닛", unit.getUnitName(), members,
                    MediaOrdering.parseDate(unit.getFormationDate())), unit.getUnitName(), unit.getSmallName()));
        }
        for (ChemistryDto chemistry : chemistryService.findAll()) {
            List<String> members = pairNames(chemistry.getMemberA(), chemistry.getMemberB());
            if (members.size() < 2) continue;
            String label = blankTo(chemistry.getLabel(), chemistry.getLabelEn());
            hits.add(matchGroup(new GroupHit("케미", label, members, null), chemistry.getLabel(), chemistry.getLabelEn()));
        }
        for (ChemistryGroupDto group : chemistryGroupService.findAll()) {
            List<String> members = group.getMembers() == null ? List.of() : group.getMembers();
            if (members.size() < 2 || members.size() >= rosterSize) continue;
            String label = blankTo(group.getLabel(), group.getLabelEn());
            hits.add(matchGroup(new GroupHit("케미", label, members, null), group.getLabel(), group.getLabelEn()));
        }
        return hits;
    }

    private static MatchGroup matchGroup(GroupHit hit, String first, String second) {
        List<MediaGroupMentions.Group> aliases = new ArrayList<>(2);
        if (first != null && !first.isBlank()) aliases.add(new MediaGroupMentions.Group(first, hit.members()));
        if (second != null && !second.isBlank()) aliases.add(new MediaGroupMentions.Group(second, hit.members()));
        return new MatchGroup(hit, MediaGroupMentions.prepare(aliases));
    }

    private static boolean formedBy(GroupHit hit, LocalDate published) {
        return hit.formedOn() == null || !published.isBefore(hit.formedOn());
    }

    private static List<String> unitMembers(Unit unit) {
        List<String> members = new ArrayList<>();
        if (unit.getUnitMembers() == null) return members;
        for (UnitMember member : unit.getUnitMembers()) {
            Artist artist = member.getArtist();
            if (artist != null && artist.getName() != null && !artist.getName().isBlank()) {
                members.add(artist.getName().trim());
            }
        }
        return members;
    }

    private static List<String> pairNames(String first, String second) {
        List<String> members = new ArrayList<>(2);
        if (first != null && !first.isBlank()) members.add(first.trim());
        if (second != null && !second.isBlank()) members.add(second.trim());
        return members;
    }

    private static String blankTo(String first, String second) {
        if (first != null && !first.isBlank()) return first.trim();
        return second == null ? "" : second.trim();
    }

    private static void addMatches(String source, String text, List<Artist> roster,
                                   Set<String> names, List<String> reasons) {
        if (text == null || text.isBlank()) return;
        String normalized = NAME_ENDING.matcher(text).replaceAll("");
        if (LYNN.matcher(normalized).find()) normalized += " #린";
        List<String> found = MediaStoredCast.match(normalized, "", roster).stream()
                .map(Artist::getName).filter(name -> !names.contains(name)).toList();
        names.addAll(found);
        if (!found.isEmpty()) reasons.add(source + ": " + (source.endsWith("탭") ? text : String.join(", ", found)));
    }

    private static List<String> expand(List<Artist> roster, LocalDate published, List<String> members) {
        return roster.stream().filter(a -> members.contains(a.getName())).filter(a -> {
            LocalDate reveal = MediaOrdering.parseDate(a.getRevealDate());
            // 일부 초기 자료의 공개 연도가 생년보다 빠르다. 이때는 다음 S의 공개일까지 보수적으로 제외한다.
            if (reveal == null || reveal.getYear() < 2022) {
                int next = MemberPortraitOptions.memberIndex(a.getName()) + 1;
                reveal = roster.stream().filter(other -> MemberPortraitOptions.memberIndex(other.getName()) == next)
                        .map(other -> MediaOrdering.parseDate(other.getRevealDate()))
                        .filter(date -> date != null && date.getYear() >= 2022).findFirst().orElse(null);
            }
            return published == null || (reveal != null && !reveal.isAfter(published));
        }).map(Artist::getName).toList();
    }

    /** 영상별 커밋으로 앞서 완료된 교체를 유지한다. */
    public List<Result> apply(List<Selection> selections) {
        Map<String, Long> artistIds = artists.findAll().stream()
                .collect(Collectors.toMap(a -> MediaOrdering.memberKey(a.getName()), Artist::getArtistId,
                        (first, second) -> first));
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        List<Result> results = new ArrayList<>(selections.size());
        boolean applied = false;
        try {
            for (Selection selection : selections) {
                try {
                    Result result = transaction.execute(status -> replaceCast(selection, artistIds));
                    results.add(result);
                    applied |= result.applied();
                } catch (DataAccessException | TransactionException ex) {
                    log.warn("영상 멤버 교체 실패 ({}): {}", selection.youtubeId(), ex.getClass().getSimpleName());
                    results.add(new Result(selection.youtubeId(), false, "저장 실패"));
                }
            }
            return results;
        } finally {
            if (applied) cache.evictAfterCommit();
        }
    }

    private Result replaceCast(Selection selection, Map<String, Long> artistIds) {
        String id = selection.youtubeId();
        Map<String, String> args = Map.of("id", id);
        List<Long> locked = jdbc.queryForList("select id from media where youtube_id = :id for update", args, Long.class);
        if (locked.isEmpty()) return new Result(id, false, "영상을 찾을 수 없음");
        if (!jdbc.queryForList("select youtube_id from media_removal where youtube_id = lower(:id)",
                args, String.class).isEmpty()) return new Result(id, false, "삭제된 영상");
        Map<String, Long> parent = Map.of("mediaId", locked.get(0));
        Set<String> current = normalized(jdbc.queryForList("""
                select a.name from media_artist ma join artist a on a.artist_id = ma.artist_id
                where ma.media_id = :mediaId
                """, parent, String.class));
        if (selection.before() == null || !current.equals(normalized(selection.before()))) {
            return new Result(id, false, "다른 곳에서 먼저 수정됨");
        }
        if (selection.names() != null && selection.names().size() > 24) {
            return new Result(id, false, "최대 24명까지 적용할 수 있음");
        }
        Set<String> valid = normalized(selection.names());
        valid.retainAll(artistIds.keySet());
        if (valid.isEmpty()) return new Result(id, false, "유효한 멤버 없음");
        if (valid.equals(current)) return new Result(id, false, "변경 없음");
        jdbc.update("delete from media_artist where media_id = :mediaId", parent);
        jdbc.getJdbcTemplate().batchUpdate("insert into media_artist (media_id, artist_id) values (?, ?)",
                valid.stream().map(artistIds::get).toList(), 24, (statement, artistId) -> {
                    statement.setLong(1, locked.get(0));
                    statement.setLong(2, artistId);
                });
        return new Result(id, true, "");
    }

    private static Set<String> normalized(List<String> names) {
        if (names == null) return new LinkedHashSet<>();
        return names.stream().filter(Objects::nonNull).map(MediaOrdering::memberKey)
                .filter(key -> !key.isEmpty()).collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
