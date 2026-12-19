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
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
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
    private final MediaNavService nav;
    private final NamedParameterJdbcTemplate jdbc;
    private final MediaCatalogCache cache;
    private final YoutubeDataApiClient youtube;

    public record Suggestion(String youtubeId, String title, String thumbnail, String tabLabel,
                             String subsectionLabel, List<String> names, List<String> reasons, boolean highConfidence) {}
    public record Preview(List<Suggestion> suggestions, int unmatched, boolean lookupAvailable, int snippetsRead) {}
    public record Selection(String youtubeId, List<String> names) {}
    public record Result(String youtubeId, boolean applied, String reason) {}
    private record GroupHit(String kind, String label, List<String> members, LocalDate formedOn) {}

    @Transactional(readOnly = true)
    public Preview preview() {
        return collect(false);
    }

    // 외부 요청을 기다리는 동안 DB 트랜잭션을 열어 두지 않는다.
    public Preview lookup() {
        return collect(true);
    }

    private Preview collect(boolean lookup) {
        List<Artist> roster = artists.findAll();
        var tabs = nav.state().tabs();
        List<Suggestion> suggestions = new ArrayList<>();
        Map<Media, Suggestion> missing = new LinkedHashMap<>();
        for (Media row : media.findEmptyCast()) {
            var tab = tabs.stream().filter(t -> t.key().equals(row.getTab())).findFirst().orElse(null);
            String sub = row.getSubsection();
            if (sub == null) {
                sub = MediaSubsection.automaticKey(row.getTab(), row.getMediaTitle(), row.getChannelId(), row.getPublishedOn());
            }
            List<String> keys = sub == null ? List.of() : Arrays.asList(sub.split(","));
            String label = tab == null ? "" : tab.subsections().stream().filter(s -> keys.contains(s.key()))
                    .map(MediaNavService.SubDef::label).collect(Collectors.joining(", "));
            Suggestion suggestion = suggest(row, tab == null ? row.getTab() : tab.label(), label, roster);
            if (suggestion.names().isEmpty()) missing.put(row, suggestion);
            else suggestions.add(suggestion);
        }
        Map<String, String> snippets = lookup
                ? youtube.castSnippets(missing.values().stream().map(Suggestion::youtubeId).toList()) : Map.of();
        int unmatched = missing.size();
        for (var entry : missing.entrySet()) {
            Suggestion original = entry.getValue();
            String extra = snippets.get(original.youtubeId());
            if (extra == null) continue;
            Media row = entry.getKey();
            Media copy = Media.builder().youtubeId(original.youtubeId()).mediaTitle(original.title())
                    .description(extra).publishedOn(row.getPublishedOn()).subsection(row.getSubsection())
                    .channelId(row.getChannelId()).tab(row.getTab()).build();
            Suggestion inferred = suggest(copy, original.tabLabel(), original.subsectionLabel(), roster);
            if (inferred.names().isEmpty()) continue;
            suggestions.add(new Suggestion(original.youtubeId(), original.title(), original.thumbnail(),
                    original.tabLabel(), original.subsectionLabel(), inferred.names(),
                    List.of("YouTube 추가 조회 · " + String.join(" · ", inferred.reasons())), false));
            unmatched--;
        }
        suggestions.sort(Comparator.comparing(Suggestion::highConfidence).reversed());
        return new Preview(suggestions, unmatched, youtube.hasApiKey() && !lookup, snippets.size());
    }

    Suggestion suggest(Media row, String tab, String sub, List<Artist> roster) {
        String title = row.getMediaTitle();
        String description = row.getDescription();
        List<String> reasons = new ArrayList<>();
        Set<String> names = new LinkedHashSet<>();
        addMatches("제목", title, roster, names, reasons);
        addMatches("설명", description, roster, names, reasons);
        addMatches("하위 탭", sub, roster, names, reasons);
        addMatches("탭", tab, roster, names, reasons);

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
            return suggestion(row, tab, sub, sorted, reasons, names.size() <= 4);
        }

        List<GroupHit> hits = groupHits(title, description, roster);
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
            return suggestion(row, tab, sub, sorted, reasons, high);
        }
        if (MediaHashtags.mentionsTripleS(title, description)
                && !MediaHashtags.looksFanMade(title, description) && !"solo".equals(row.getSubsection())
                && !"개인".equals(sub)) {
            names.addAll(expand(roster, row.getPublishedOn(), MemberPortraitOptions.koreanOrder()));
            reasons.add(row.getPublishedOn() == null ? "그룹 언급: tripleS 전원 (공개일 미상)"
                    : "그룹 언급: tripleS 전원 (" + row.getPublishedOn() + " 기준)");
        }
        List<String> sorted = names.stream().sorted(Comparator.comparingInt(MemberPortraitOptions::memberIndex)).toList();
        return suggestion(row, tab, sub, sorted, reasons, false);
    }

    private static Suggestion suggestion(Media row, String tab, String sub, List<String> names,
                                         List<String> reasons, boolean high) {
        return new Suggestion(row.getYoutubeId(), row.getMediaTitle(),
                "https://img.youtube.com/vi/" + row.getYoutubeId() + "/mqdefault.jpg",
                tab, sub, names, reasons, high && !names.isEmpty());
    }

    private List<GroupHit> groupHits(String title, String description, List<Artist> roster) {
        List<GroupHit> hits = new ArrayList<>();
        List<Unit> loaded = units.findAllForUnitPage();
        Set<Long> containers = new HashSet<>(jdbc.getJdbcTemplate().query(
                "select distinct parent_unit_id from unit where parent_unit_id is not null",
                (rs, row) -> rs.getLong(1)));
        int rosterSize = roster.size();
        for (Unit unit : loaded) {
            if (unit.getUnitId() != null && containers.contains(unit.getUnitId())) continue;
            List<String> members = unitMembers(unit);
            if (members.isEmpty() || members.size() >= rosterSize) continue;
            if (!mentioned(title, description, unit.getUnitName(), unit.getSmallName(), members)) continue;
            hits.add(new GroupHit("유닛", unit.getUnitName(), members, MediaOrdering.parseDate(unit.getFormationDate())));
        }
        for (ChemistryDto chemistry : chemistryService.findAll()) {
            List<String> members = pairNames(chemistry.getMemberA(), chemistry.getMemberB());
            if (members.size() < 2) continue;
            String label = blankTo(chemistry.getLabel(), chemistry.getLabelEn());
            if (!mentioned(title, description, chemistry.getLabel(), chemistry.getLabelEn(), members)) continue;
            hits.add(new GroupHit("케미", label, members, null));
        }
        for (ChemistryGroupDto group : chemistryGroupService.findAll()) {
            List<String> members = group.getMembers() == null ? List.of() : group.getMembers();
            if (members.size() < 2 || members.size() >= rosterSize) continue;
            String label = blankTo(group.getLabel(), group.getLabelEn());
            if (!mentioned(title, description, group.getLabel(), group.getLabelEn(), members)) continue;
            hits.add(new GroupHit("케미", label, members, null));
        }
        return hits;
    }

    private static boolean mentioned(String title, String description, String first, String second, List<String> members) {
        List<MediaGroupMentions.Group> groups = new ArrayList<>();
        if (first != null && !first.isBlank()) groups.add(new MediaGroupMentions.Group(first, members));
        if (second != null && !second.isBlank()) groups.add(new MediaGroupMentions.Group(second, members));
        return !groups.isEmpty() && !MediaGroupMentions.membersIn(title, description, groups).isEmpty();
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

    /** 부모 행 잠금 대기 후 최신 출연을 다시 읽는다. media 자체는 version을 포함해 갱신하지 않는다. */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public List<Result> apply(List<Selection> selections) {
        if (selections == null || selections.isEmpty()) return List.of();
        Map<String, Long> artistIds = artists.findAll().stream()
                .collect(Collectors.toMap(Artist::getName, Artist::getArtistId));
        List<String> ids = selections.stream().map(Selection::youtubeId).filter(Objects::nonNull).distinct().sorted().toList();
        if (ids.isEmpty()) return List.of();
        Map<String, Long> locked = new HashMap<>();
        jdbc.query("""
                select id, youtube_id from media where youtube_id in (:ids)
                order by id for update
                """, Map.of("ids", ids), rs -> { locked.put(rs.getString(2), rs.getLong(1)); });
        List<String> empty = jdbc.queryForList("""
                select youtube_id from media m where youtube_id in (:ids)
                  and not exists (select 1 from media_artist a where a.media_id = m.id)
                  and not exists (select 1 from media_removal r where r.youtube_id = lower(m.youtube_id))
                """, Map.of("ids", ids), String.class);
        Set<String> available = new LinkedHashSet<>(empty);
        List<Result> results = new ArrayList<>();
        List<Long[]> links = new ArrayList<>();
        for (Selection selection : selections) {
            String id = selection.youtubeId();
            Long mediaId = locked.get(id);
            List<Long> valid = selection.names() == null ? List.of() : selection.names().stream()
                    .map(artistIds::get).filter(Objects::nonNull).distinct().toList();
            if (mediaId == null) results.add(new Result(id, false, "영상을 찾을 수 없음"));
            else if (valid.isEmpty()) results.add(new Result(id, false, "유효한 멤버 없음"));
            else if (!available.remove(id)) results.add(new Result(id, false, "이미 출연이 있거나 삭제된 영상"));
            else {
                for (Long artistId : valid) links.add(new Long[]{mediaId, artistId});
                results.add(new Result(id, true, ""));
            }
        }
        if (!links.isEmpty()) {
            jdbc.getJdbcTemplate().batchUpdate("insert into media_artist (media_id, artist_id) values (?, ?)",
                    links, 500, (ps, link) -> {
                        ps.setLong(1, link[0]);
                        ps.setLong(2, link[1]);
                    });
            cache.evictAfterCommit();
        }
        return results;
    }
}
