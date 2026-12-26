package com.example.triplesweb.media;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.util.MediaOrdering;
import com.example.triplesweb.util.MemberPortraitOptions;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/** 출연 추천을 계산한다. 저장 여부는 호출자가 결정한다. */
public final class MediaCastDetector {
    private static final String GROUP_NAME = "(?:triple\\s*s|트리플\\s*에스)";
    private static final Pattern GROUP = Pattern.compile("(?<![a-z가-힣])" + GROUP_NAME + "(?![a-z])");
    private static final Pattern GROUP_PREFIX = Pattern.compile("^" + GROUP_NAME + "_*");
    private static final Pattern GROUP_FANCAM = Pattern.compile("(?<![\\p{L}\\p{N}])단체(?:\\s*직캠|(?![\\p{L}\\p{N}]))");
    private static final Pattern TAG = Pattern.compile("#([\\p{L}\\p{M}\\p{N}_+!%&-]+)");
    private static final Pattern AUTO_GROUP_FORMAT = Pattern.compile(
            "(?<![a-z])m/?v(?![a-z])|뮤직비디오|뮤비|teaser|티저"
                    + "|performance|퍼포먼스|안무|choreo|dance\\s*practice|official\\s*dance"
                    + "|음악방송|음방|인기가요|뮤직뱅크|음악중심|엠카(?:운트다운)?|쇼!?\\s*챔피언|쇼챔|더쇼"
                    + "|inkigayo|music\\s*bank|music\\s*core|m\\s*countdown|show\\s*champ(?:ion)?|the\\s*show"
                    + "|(?:kbs|mbc|sbs|mnet)\\s*\\d{6}\\s*방송"
                    + "|풀캠|full\\s*cam|단체\\s*직캠");
    private static final Pattern SUGGEST_GROUP_FORMAT = Pattern.compile(
            "시상식|축하\\s*무대|awards?|어워즈|(?<![a-z])aaa\\s*20\\d{2}(?!\\d)|가요대전|가요대축제|가요대제전"
                    + "|festival|페스티벌|(?<![a-z])(?:mma|kgma|hma|sda|tma|mama|kcon|festa)(?![a-z])|골든디스크"
                    + "|응원법|\\bcheer(?:ing)?\\b|콘서트|concert|world\\s*tour|showcase|쇼케이스"
                    + "|수상|encore|앵콜|커버|\\bcover\\b|비하인드|behind|making|메이킹|reaction|리액션"
                    + "|배지\\s*전쟁|badge\\s*war|(?:예능|episode|\\bep\\.?)[ .]*\\d");
    private static final Pattern STAGE_GROUP_FORMAT = Pattern.compile("\\bstage\\b|무대");
    private static final Pattern PROMOTION = Pattern.compile(
            "https?://|www\\.|pre.save|stream|subscribe|follow|out now|\\bkst\\b|copyright|"
                    + "credit|director|producer|choreographer|edited by|lyrics by|촬영|편집|발매|예약|구독|공식\\s*sns|^\\s*[-•]");
    private static final Pattern UNIT_CLUE = Pattern.compile("@%|∞!|(?<![a-z])msnz(?![a-z])");
    private static final Set<String> AMBIGUOUS_UNITS = Set.of("sun", "moon", "zenith", "neptune", "glow",
            "aria", "aura", "nxt", "aaa", "vv", "alphie", "evolution", "evol", "kre", "hatch!");
    private static final Set<String> EXCLUDED_CHEMISTRY = Set.of(
            "레전드", "프로즌", "legend", "frozen", "막내즈", "맏막즈", "보컬즈");
    private static final Map<String, String> KOREAN_UNITS = Map.ofEntries(
            Map.entry("aura", "아우라"), Map.entry("lovelution", "러블루션"), Map.entry("evolution", "에볼루션"),
            Map.entry("visionary vision", "비저너리 비전"), Map.entry("aria", "아리아"), Map.entry("glow", "글로우"),
            Map.entry("msnz moon", "문"), Map.entry("hatch!", "해치"));
    private static final Map<String, String> ENGLISH_SURNAMES = Map.ofEntries(
            Map.entry("윤서연", "yoon"), Map.entry("정혜린", "jeong|jung"), Map.entry("이지우", "lee"),
            Map.entry("김채연", "kim"), Map.entry("김유연", "kim"), Map.entry("김수민", "kim"),
            Map.entry("김나경", "kim"), Map.entry("공유빈", "gong"), Map.entry("서다현", "seo"),
            Map.entry("곽연지", "kwak"), Map.entry("박소현", "park"), Map.entry("신위", "zhou|chou"),
            Map.entry("정하연", "jeong|jung"), Map.entry("박시온", "park"), Map.entry("김채원", "kim"));
    private static final Pattern HOMONYMS = Pattern.compile(
            "(?<![가-힣])(?:이채연|이나경|이서연|전지우|이수민)(?![가-힣])"
                    + "|(?<![a-z])lee[ _-]*(?:chaeyeon|nakyoung|nagyung)(?![a-z])");
    private static final String HONORIFIC = "(?:이|님|양|씨|아|야|짱|쌤)";
    private static final String POSTPOSITION = "(?:이세요|입니다|이에요|예요|이었어|로부터|부터|까지|처럼|보다"
            + "|이랑|이가|이는|이의|이를|이와|이도|이한테|이에게|이네|이야|님과|님이|님은|씨의|씨가|씨는"
            + "|에게|한테|하고|이|가|은|는|을|를|의|와|과|랑|도|만|네|로|에)";
    private static final String PARTICLES = "(?:" + HONORIFIC + "{0,2}" + POSTPOSITION + "?|" + HONORIFIC + "{1,2})";
    private static final String SUGGEST_GROUP_REASON = "단체 콘텐츠로 보임 · 일부만 나올 수 있어요";

    public enum CastScope { SOLO, GROUP, UNKNOWN }

    public record Group(String label, List<String> aliases, List<String> members, boolean unit, LocalDate formedOn) {}
    public record Result(List<String> names, List<String> reasons, String confidence, boolean autoSave,
                         CastScope scope) {
        public static final Result EMPTY = new Result(List.of(), List.of(), "", false, CastScope.UNKNOWN);

        public Result(List<String> names, List<String> reasons, String confidence, boolean autoSave) {
            this(names, reasons, confidence, autoSave, scopeFor(names));
        }

        public int placementCastSize() {
            return switch (scope) {
                case SOLO -> 1;
                case GROUP -> 2;
                case UNKNOWN -> 0;
            };
        }

        private static CastScope scopeFor(List<String> names) {
            if (names == null || names.isEmpty()) return CastScope.UNKNOWN;
            return names.size() == 1 ? CastScope.SOLO : CastScope.GROUP;
        }
    }

    private record AliasPattern(String[] needles, Pattern pattern) {
        boolean maybePresent(String text) {
            for (String needle : needles) {
                if (text.indexOf(needle) < 0) return false;
            }
            return true;
        }

        boolean matches(String text) {
            return maybePresent(text) && pattern.matcher(text).find();
        }
    }

    private record Name(String label, LocalDate reveal, List<AliasPattern> full, List<AliasPattern> shortNames) {}
    private record GroupAlias(String[] needles, String korean, Pattern strong, Pattern weak, boolean visualCue) {
        boolean maybePresent(String text) {
            if (korean != null && text.indexOf(korean) >= 0) return true;
            for (String needle : needles) {
                if (text.indexOf(needle) < 0) return false;
            }
            return true;
        }
    }
    private record PreparedGroup(Group group, List<GroupAlias> aliases, Set<String> memberSet, boolean msnzRoot) {}

    private final List<Name> names;
    private final List<PreparedGroup> units;
    private final List<PreparedGroup> chemistries;

    public MediaCastDetector(List<Artist> roster, List<Group> groups) {
        names = roster.stream().filter(artist -> MemberPortraitOptions.memberIndex(artist.getName()) < 24)
                .sorted(Comparator.comparingInt(artist -> MemberPortraitOptions.memberIndex(artist.getName())))
                .map(artist -> prepareName(artist, roster)).toList();
        List<PreparedGroup> prepared = groups.stream().filter(group -> !group.members().isEmpty())
                .map(group -> new PreparedGroup(group, group.aliases().stream()
                        .flatMap(alias -> Arrays.stream(normalize(alias).split("\\\\n|\\R")))
                        .map(String::strip).distinct().filter(MediaCastDetector::usableGroupAlias)
                        .map(alias -> groupAlias(alias, group.unit())).toList(),
                        Set.copyOf(group.members()),
                        group.unit() && normalize(group.label()).equals("msnz")))
                .filter(group -> !group.aliases().isEmpty())
                .toList();
        units = prepared.stream().filter(group -> group.group().unit()).toList();
        chemistries = prepared.stream().filter(group -> !group.group().unit()).toList();
    }

    public Result detect(String title, String description, String channel, boolean official, boolean shorts,
                         LocalDate published) {
        String heading = normalize(title);
        boolean officialSource = official || channel == null || channel.isBlank();
        List<String> owners = owners(channel);
        boolean titleGroup = hasGroupMention(heading);
        String body = null;
        boolean groupContext = officialSource || !owners.isEmpty() || titleGroup;
        if (!groupContext && description != null && !description.isEmpty()) {
            body = normalize(description);
            groupContext = hasGroupMention(body);
        }
        String namedTitle = heading.indexOf('#') < 0 ? heading
                : TAG.matcher(heading).replaceAll(match ->
                        Matcher.quoteReplacement(" " + tagText(match.group(1)) + " "));
        Set<String> named = named(namedTitle, groupContext);

        // 제목에 멤버 이름이 있으면 케미·별명은 더하지 않는다. 공식(및 채널 정보 없는 구 영상)은 설명 태그로 넓히지 않는다.
        if (!named.isEmpty()) {
            String reason = "제목에 \"" + String.join(", ", named.stream()
                    .map(MemberPortraitOptions::shortMemberName).toList()) + "\"";
            if (!officialSource && description != null && description.indexOf('#') >= 0) {
                if (body == null) body = normalize(description);
                Set<String> tags = descriptionTagNames(body, groupContext);
                Set<String> revealed = revealedAt(published);
                if (isCastTags(tags, revealed) && tags.containsAll(named) && tags.size() > named.size()) {
                    return result(tags, reason + " · 설명 해시태그", "high", true);
                }
            }
            return result(named, reason, "high", true);
        }

        if (body == null) body = normalize(description);
        Set<String> revealed = revealedAt(published);
        Set<String> tags = body.indexOf('#') < 0 ? Set.of() : descriptionTagNames(body, groupContext);
        boolean rosterTags = isRosterTags(tags, revealed);
        boolean castTags = isCastTags(tags, revealed);

        // 제목에 이름이 없을 때만 케미·별명을 본다. 두 명 케미는 중간(자동 저장), 세 명 이상 별명은 낮음(제안만).
        List<Group> chemistry = matchingGroups(chemistries, namedTitle, published, false);
        List<Group> pairChemistry = chemistry.stream().filter(group -> group.members().size() == 2).toList();
        if (!pairChemistry.isEmpty()) {
            return groupResult(pairChemistry, "제목의 케미 ", "medium", true);
        }
        if (castTags) return result(tags, "설명 해시태그", "medium", true);
        if (!owners.isEmpty()) return result(owners, "지정 채널", "medium", true);

        List<Group> matchedUnits = matchingGroups(units, heading, published, false);
        if (!matchedUnits.isEmpty()) {
            boolean msnzOnly = matchedUnits.stream().allMatch(group -> normalize(group.label()).equals("msnz"));
            if (msnzOnly) {
                return result(matchedUnits.stream().flatMap(group -> group.members().stream()).toList(),
                        "제목의 유닛 msnz · 일부 유닛일 수 있어요", "low", false);
            }
            return groupResult(matchedUnits, "제목의 유닛 ", "medium", true);
        }

        List<Group> groupNicknames = chemistry.stream().filter(group -> group.members().size() >= 3).toList();
        if (!groupNicknames.isEmpty()) {
            return groupResult(groupNicknames, "제목의 별명 ", "low", false);
        }

        List<Group> weakUnits = matchingGroups(units, heading, published, true);
        if (!weakUnits.isEmpty()) return groupResult(weakUnits, "제목의 유닛 단서 ", "low", false);

        String proseTitle = heading.indexOf('#') < 0 ? heading : TAG.matcher(heading).replaceAll(" ");
        boolean unitClue = hasUnitClue(heading);
        if (!shorts && !revealed.isEmpty() && (tags.isEmpty() || rosterTags) && !unitClue
                && !proseTitle.contains("개인") && hasGroupMention(proseTitle)
                && !MediaHashtags.looksFanMade(title, description)) {
            boolean fullRosterTag = rosterTags && !revealed.isEmpty()
                    && tags.stream().filter(revealed::contains).count() * 10L >= revealed.size() * 9L;
            if (SUGGEST_GROUP_FORMAT.matcher(proseTitle).find()) {
                return result(revealed, SUGGEST_GROUP_REASON, "low", false);
            }
            if (AUTO_GROUP_FORMAT.matcher(proseTitle).find()) {
                if (tags.isEmpty()) {
                    return result(revealed, "단체 콘텐츠 · 공개일 기준", "low", true);
                }
                if (fullRosterTag) {
                    return result(revealed, "단체 콘텐츠 · 명단 해시태그", "low", true);
                }
                return result(revealed, SUGGEST_GROUP_REASON, "low", false);
            }
            if (STAGE_GROUP_FORMAT.matcher(proseTitle).find()) {
                return result(revealed, SUGGEST_GROUP_REASON, "low", false);
            }
        }

        if (!tags.isEmpty() && !rosterTags) {
            return emptyWithScope(heading, body, titleGroup, unitClue);
        }
        Set<String> proseNames = proseNames(body, groupContext);
        if (!proseNames.isEmpty() && proseNames.size() <= 3) {
            return result(proseNames, "설명 본문의 이름", "low", false);
        }
        return emptyWithScope(heading, body, titleGroup, unitClue);
    }

    private Result emptyWithScope(String heading, String body, boolean titleGroup, boolean unitClue) {
        if (titleGroup || unitClue || hasGroupMention(body)
                || GROUP_FANCAM.matcher(heading).find() || GROUP_FANCAM.matcher(body).find()) {
            return new Result(List.of(), List.of(), "", false, CastScope.GROUP);
        }
        return Result.EMPTY;
    }

    private Set<String> revealedAt(LocalDate published) {
        if (published == null) return Set.of();
        Set<String> revealed = new LinkedHashSet<>();
        for (Name name : names) {
            if (name.reveal() != null && !name.reveal().isAfter(published)) revealed.add(name.label());
        }
        return revealed;
    }

    private Set<String> descriptionTagNames(String body, boolean groupContext) {
        StringBuilder joined = new StringBuilder();
        int start = 0;
        int length = body.length();
        while (start < length) {
            int end = body.indexOf('\n', start);
            if (end < 0) end = length;
            String line = body.substring(start, end);
            start = end + 1;
            if (line.indexOf('#') < 0 || PROMOTION.matcher(line).find()) continue;
            Matcher matcher = TAG.matcher(line);
            while (matcher.find()) {
                if (!joined.isEmpty()) joined.append(" | ");
                joined.append(tagText(matcher.group(1)));
            }
        }
        return joined.isEmpty() ? Set.of() : named(joined.toString(), groupContext);
    }

    private Set<String> proseNames(String body, boolean groupContext) {
        if (body.isEmpty()) return Set.of();
        Set<String> found = new LinkedHashSet<>();
        int start = 0;
        int length = body.length();
        while (start < length) {
            int end = body.indexOf('\n', start);
            if (end < 0) end = length;
            String line = body.substring(start, end);
            start = end + 1;
            if (line.isBlank() || line.indexOf('#') >= 0 || !hasAnyCandidate(line, groupContext)
                    || PROMOTION.matcher(line).find()) continue;
            Set<String> mentioned = named(line, groupContext);
            if (mentioned.size() <= 3) {
                found.addAll(mentioned);
                if (found.size() > 3) return Set.of();
            }
        }
        return found;
    }

    private boolean isRosterTags(Set<String> tags, Set<String> revealed) {
        return tags.size() >= 6 || (!revealed.isEmpty() && tags.equals(revealed));
    }

    private boolean isCastTags(Set<String> tags, Set<String> revealed) {
        if (tags.isEmpty() || tags.size() > 5 || (!revealed.isEmpty() && tags.equals(revealed))) return false;
        for (PreparedGroup unit : units) {
            if (unit.memberSet().equals(tags)) return false;
        }
        return true;
    }

    private boolean hasUnitClue(String heading) {
        if (UNIT_CLUE.matcher(heading).find()) return true;
        for (PreparedGroup unit : units) {
            for (GroupAlias alias : unit.aliases()) {
                if (alias.maybePresent(heading) && alias.weak().matcher(heading).find()) return true;
            }
        }
        return false;
    }

    private static boolean hasGroupMention(String text) {
        if (text == null || text.isEmpty()) return false;
        if (text.indexOf("triple") < 0 && text.indexOf("트리플") < 0) return false;
        return GROUP.matcher(text).find();
    }

    private Result groupResult(List<Group> hits, String reason, String confidence, boolean autoSave) {
        return result(hits.stream().flatMap(group -> group.members().stream()).toList(),
                reason + hits.stream().map(Group::label).collect(Collectors.joining(", ")), confidence, autoSave);
    }

    private Result result(Collection<String> candidates, String reason, String confidence, boolean autoSave) {
        List<String> found = names.stream().map(Name::label).filter(candidates::contains).distinct().toList();
        return found.isEmpty() ? Result.EMPTY : new Result(found, List.of(reason), confidence, autoSave);
    }

    private List<Group> matchingGroups(List<PreparedGroup> pool, String title, LocalDate published, boolean weak) {
        if (weak && title.indexOf('☀') < 0) return List.of();
        List<Group> hits = null;
        boolean hasMsnzSub = false;
        for (PreparedGroup group : pool) {
            LocalDate formed = group.group().formedOn();
            if (published != null && formed != null && published.isBefore(formed)) continue;
            boolean matched = false;
            for (GroupAlias alias : group.aliases()) {
                if (weak) {
                    if (alias.visualCue() && alias.maybePresent(title) && alias.weak().matcher(title).find()) {
                        matched = true;
                        break;
                    }
                } else if (alias.maybePresent(title) && alias.strong().matcher(title).find()) {
                    matched = true;
                    break;
                }
            }
            if (!matched) continue;
            if (hits == null) hits = new java.util.ArrayList<>(2);
            hits.add(group.group());
            if (group.group().unit() && normalize(group.group().label()).startsWith("msnz ")) hasMsnzSub = true;
        }
        if (hits == null) return List.of();
        if (hasMsnzSub) {
            return hits.stream().filter(group -> !normalize(group.label()).equals("msnz")).toList();
        }
        return hits;
    }

    private Set<String> named(String text, boolean groupContext) {
        if (text == null || text.isBlank() || !hasAnyCandidate(text, groupContext)) return Set.of();
        // 다른 팀 이름의 바로 뒤에 붙은 동명이인은 출연 근거에서 제외한다.
        String cleaned = (text.indexOf(' ') >= 0 || text.indexOf('_') >= 0 || text.indexOf('\t') >= 0)
                ? OtherIdolNames.withoutAssociatedMember(text) : text;
        String candidate = (cleaned.indexOf('이') >= 0 || cleaned.indexOf('전') >= 0 || cleaned.indexOf("lee") >= 0)
                ? HOMONYMS.matcher(cleaned).replaceAll(" ") : cleaned;
        Set<String> found = new LinkedHashSet<>();
        for (Name name : names) {
            if (matches(name.full(), candidate) || (groupContext && matches(name.shortNames(), candidate))) {
                found.add(name.label());
            }
        }
        return found;
    }

    private boolean hasAnyCandidate(String text, boolean groupContext) {
        for (Name name : names) {
            if (maybeMatches(name.full(), text) || (groupContext && maybeMatches(name.shortNames(), text))) return true;
        }
        return false;
    }

    private static boolean maybeMatches(List<AliasPattern> aliases, String text) {
        for (AliasPattern alias : aliases) {
            if (alias.maybePresent(text)) return true;
        }
        return false;
    }

    private static boolean matches(List<AliasPattern> aliases, String text) {
        for (AliasPattern alias : aliases) {
            if (alias.matches(text)) return true;
        }
        return false;
    }

    private static Name prepareName(Artist artist, List<Artist> roster) {
        String label = artist.getName();
        Set<String> aliases = new LinkedHashSet<>(MemberPortraitOptions.memberAliases(label));
        aliases.addAll(List.of(normalize(label), normalize(artist.getEngName())));
        aliases.addAll(Arrays.asList(normalize(artist.getRealName()).split("\\s*[,/·|]\\s*")));
        if ("신위".equals(label)) aliases.add("여신위");
        aliases.removeIf(alias -> alias.isBlank() || alias.matches("s\\d+"));
        List<AliasPattern> full = aliases.stream().filter(alias -> !shortHangul(alias))
                .map(alias -> namePattern(alias, label)).toList();
        List<AliasPattern> shortNames = aliases.stream().filter(MediaCastDetector::shortHangul)
                .map(alias -> namePattern(alias, label)).toList();
        LocalDate reveal = MediaOrdering.parseDate(artist.getRevealDate());
        if (reveal == null || reveal.getYear() < 2022) {
            int next = MemberPortraitOptions.memberIndex(label) + 1;
            reveal = roster.stream().filter(other -> MemberPortraitOptions.memberIndex(other.getName()) == next)
                    .map(other -> MediaOrdering.parseDate(other.getRevealDate()))
                    .filter(date -> date != null && date.getYear() >= 2022).findFirst().orElse(null);
        }
        return new Name(label, reveal, full, shortNames);
    }

    private static boolean shortHangul(String alias) {
        return alias.matches("[가-힣]{1,2}");
    }

    private static AliasPattern namePattern(String alias, String label) {
        if (alias.matches("[a-z ]+")) {
            String[] parts = alias.split("\\s+");
            String name = alias.replace(" ", "[ _-]*");
            String surname = ENGLISH_SURNAMES.get(label);
            if (surname != null) name = "(?:(?:" + surname + ")[ _-]*)?" + name;
            return new AliasPattern(parts, Pattern.compile("(?<![a-z0-9])" + name + "(?![a-z0-9])"));
        }
        String disambiguation = switch (alias) {
            case "지연" -> "(?!\\s*(?:되|돼|됐|된|될|안내|공지|방송|입장|시간|출발|도착|발생|송출)|으로)";
            case "유연" -> "(?!하고|한(?!테)|하게|해|함|성|하|히)";
            case "지우" -> "(?!는\\s*(?:법|방법|중|거|것|데|꿀팁|팁)|고|개|기|다|면|자|려)";
            default -> "";
        };
        return new AliasPattern(new String[]{alias},
                Pattern.compile("(?<![가-힣])" + Pattern.quote(alias) + disambiguation + PARTICLES + "(?![가-힣])"));
    }

    private static boolean usableGroupAlias(String alias) {
        return alias.length() >= 2 && alias.matches(".*[a-z가-힣].*") && !EXCLUDED_CHEMISTRY.contains(alias)
                && !GROUP.matcher(alias).matches();
    }

    private static GroupAlias groupAlias(String alias, boolean unit) {
        String literal = Pattern.quote(alias).replace(" ", "\\E[ _]*\\Q");
        String end = "(?![a-z0-9가-힣])";
        String standalone = "(?<![a-z0-9가-힣])" + literal + "(?:의|이|은|와|과|랑)?" + end;
        String preceded = "(?:" + GROUP_NAME + "(?:\\s*\\(" + GROUP_NAME + "\\))?|msnz)[\\s_]+" + literal + end;
        boolean ambiguous = unit && AMBIGUOUS_UNITS.contains(alias);
        // 두 하위 유닛을 나열하면 앞 유닛의 표기를 뒤 유닛에도 적용한다.
        String linked = "(?:" + GROUP_NAME + "|msnz)[\\s_]+(?:sun|moon|neptune|zenith)\\s*(?:&|\\+|\\||,|/)\\s*"
                + literal + end;
        String pair = "(?<![a-z0-9])(?:sun|moon|neptune|zenith)\\s*(?:&|\\+|\\||,|/)\\s*" + literal + end
                + "|" + standalone + "\\s*(?:&|\\+|\\||,|/)\\s*(?:sun|moon|neptune|zenith)" + end;
        String korean = KOREAN_UNITS.get(alias);
        String strong = ambiguous ? preceded : standalone;
        if (Set.of("sun", "moon", "neptune", "zenith").contains(alias)) strong += "|" + linked + "|" + pair;
        if (alias.equals("evolution")) {
            String separator = "\\s*(?:&|\\+|\\||,|/)\\s*";
            strong += "|(?<![a-z0-9])lovelution" + separator + standalone
                    + "|" + standalone + separator + "lovelution" + end;
        }
        if (korean != null) strong += "|" + GROUP_NAME + "[\\s_]+" + korean + "(?:의|이|은)?" + end;
        String[] needles = Arrays.stream(alias.split("\\s+")).filter(part -> !part.isEmpty()).toArray(String[]::new);
        return new GroupAlias(needles, korean, Pattern.compile(strong), Pattern.compile(standalone), alias.equals("sun"));
    }

    private static String tagText(String tag) {
        return GROUP_PREFIX.matcher(tag).replaceFirst("").replace('_', ' ');
    }

    private static List<String> owners(String channel) {
        if (MediaSubsection.NASEOJIYU_CHANNEL.equals(channel)) return List.of("김나경", "윤서연", "이지우", "공유빈");
        if (!MediaSubsection.isMemberChannel(channel)) return List.of();
        return List.of("chaeyeon".equals(MediaSubsection.memberKey(channel)) ? "김채연" : "정하연");
    }

    private static String normalize(String text) {
        if (text == null || text.isEmpty()) return "";
        String nfkc = Normalizer.isNormalized(text, Normalizer.Form.NFKC) ? text
                : Normalizer.normalize(text, Normalizer.Form.NFKC);
        return nfkc.toLowerCase(Locale.ROOT);
    }
}
