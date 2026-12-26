package com.example.triplesweb.util;

import com.example.triplesweb.entity.Artist;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 멤버 초상화 피커(아티스트 탭 스타일)용 옵션 맵을 만든다.
 */
public final class MemberPortraitOptions {

    private static final List<String> ENGLISH_ORDER = List.of(
            "seoyeon", "hyerin", "jiwoo", "chaeyeon", "yooyeon", "soomin",
            "nakyoung", "yubin", "kaede", "dahyun", "kotone", "yeonji",
            "nien", "sohyun", "xinyu", "mayu", "lynn", "joobin",
            "hayeon", "shion", "chaewon", "sullin", "seoah", "jiyeon"
    );
    private static final List<String> KOREAN_ORDER = List.of(
            "윤서연", "정혜린", "이지우", "김채연", "김유연", "김수민",
            "김나경", "공유빈", "카에데", "서다현", "코토네", "곽연지",
            "니엔", "박소현", "신위", "마유", "린", "주빈",
            "정하연", "박시온", "김채원", "설린", "서아", "지연"
    );

    public static List<String> koreanOrder() {
        return KOREAN_ORDER;
    }

    /** byteS 파일 번호. 영문 식별자가 S1~S24 순서와 같을 때만 1~24를 반환한다. */
    public static int biteImageNumber(String engName) {
        int index = ENGLISH_ORDER.indexOf(normalize(engName));
        return index < 0 ? 0 : index + 1;
    }
    private static final List<String> SHORT_KOREAN_ORDER = List.of(
            "서연", "혜린", "지우", "채연", "유연", "수민", "나경", "유빈",
            "카에데", "다현", "코토네", "연지", "니엔", "소현", "신위", "마유",
            "린", "주빈", "하연", "시온", "채원", "설린", "서아", "지연");

    public static Set<String> stageNames() {
        Set<String> names = new LinkedHashSet<>(KOREAN_ORDER);
        names.addAll(SHORT_KOREAN_ORDER);
        names.addAll(ENGLISH_ORDER);
        return names;
    }
    private static final int MEMBER_COUNT = KOREAN_ORDER.size();
    private static final String OBJEKT_MEMBER_MARK_MASK = "/images/objekt-member-logos/clef.png";
    private static final Pattern NON_MEMBER_CHARS = Pattern.compile("[^a-z0-9가-힣]");
    private static final Pattern UNIT_CHAIN = Pattern.compile("s\\d{1,2}(?:xs\\d{1,2})+");
    private static final Pattern UNIT_NUMBER = Pattern.compile("s\\d{1,2}");
    private static final Pattern CSS_HEX_COLOR = Pattern.compile("#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})");
    private static final String DEFAULT_ARTIST_COLOR = "#00f5d4";
    private static final Map<String, Integer> MEMBER_INDEX = buildMemberIndex();
    private static final Set<String> OBJEKT_MEMBER_NUMBER_QUERIES = java.util.stream.IntStream
            .range(0, MEMBER_COUNT).boxed()
            .flatMap(index -> numberSearchAliases(index).stream())
            .collect(java.util.stream.Collectors.toUnmodifiableSet());

    /** Exact solo identity only: S1 X S9 is an extra entry, not S1. */
    public static int memberIndex(String value) {
        Integer found = MEMBER_INDEX.get(normalize(value));
        return found != null ? found : 24;
    }

    /** S1~S24가 빠짐없이 들어 있으면 24명 전원이다. */
    public static boolean coversFullLineup(Collection<String> names) {
        if (names == null || names.isEmpty()) return false;
        boolean[] seen = new boolean[MEMBER_COUNT];
        int count = 0;
        for (String name : names) {
            int index = memberIndex(name);
            if (index >= MEMBER_COUNT || seen[index]) continue;
            seen[index] = true;
            count++;
        }
        return count == MEMBER_COUNT;
    }

    /** 솔로는 그 멤버, 유닛은 가장 앞 멤버(S1이 S24보다 앞). 기타는 24. */
    public static int earliestMemberIndex(String value) {
        int solo = memberIndex(value);
        if (solo < 24) return solo;
        int earliest = 24;
        for (String token : tokens(value)) {
            int index = memberIndex(token);
            if (index < earliest) earliest = index;
        }
        String compact = normalize(value);
        if (UNIT_CHAIN.matcher(compact).matches()) {
            Matcher matcher = UNIT_NUMBER.matcher(compact);
            while (matcher.find()) {
                int index = memberIndex(matcher.group());
                if (index < earliest) earliest = index;
            }
        }
        return earliest;
    }

    public static int distinctMemberCount(String title) {
        if (title == null || title.isBlank()) return 0;
        String folded = title.toLowerCase(Locale.ROOT);
        boolean[] seen = new boolean[MEMBER_COUNT];
        int count = 0;
        for (int i = 0; i < MEMBER_COUNT; i++) {
            if (seen[i] || !titleHasMember(folded, i)) continue;
            seen[i] = true;
            count++;
        }
        return count;
    }

    private static boolean titleHasMember(String folded, int index) {
        String full = KOREAN_ORDER.get(index).toLowerCase(Locale.ROOT);
        String stage = SHORT_KOREAN_ORDER.get(index).toLowerCase(Locale.ROOT);
        String english = ENGLISH_ORDER.get(index);
        if (bounded(folded, full) || bounded(folded, stage) || bounded(folded, english)) return true;
        String styled = TripleSMembers.NAME_EN_BY_KO.get(KOREAN_ORDER.get(index));
        return styled != null && bounded(folded, styled.toLowerCase(Locale.ROOT));
    }

    private static boolean bounded(String text, String alias) {
        if (alias == null || alias.isEmpty()) return false;
        int from = 0;
        while (from <= text.length() - alias.length()) {
            int at = text.indexOf(alias, from);
            if (at < 0) return false;
            boolean before = at == 0 || !isNameChar(text.charAt(at - 1));
            int end = at + alias.length();
            boolean after = end >= text.length() || !isNameChar(text.charAt(end));
            if (before && after) return true;
            from = at + 1;
        }
        return false;
    }

    private static boolean isNameChar(char value) {
        return Character.isLetterOrDigit(value) || (value >= '가' && value <= '힣');
    }

    public static String memberName(String value) {
        int index = memberIndex(value);
        return index < 24 ? KOREAN_ORDER.get(index) : value == null ? "" : value.trim();
    }

    /** 솔로는 한글 이름, 유닛은 구성 멤버 한글 이름을 구분해 보여 준다. */
    public static String displayMember(String value) {
        if (value == null || value.isBlank()) return "";
        Set<String> members = objektMembers(value);
        if (members.isEmpty()) return value.trim();
        if (members.size() == 1) return members.iterator().next();
        return String.join(" × ", members);
    }

    public static boolean sameMember(String first, String second) {
        return memberName(first).equalsIgnoreCase(memberName(second));
    }

    /** Solo names and numbered unit combinations, without matching S1 inside S10. */
    public static Set<String> objektMembers(String value) {
        Set<String> members = new LinkedHashSet<>();
        int solo = memberIndex(value);
        if (solo < 24) return Set.of(KOREAN_ORDER.get(solo));
        String compact = normalize(value);
        if (UNIT_CHAIN.matcher(compact).matches()) {
            Matcher matcher = UNIT_NUMBER.matcher(compact);
            while (matcher.find()) {
                int index = memberIndex(matcher.group());
                if (index < 24) members.add(KOREAN_ORDER.get(index));
            }
            return members;
        }
        for (String token : tokens(value)) {
            int index = memberIndex(token);
            if (index < 24) members.add(KOREAN_ORDER.get(index));
        }
        return members;
    }

    private MemberPortraitOptions() {
    }

    /**
     * 멤버 이름의 S1~S24 순서로 피커 옵션을 만든다.
     * value는 한글 이름(케미 등), label은 표시명.
     */
    public static List<Map<String, Object>> fromArtists(List<Artist> artists, boolean englishLabels) {
        List<Artist> ordered = artists.stream()
                .sorted(Comparator.comparingInt((Artist artist) -> Math.min(memberIndex(artist.getEngName()), memberIndex(artist.getName())))
                        .thenComparing(Artist::getName, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER))
                        .thenComparing(Artist::getArtistId, Comparator.nullsLast(Long::compareTo)))
                .toList();
        List<Map<String, Object>> out = new ArrayList<>(ordered.size());
        int frame = 1;
        for (Artist artist : ordered) {
            if (artist == null || artist.getName() == null || artist.getName().isBlank()) continue;
            if (!hasProfileImage(artist)) continue;
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("value", artist.getName());
            row.put("label", englishLabels && artist.getEngName() != null && !artist.getEngName().isBlank()
                    ? artist.getEngName()
                    : artist.getName());
            row.put("image", artist.getDisplayProfileImage());
            row.put("color", artist.getColor() != null && !artist.getColor().isBlank()
                    ? artist.getColor()
                    : "#00f5d4");
            int index = memberIndex(artist.getEngName());
            if (index == 24) index = memberIndex(artist.getName());
            row.put("frame", index < 24 ? index + 1 : Math.min(frame, 24));
            row.put("artistId", artist.getArtistId());
            out.add(row);
            frame++;
        }
        return out;
    }

    /**
     * 아카이브 멤버 칩용 상징로고. S1=윤서연 … S24=지연.
     * 유닛·미매칭은 빈 문자열이라 초상화나 이니셜을 쓴다.
     */
    public static String archiveSymbolLogo(String name) {
        int index = memberIndex(name);
        if (index >= MEMBER_COUNT) return "";
        return "/images/archive/member-logos/" + (index + 1) + ".png";
    }

    /** 원본 멤버 문자열에서 S1~S24 솔로 한글 이름만 뽑아 정렬한다. 유닛·기타는 제외. */
    public static List<String> soloMemberNames(Collection<String> rawMembers) {
        if (rawMembers == null || rawMembers.isEmpty()) return List.of();
        return ObjektFilterOrder.sortedMembers(rawMembers.stream()
                .flatMap(value -> objektMembers(value).stream())
                .toList());
    }

    /** 멤버 필드가 솔로/유닛이 아닌 기타(zenith 등)인지. */
    public static boolean isOtherMember(String member) {
        return objektMembers(member).isEmpty();
    }

    /**
     * objekt 페이지와 같은 분류: all / members / other.
     * members에서 선택이 있으면 유닛 카드도 포함 멤버 OR 매칭.
     */
    public static boolean matchesMemberGroup(String group, Collection<String> selected, String memberField) {
        Set<String> actual = objektMembers(memberField);
        String normalized = group == null || group.isBlank() ? "all" : group.trim().toLowerCase(Locale.ROOT);
        if ("other".equals(normalized)) return actual.isEmpty();
        if ("members".equals(normalized)) {
            if (actual.isEmpty()) return false;
            if (selected == null || selected.isEmpty()) return true;
            Set<String> wanted = selected.stream().map(MemberPortraitOptions::memberName)
                    .filter(name -> !name.isBlank()).collect(java.util.stream.Collectors.toSet());
            return actual.stream().anyMatch(wanted::contains);
        }
        return true;
    }

    /**
     * 오브젝트 API 멤버 값(영/한 혼재)에 Artist 프로필을 매칭한다.
     * value는 원본 옵션 문자열을 유지해 기존 필터 쿼리와 호환된다.
     */
    public static List<Map<String, Object>> forObjektFilter(List<String> memberOptions, List<Artist> artists) {
        List<Map<String, Object>> out = new ArrayList<>();
        if (memberOptions == null) return out;

        for (String option : ObjektFilterOrder.sortedMembers(memberOptions)) {
            if (option == null || option.isBlank()) continue;
            Artist matched = matchArtist(option, artists);
            int index = memberIndex(option);
            int frame = index < 24 ? index + 1 : 0;

            Map<String, Object> row = new LinkedHashMap<>();
            row.put("value", option);
            row.put("label", option);
            row.put("image", matched != null
                    ? matched.getDisplayProfileImage()
                    : ImageUrls.PLACEHOLDER);
            row.put("color", matched != null && matched.getColor() != null && !matched.getColor().isBlank()
                    ? matched.getColor()
                    : "#00f5d4");
            row.put("frame", frame);
            row.put("textOnly", !hasProfileImage(matched));
            row.put("keepOption", true);
            row.put("frameLabel", index < 24 ? memberName(option) : "•");
            out.add(row);
        }
        return out;
    }

    public static Artist findArtist(String memberField, List<Artist> artists) {
        if (memberField == null || memberField.isBlank() || artists == null || artists.isEmpty()) return null;
        Set<String> members = objektMembers(memberField);
        if (!members.isEmpty()) {
            for (String name : members) {
                Artist matched = matchArtist(name, artists);
                if (matched != null) return matched;
            }
        }
        return matchArtist(memberField, artists);
    }

    public static String artistColor(String memberField, List<Artist> artists) {
        Artist artist = findArtist(memberField, artists);
        if (artist != null && artist.getColor() != null && !artist.getColor().isBlank()) return artist.getColor();
        return DEFAULT_ARTIST_COLOR;
    }

    /** 구성 순서대로 Artist 색을 반환한다. 기타 오브젝트는 구성 멤버가 없다. */
    public static List<String> objektMemberColors(String memberField, List<Artist> artists) {
        return objektMembers(memberField).stream()
                .map(name -> cssArtistColor(matchArtist(name, artists)))
                .toList();
    }

    /** 화면과 JSON에 공통 표시 필드를 추가한다. 원본 멤버 필드는 보존한다. */
    public static void addObjektMemberPresentation(Map<String, Object> row, List<Artist> artists) {
        Object raw = row.get("member");
        if (raw == null || raw.toString().isBlank()) raw = row.get("memberName");
        String member = raw == null ? "" : raw.toString();
        List<String> colors = objektMemberColors(member, artists);
        boolean hasMark = !colors.isEmpty();
        String memberColor = hasMark ? colors.get(0) : cssArtistColor(matchArtist(member, artists));
        String fill = "";
        if (hasMark) {
            fill = colors.size() == 1 ? memberColor : "linear-gradient(135deg, " + String.join(", ", colors) + ")";
        }
        row.put("memberDisplay", displayMember(member));
        row.put("memberColors", colors);
        row.put("memberColor", memberColor);
        row.put("memberMarkMask", hasMark ? OBJEKT_MEMBER_MARK_MASK : "");
        row.put("memberMarkFill", fill);
    }

    private static String cssArtistColor(Artist artist) {
        String color = artist == null ? null : artist.getColor();
        return color != null && CSS_HEX_COLOR.matcher(color).matches() ? color : DEFAULT_ARTIST_COLOR;
    }

    private static Artist matchArtist(String option, List<Artist> artists) {
        if (artists == null || artists.isEmpty()) return null;
        String normalized = normalize(option);
        int index = memberIndex(option);
        for (Artist artist : artists) {
            if (artist == null) continue;
            String ko = normalize(artist.getName());
            String en = normalize(artist.getEngName());
            if (!ko.isEmpty() && (normalized.equals(ko) || (index < 24 && memberIndex(ko) == index))) {
                return artist;
            }
            if (!en.isEmpty() && (normalized.equals(en) || (index < 24 && memberIndex(en) == index))) {
                return artist;
            }
        }
        return null;
    }

    /**
     * 선택한 멤버가 오브젝트 문구에 포함되는지 본다.
     * 솔로 카드는 이름(윤서연)이고, 유닛 카드는 {@code S1 X S9}처럼 번호만 적혀 있다.
     * S1은 번호 토큰으로만 맞추고 S10·S11과는 겹치지 않는다.
     */
    public static boolean objektIncludesMember(String objektText, String selectedMember) {
        Set<String> aliases = memberAliases(selectedMember);
        if (aliases.isEmpty() || objektText == null || objektText.isBlank()) return false;
        Set<String> tokens = tokens(objektText);
        for (String alias : aliases) {
            if (tokens.contains(alias)) return true;
        }
        return false;
    }

    public static String shortMemberName(String name) {
        int index = KOREAN_ORDER.indexOf(name);
        return index < 0 ? name : SHORT_KOREAN_ORDER.get(index);
    }

    /** 구성 멤버별 번호, 영문 이름, 한글 전체 이름, 짧은 한글 이름을 검색에 쓴다. */
    public static Set<String> memberSearchTerms(String memberField) {
        Set<String> terms = new LinkedHashSet<>();
        for (String name : objektMembers(memberField)) {
            addMemberSearchTerms(terms, memberIndex(name));
        }
        return terms;
    }

    public static Set<String> objektMemberNumberQueries() {
        return OBJEKT_MEMBER_NUMBER_QUERIES;
    }

    public static List<String> objektMemberNumbers(String memberField) {
        return objektMembers(memberField).stream()
                .flatMap(name -> numberSearchAliases(memberIndex(name)).stream())
                .toList();
    }

    private static List<String> numberSearchAliases(int index) {
        int number = index + 1;
        return number < 10 ? List.of("s" + number, "s0" + number) : List.of("s" + number);
    }

    private static void addMemberSearchTerms(Set<String> terms, int index) {
        terms.add("s" + (index + 1));
        terms.add(ENGLISH_ORDER.get(index));
        terms.add(KOREAN_ORDER.get(index));
        terms.add(SHORT_KOREAN_ORDER.get(index));
    }

    /** 필터·SQL 토큰 매칭용. 한글 풀네임·짧은 이름·영문·S번호. */
    public static Set<String> memberAliases(String selectedMember) {
        Set<String> selectedTokens = tokens(selectedMember);
        int selectedIndex = memberIndex(selectedMember);
        Set<String> aliases = new LinkedHashSet<>();
        for (String token : selectedTokens) {
            if (token.length() >= 2) aliases.add(token);
        }
        for (int i = 0; i < ENGLISH_ORDER.size(); i++) {
            String english = ENGLISH_ORDER.get(i);
            String korean = normalize(KOREAN_ORDER.get(i));
            String number = "s" + (i + 1);
            if (selectedIndex == i || selectedTokens.contains(english) || selectedTokens.contains(korean) || selectedTokens.contains(number)) {
                addMemberSearchTerms(aliases, i);
            }
        }
        aliases.remove("x");
        return aliases;
    }

    static Set<String> tokens(String value) {
        Set<String> out = new LinkedHashSet<>();
        if (value == null || value.isBlank()) return out;
        String lower = value.toLowerCase(Locale.ROOT);
        for (String part : lower.split("[^a-z0-9가-힣]+")) {
            if (!part.isEmpty()) out.add(part);
        }
        return out;
    }

    private static boolean hasProfileImage(Artist artist) {
        if (artist == null) return false;
        String image = artist.getProfileImage();
        if (image == null || image.isBlank()) return false;
        String trimmed = image.trim();
        return !trimmed.equals(ImageUrls.PLACEHOLDER)
                && !trimmed.endsWith("/images/image-upload-pending.png");
    }

    private static Map<String, Integer> buildMemberIndex() {
        Map<String, Integer> index = new HashMap<>();
        for (int i = 0; i < ENGLISH_ORDER.size(); i++) {
            String number = "s" + (i + 1);
            putAlias(index, number, i);
            putAlias(index, "s0" + (i + 1), i);
            for (String alias : List.of(ENGLISH_ORDER.get(i), KOREAN_ORDER.get(i), SHORT_KOREAN_ORDER.get(i))) {
                String normalized = normalize(alias);
                putAlias(index, normalized, i);
                putAlias(index, number + normalized, i);
                putAlias(index, normalized + number, i);
            }
        }
        return Map.copyOf(index);
    }

    private static void putAlias(Map<String, Integer> index, String key, int value) {
        if (key == null || key.isEmpty()) return;
        index.putIfAbsent(key, value);
    }

    private static String normalize(String value) {
        if (value == null || value.isEmpty()) return "";
        return NON_MEMBER_CHARS.matcher(value.toLowerCase(Locale.ROOT)).replaceAll("");
    }
}
