package com.example.triplesweb.media;

import com.example.triplesweb.media.MediaKeywordPlacement.Destination;
import com.example.triplesweb.media.MediaKeywordPlacement.Sub;
import com.example.triplesweb.media.MediaKeywordPlacement.Tab;
import com.example.triplesweb.util.MediaOrdering;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** 통과한 신규 유튜브 영상 전용. 관리자 탭 편집에 따른 재배치는 기존 MediaKeywordPlacement가 담당한다. */
public final class MediaUploadPlacement {
    public record Upload(String title, String description, String channelId, boolean official,
                         boolean shorts, boolean mvPlaylist, int castSize) {}

    private static final Pattern AWARD = Pattern.compile(
            "(?i)awards|(?<![a-z])aaa\\s*20\\d{2}(?!\\d)|어워즈|kgma|페스티벌|festival|가요대축제|가요대제전|festa"
                    + "|(?<![a-z])(?:mma|hma|mama|kcon)(?![a-z])|골든디스크");
    private static final Pattern SEASON = Pattern.compile("(?i)(?:season|시즌)\\s*([34])(?!\\d)");
    private static final Pattern BADGE_SEASON = Pattern.compile("(?i)(?:시즌|season)\\s*([1-9]\\d?)(?!\\d)");
    private static final Pattern BADGE_NUMBER = Pattern.compile("배지\\s*전쟁\\s*([1-9]\\d?)(?!\\d|\\s*[화회])");
    private static final Pattern OBJEKT = Pattern.compile(
            "(?i)(?:[.:;]\\s*objekt\\s*$|(?:objekt|오브젝트)\\s*(?:촬영|화보|현장|shoot|photoshoot|making))");
    private static final Pattern MV_TOKEN = Pattern.compile("(?i)(?<![A-Za-z])m\\s*/?\\s*v(?![A-Za-z])");
    private static final Pattern IN_CITY = Pattern.compile("\\bin\\s+[A-Z][A-Za-z.'-]+(?:\\s+[A-Z][A-Za-z.']+)?");
    private static final Pattern CITY = Pattern.compile(
            "(?i)(?<![A-Za-z])(?:seoul|tokyo|bangkok|paris|dallas|taipei|osaka|london|manila|jakarta|"
                    + "singapore|hong\\s*kong|sydney|chicago|berlin|new\\s*york|los\\s*angeles|la)(?![A-Za-z])"
                    + "|서울|부산|도쿄(?!즈)|오사카|방콕|파리|타이베이|뉴욕|댈러스|런던|마닐라|자카르타|싱가포르|홍콩");
    private static final Pattern TOUR = Pattern.compile("(?i)월드\\s*투어|world\\s*tour|(?<![A-Za-z])tour(?![A-Za-z])");
    private static final Pattern FAN_EVENT = Pattern.compile("(?i)팬\\s*사인회|팬\\s*미팅|fan\\s*meeting|fan\\s*sign");
    private static final Pattern TMA = Pattern.compile("(?i)(?<![A-Za-z])tma(?![A-Za-z])");
    /** Performance 흔한 오타. 단어 경계를 지켜 perfume·performer 같은 무관 단어는 받지 않는다. */
    private static final Pattern PERFORMANCE = Pattern.compile(
            "(?i)(?<![A-Za-z])p(?:er|re|e)f(?:or|ro|o|er)m(?:a|e)?n?ces?(?![A-Za-z])");
    private static final Pattern STAGE_NAME_BEHIND = Pattern.compile("예명\\s*비하인드");
    private static final Pattern SPACE = Pattern.compile("\\s+");
    private static final Pattern LABEL_TOKEN = Pattern.compile("[가-힣]{2,}|[a-z0-9]{2,}");
    private static final String[] SHORTS = {"shorts", "숏츠", "쇼츠"};
    private static final String[] GENERIC_SUB = {"기타", "other", "챌린지", "미리보기"};
    private final List<Tab> tabs;
    private final List<Tab> all;

    /** 공개일을 모르는 탭과 새 빈 탭은 열어 둔다. 복수 속탭은 각 속탭의 최신일에 반영한다. */
    public MediaUploadPlacement(List<Tab> all, List<Object[]> publications, LocalDate today) {
        this.all = List.copyOf(all);
        Map<String, LocalDate> latest = new HashMap<>();
        for (Object[] row : publications) {
            LocalDate date = MediaOrdering.localDate(row[2]);
            if (date == null) continue;
            String key = (String) row[0];
            latest.merge(key, date, MediaUploadPlacement::later);
            if (row[1] == null) continue;
            for (String part : row[1].toString().split(",")) {
                latest.merge(key + "/" + part.trim(), date, MediaUploadPlacement::later);
            }
        }
        LocalDate cutoff = today.minusYears(2);
        tabs = all.stream().filter(t -> latest.getOrDefault(t.key(), today).isAfter(cutoff))
                .map(t -> new Tab(t.key(), fold(t.label()), t.subsections().stream()
                        .filter(s -> latest.getOrDefault(t.key() + "/" + s.key(), today).isAfter(cutoff))
                        .map(s -> new Sub(s.key(), fold(s.label())))
                        .filter(s -> !any(t.label(), SHORTS) || !any(s.label(), "도우인", "틱톡", "인스타", "릴스",
                                "douyin", "tiktok", "instagram", "reels"))
                        .toList())).toList();
    }

    private static LocalDate later(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    public Destination place(Upload video) {
        Destination dest = decide(video);
        // 공식 쇼츠는 품앗이와 일반 챌린지 외의 속탭을 제목에서 추측하지 않는다.
        return video.shorts() && video.official() ? dest : infer(dest, video);
    }

    private Destination decide(Upload video) {
        String raw = video.title() == null ? "" : video.title();
        String title = fold(raw);
        boolean official = video.official();
        // 12~13은 형식 제약이다. YouTube 쇼츠는 다른 주제나 외부 플랫폼에 배정하지 않는다.
        if (video.shorts()) {
            Tab tab = findParent(true, SHORTS);
            if (tab == null) return Destination.manual();
            if (!official) return within(tab, "미리보기", "기타");
            // 공식 설명의 상시 홍보 문구에서 favorite는 동명 그룹을 가리키지 않는다.
            String description = video.description() == null ? "" : video.description()
                    .replace("Stan your favorite S and get special Objekts.", "");
            if (collaborationShort(raw, description)) {
                Destination collaboration = within(tab, "품앗이");
                if (collaboration.subsection() != null) return collaboration;
            }
            Sub challenge = null;
            for (Sub sub : tab.subsections()) {
                if (sub.label().equals("챌린지")) return Destination.of(tab.key(), sub.key());
                if (challenge == null && sub.label().contains("챌린지") && !sub.label().contains("품앗이")) {
                    challenge = sub;
                }
            }
            return challenge == null ? top(tab) : Destination.of(tab.key(), challenge.key());
        }

        // 1~6. 재생목록 소속과 뮤비 속탭 존재 여부는 그대로 확인한다.
        Destination found;
        if (video.mvPlaylist() && (found = mvDestination()) != null) return found;
        if (official) {
            if (title.contains("teaser") && (found = keyword("티저")) != null) return found;
            if (any(title, "highlight", "medley") && (found = keyword("하라메")) != null) return found;
            if (any(title, "reaction", "리액션") && any(title, "mv", "m/v", "뮤비")
                    && (found = keyword("리액션")) != null) return found;
            String destiny = fold("운명의 미소녀");
            if ((title.contains(destiny) || fold(video.description()).contains(destiny))
                    && (found = child(destiny)) != null) return found;
            if (any(title, "officialaudio", "remix") && (found = keyword("스페셜클립")) != null) return found;
            // 6·7. 공식 롱폼 Behind는 SIGNAL 꼬리말보다 정확한 비하인드 상위 탭을 먼저 본다.
            if ((found = officialBehind(raw, title)) != null) return found;
            Tab signal = parent("signal", "시그널");
            if (title.contains("signal") && !title.contains("signallive") && signal != null) {
                return within(signal, "ing");
            }
        }

        // 17의 지정 채널·시리즈는 상위 탭과 무관하다. 비하인드 제목이어도 그 채널 하위 탭을 지킨다.
        if (!official) {
            String channel = video.channelId();
            if (MediaSubsection.CHAEYEON_CHANNEL.equals(channel) && (found = keyword("김채연")) != null) return found;
            if (MediaSubsection.HAYEON_CHANNEL.equals(channel) && (found = keyword("마법소녀정하연")) != null) return found;
            if (MediaSubsection.NASEOJIYU_CHANNEL.equals(channel) && (found = keyword("나서지유")) != null) return found;
            if (title.contains("triples의잠을모짜렐라") && (found = keyword("모짜렐라")) != null) return found;
        }

        // 7~10. 시상식 백스테이지는 18의 명시적 예외다. 비하인드 안에서만 세부 주제를 좁힌다.
        boolean awards = !official && AWARD.matcher(raw).find();
        boolean backstage = any(title, "backstage") || hasBehindKeyword(raw);
        Tab behind = tabs.stream().filter(t -> t.label().equals("비하인드")).findFirst().orElse(null);
        boolean performance = official && performanceTopic(raw, title);
        boolean objekt = official && OBJEKT.matcher(raw).find();
        boolean baseball = any(title, "안타", "시구", "시타", "승요");
        if (behind != null && hasBehindKeyword(raw) && !(awards && backstage)) {
            return behindTopic(behind, raw, title, official);
        }
        if (performance && (found = keyword("퍼포먼스")) != null) return found;
        if (objekt && behind != null) return within(behind, "오브젝트");
        if (baseball && (found = keyword("시구")) != null) return found;

        // 11. 휴면 속탭을 같은 이름으로 다시 만들지 않는다.
        Tab secret = parent("시크릿베이스");
        if (official && title.contains("secret") && secret != null) {
            var season = SEASON.matcher(raw);
            if (!season.find()) return within(secret, "시즌2");
            String name = "시즌" + season.group(1);
            Destination existing = within(secret, name);
            boolean present = all.stream().filter(t -> t.key().equals(secret.key()))
                    .flatMap(t -> t.subsections().stream()).anyMatch(s -> fold(s.label()).contains(name));
            return present ? existing : new Destination(secret.key(), null, name);
        }

        // 14~15. 방송 출처와 방송명이 직캠보다 우선한다.
        Tab music = parent("음방", "음악방송");
        String show = MediaSubsection.musicLabel(video.channelId(), raw);
        if (music != null && (show != null || MediaTabClassifier.isMusicShow(raw))) {
            return show == null ? within(music, "기타") : within(music, show, "기타");
        }
        Tab cam = parent("직캠");
        if (cam != null && MediaTabClassifier.isFancam(raw)) {
            if (video.castSize() == 0) return top(cam);
            return within(cam, video.castSize() == 1 ? "개인" : "단체");
        }
        if (title.contains("배지전쟁")) {
            Tab badge = parent("배지전쟁");
            if (badge != null) return top(badge);
        }
        if (official) {
            if (any(title, "specialvisual", "스페셜클립", "specialclip") && (found = keyword("스페셜클립")) != null) {
                return found;
            }
            Tab named = namedTab(title);
            if (named != null) return top(named);
            return contents(title);
        }

        // 17~19. 지정 채널은 위에서 이미 처리했다.
        if (awards && !backstage && (found = keyword("시상식")) != null) return found;
        return within(parent("외부"), "기타");
    }

    /** 숫자만 붙은 제목은 기존 시즌에만 매칭한다. 시즌을 명시한 신작만 생성 후보로 보낸다. */
    private Destination badgeDestination(Tab tab, String title) {
        var season = BADGE_SEASON.matcher(title);
        boolean explicit = season.find();
        if (!explicit) {
            season = BADGE_NUMBER.matcher(title);
            if (!season.find()) return null;
        }
        String name = "시즌" + season.group(1);
        for (Sub sub : tab.subsections()) {
            if (sub.label().equals(name)) return Destination.of(tab.key(), sub.key());
        }
        for (Sub sub : tab.subsections()) {
            if (name.equals(badgeSeasonLabel(sub.label()))) return Destination.of(tab.key(), sub.key());
        }
        if (!explicit || !isNewBadgeSeason(name)) return top(tab);
        boolean dormant = all.stream().filter(t -> t.key().equals(tab.key()))
                .flatMap(t -> t.subsections().stream()).anyMatch(s -> name.equals(badgeSeasonLabel(s.label())));
        return dormant ? top(tab) : new Destination(tab.key(), null, name);
    }

    public static String badgeSeasonLabel(String label) {
        String folded = fold(label);
        var season = BADGE_SEASON.matcher(folded.replaceFirst("^배지전쟁", ""));
        if (season.matches()) return "시즌" + season.group(1);
        var number = BADGE_NUMBER.matcher(folded);
        return number.matches() ? "시즌" + number.group(1) : null;
    }

    /** 기존 시즌 1~4가 삭제되어도 자동으로 복원하지 않는다. */
    public static boolean isNewBadgeSeason(String label) {
        return label != null && label.matches("시즌(?:[5-9]|[1-9]\\d)");
    }

    /** 제목에 현재 탭 이름이 들어 있으면 그 탭을 고른다. 짧거나 너무 흔한 이름은 건너뛴다. */
    private Tab namedTab(String title) {
        String compactTitle = compact(title);
        Tab best = null;
        int bestLen = 0;
        for (Tab tab : tabs) {
            String label = compact(tab.label());
            if ((label.length() < 3 && !label.equals("기타")) || any(tab.label(), SHORTS) || label.equals("mv")) continue;
            if (compactTitle.contains(label) && label.length() > bestLen) {
                best = tab;
                bestLen = label.length();
            }
        }
        return best;
    }

    /** 규칙 23: 상위 탭만 정해진 영상은 현재 하위 탭 이름과 제목을 맞춰 최대한 채운다. */
    private Destination infer(Destination dest, Upload video) {
        if (dest == null || dest.tab() == null || dest.newSubsectionLabel() != null) return dest;
        if (dest.subsection() != null && !dest.subsection().isBlank()) return dest;
        Tab tab = tabs.stream().filter(item -> item.key().equals(dest.tab())).findFirst().orElse(null);
        if (tab == null) return dest;
        boolean badge = tab.label().contains("배지전쟁");
        if (badge && video.title() != null) {
            Destination season = badgeDestination(tab, video.title());
            if (season != null) return season;
        }
        if (tab.subsections().isEmpty()) return dest;
        if (tab.label().equals("비하인드")) {
            Destination behind = inferBehind(tab, dest, video);
            if (behind != null) return behind;
        }
        String title = compact(video.title());
        Sub best = null;
        int bestLen = 0;
        for (Sub sub : tab.subsections()) {
            // '배지전쟁' 또는 '시즌' 토큰만으로 다른 시즌에 들어가지 않도록 한다.
            if (badge && badgeSeasonLabel(sub.label()) != null) continue;
            int score = subsectionScore(title, sub.label(), video);
            if (score > bestLen) {
                best = sub;
                bestLen = score;
            }
        }
        return best == null ? dest : Destination.of(tab.key(), best.key());
    }

    private static int subsectionScore(String title, String label, Upload video) {
        String compact = compact(label);
        if (compact.length() < 2 || genericSub(compact)) return 0;
        if (title.contains(compact)) return compact.length();
        var tokens = LABEL_TOKEN.matcher(compact);
        int hit = 0;
        while (tokens.find()) {
            String token = tokens.group();
            if (genericSub(token)) continue;
            if (title.contains(token)) hit = Math.max(hit, token.length());
        }
        if (compact.contains("음방") && (title.contains("음악방송") || MediaTabClassifier.isMusicShow(video.title())
                || MediaSubsection.musicLabel(video.channelId(), video.title()) != null)) {
            hit = Math.max(hit, 4);
        }
        if ((compact.contains("행사") || compact.contains("해외"))
                && any(title, "행사", "해외", "워터밤", "waterbomb", "tma", "aaa", "kcon")) {
            hit = Math.max(hit, 4);
        }
        if (compact.contains("스페셜클립") && any(title, "vcr", "specialvisual", "스페셜클립", "specialclip")) {
            hit = Math.max(hit, 6);
        }
        return hit;
    }

    /** 활성 탭 이름이 정확히 비하인드일 때만 공식 Behind 상위 탭을 고른다. */
    private Destination officialBehind(String raw, String title) {
        if (!hasBehindKeyword(raw)) return null;
        Tab behind = exactBehind();
        return behind == null ? null : behindTopic(behind, raw, title, true);
    }

    private Tab exactBehind() {
        return tabs.stream().filter(t -> t.label().equals("비하인드")).findFirst().orElse(null);
    }

    private Destination behindTopic(Tab behind, String raw, String title, boolean official) {
        if (official && performanceTopic(raw, title)) return within(behind, "퍼포먼스");
        if (official && OBJEKT.matcher(raw).find()) return within(behind, "오브젝트");
        if (any(title, "안타", "시구", "시타", "승요")) return within(behind, "시구");
        return top(behind);
    }

    /**
     * 비하인드 하위 탭은 현재 이름 키워드로만 고른다. 음방·퍼포먼스 계열은 기존처럼 먼저 보고,
     * 스페셜 클립과 행사·해외가 같이 맞으면 비운다.
     */
    private Destination inferBehind(Tab tab, Destination dest, Upload video) {
        String raw = video.title() == null ? "" : video.title();
        String title = compact(raw);
        Sub music = namedSub(tab, "음방");
        if (music != null && (title.contains("음악방송") || title.contains("음방")
                || MediaTabClassifier.isMusicShow(raw)
                || MediaSubsection.musicLabel(video.channelId(), raw) != null)) {
            return Destination.of(tab.key(), music.key());
        }
        boolean special = behindSpecial(raw, title);
        boolean event = behindEvent(raw, title);
        if (special && event) return dest;
        if (special) {
            Sub sub = namedSub(tab, "스페셜클립");
            return sub == null ? dest : Destination.of(tab.key(), sub.key());
        }
        if (event) {
            Sub sub = namedSub(tab, "행사", "해외");
            return sub == null ? dest : Destination.of(tab.key(), sub.key());
        }
        return null;
    }

    private static boolean behindSpecial(String raw, String title) {
        return MV_TOKEN.matcher(raw).find()
                || any(title, "뮤비", "뮤직비디오", "photo", "포토", "jacket", "자켓", "concept", "컨셉",
                "making", "메이킹", "촬영", "vcr");
    }

    private static boolean behindEvent(String raw, String title) {
        return IN_CITY.matcher(raw).find() || CITY.matcher(raw).find() || TOUR.matcher(raw).find()
                || FAN_EVENT.matcher(raw).find() || AWARD.matcher(raw).find() || TMA.matcher(raw).find()
                || any(title, "해외", "시즌그리팅", "seasonsgreetings", "시상식", "행사", "축제",
                "페스티벌", "festival", "콘서트", "concert", "aaa", "kcon", "워터밤", "waterbomb");
    }

    private static Sub namedSub(Tab tab, String... names) {
        for (String name : names) {
            Sub partial = null;
            String want = fold(name);
            for (Sub sub : tab.subsections()) {
                if (sub.label().equals(want)) return sub;
                if (partial == null && sub.label().contains(want) && !want.equals("기타")) partial = sub;
            }
            if (partial != null) return partial;
        }
        return null;
    }

    private static boolean collaborationShort(String title, String description) {
        if (OtherIdolNames.inTitle(title) || OtherIdolNames.inTitle(description)) return true;
        String folded = fold(title) + fold(description);
        return folded.contains("님과함께");
    }

    private static String compact(String raw) {
        return fold(raw).replaceAll("[^a-z0-9가-힣]", "");
    }

    private static boolean genericSub(String compact) {
        for (String name : GENERIC_SUB) if (compact.equals(name)) return true;
        return false;
    }

    private Destination contents(String title) {
        Tab tab = parent("트리플에스콘텐츠", "자컨", "기타");
        if (title.contains("signallive")) return contentKeyword(tab, "라이브", "라방", "live");
        for (String name : List.of("주만사", "운명의미소녀", "asssmr", "식탁", "교실", "[song]", "그래비티", "gravity")) {
            if (!title.contains(name)) continue;
            if (name.equals("[song]")) return contentKeyword(tab, "song");
            if (any(name, "gravity", "그래비티")) return contentKeyword(tab, "그래비티", "gravity");
            return contentKeyword(tab, name);
        }
        // 21은 16의 포괄적인 기타보다 먼저 적용한다.
        if (title.contains("응원법")) {
            Destination hit = keyword("응원법");
            if (hit != null) return hit;
        }
        return within(tab, "기타");
    }

    private Destination contentKeyword(Tab contents, String... names) {
        Tab matching = parent(names);
        if (matching != null) return top(matching);
        Destination hit = within(contents, names);
        return hit.subsection() == null ? within(contents, "기타") : hit;
    }

    private Tab parent(String... names) {
        return findParent(false, names);
    }

    private Tab findParent(boolean shorts, String... names) {
        for (String name : names) {
            Tab partial = null;
            for (Tab tab : tabs) {
                if (any(tab.label(), SHORTS) != shorts) continue;
                if (tab.label().equals(name)) return tab;
                if (partial == null && tab.label().contains(name)) partial = tab;
            }
            if (partial != null) return partial;
        }
        return null;
    }

    private static Destination top(Tab tab) {
        return tab == null ? Destination.manual() : Destination.of(tab.key(), null);
    }

    private static Destination within(Tab tab, String... names) {
        if (tab == null) return Destination.manual();
        for (String name : names) {
            Sub partial = null;
            for (Sub sub : tab.subsections()) {
                if (sub.label().equals(name)) return Destination.of(tab.key(), sub.key());
                if (partial == null && sub.label().contains(name) && !name.equals("기타")) partial = sub;
            }
            if (partial != null) return Destination.of(tab.key(), partial.key());
        }
        return top(tab);
    }

    // 전역 키워드는 상위 탭부터 찾는다. 이미 결정된 형식·주제 안의 세분화는 within만 사용한다.
    private Destination keyword(String name) {
        Tab tab = parent(name);
        return tab == null ? child(name) : top(tab);
    }

    private Destination mvDestination() {
        for (String name : List.of("mv", "뮤직비디오", "뮤비")) {
            Tab tab = parent(name);
            if (tab != null && child(name) != null) return within(tab, "mv", "뮤직비디오", "뮤비");
        }
        return child("mv", "뮤직비디오", "뮤비");
    }

    private Destination child(String... names) {
        Destination partial = null;
        for (Tab tab : tabs) {
            if (any(tab.label(), SHORTS)) continue;
            for (Sub sub : tab.subsections()) {
                for (String name : names) {
                    if (sub.label().equals(name)) return Destination.of(tab.key(), sub.key());
                    if (partial == null && sub.label().contains(name)) partial = Destination.of(tab.key(), sub.key());
                }
            }
        }
        return partial;
    }

    /** 일상 표현 `예명 비하인드`만 비하인드 키워드에서 뺀다. 다른 Behind/비하인드는 그대로다. */
    private static boolean hasBehindKeyword(String raw) {
        String folded = fold(raw);
        if (folded.contains("behind")) return true;
        if (!folded.contains("비하인드")) return false;
        return fold(STAGE_NAME_BEHIND.matcher(raw == null ? "" : raw).replaceAll("")).contains("비하인드");
    }

    /**
     * 퍼포먼스 하위·규칙 8. Performance 오타와 Dance/Practice,
     * 한글 프랙티스, 그리고 비하인드이거나 안무·댄스와 함께인 연습을 본다.
     */
    private static boolean performanceTopic(String raw, String title) {
        if (PERFORMANCE.matcher(raw == null ? "" : raw).find()) return true;
        if (any(title, "dance", "practice", "프랙티스")) return true;
        if (!any(title, "연습")) return false;
        return hasBehindKeyword(raw) || any(title, "안무", "댄스", "dance");
    }

    private static boolean any(String text, String... keywords) {
        String folded = fold(text);
        for (String keyword : keywords) if (folded.contains(keyword)) return true;
        return false;
    }

    private static String fold(String raw) {
        return raw == null ? "" : SPACE.matcher(raw.toLowerCase(Locale.ROOT)).replaceAll("");
    }
}
