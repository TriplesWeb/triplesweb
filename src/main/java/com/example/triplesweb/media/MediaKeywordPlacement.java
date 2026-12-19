package com.example.triplesweb.media;

import com.example.triplesweb.util.MemberPortraitOptions;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 자동 수집 영상의 탭·속탭. 화면 탭 제목의 키워드와 영상 제목을 맞춘다.
 * 상위 탭을 먼저 찾고, 같은 계층에서는 키워드와 제목이 완전히 같은 탭이 먼저다.
 * 같은 키워드가 여러 곳이면 영상 제목과 더 많이 겹치는 제목을 고른다.
 * 맞는 탭이 없으면 탭은 비우고, 맞는 속탭이 없으면 속탭만 비운다.
 */
public final class MediaKeywordPlacement {
    public record Sub(String key, String label) {}

    public record Tab(String key, String label, List<Sub> subsections) {}

    /** newSubsectionLabel이 있으면 그 탭 아래에 속탭을 만든다. */
    public record Destination(String tab, String subsection, String newSubsectionLabel) {
        public static Destination manual() {
            return new Destination(null, null, null);
        }

        public static Destination of(String tab, String subsection) {
            return new Destination(tab, subsection, null);
        }

        public String storedSubsection() {
            if (tab == null) return null;
            return subsection == null || subsection.isBlank() ? "" : subsection;
        }
    }

    public record Facts(String title, String channelId, boolean official, boolean platformShort, LocalDate publishedOn) {}

    private static final Pattern TOKEN = Pattern.compile("[가-힣]+|[a-z0-9]+");
    private static final Pattern MV_SUFFIX = Pattern.compile("(?i)(?<![a-z0-9])m/?v\\s*$");
    private static final Pattern PAREN = Pattern.compile("[\\(（]([^\\)）]+)[\\)）]");
    private static final Pattern BADGE_NUMBER = Pattern.compile("배지전쟁\\s*(\\d+)");
    private static final Pattern LIVE = Pattern.compile("(?i)(?<![a-z])live(?![a-z])|라이브");
    private static final Pattern SIGNAL = Pattern.compile("(?i)(?<![a-z])signal(?![a-z])|시그널");
    private static final Pattern SECRET = Pattern.compile("(?i)시크릿\\s*베이스|secret\\s*base");
    private static final Pattern AAA_YEAR = Pattern.compile("(?i)(?<![a-z])aaa(?![a-z]).{0,12}20\\d{2}|20\\d{2}.{0,12}(?<![a-z])aaa(?![a-z])");
    private static final Pattern AWARD = Pattern.compile(
            "(?i)시상식|awards|어워즈|kgma|페스티벌|festival|가요대축제|festa|(?<![a-z])mma(?![a-z])|(?<![a-z])hma(?![a-z])|(?<![a-z])mama(?![a-z])|골든디스크|(?<![a-z])kcon(?![a-z])");
    private static final Pattern BEHIND = Pattern.compile("(?i)(?<![a-z])behind(?![a-z])|비하인드");
    private static final Pattern PERFORMANCE = Pattern.compile("(?i)(?<![a-z])p(?:e|er)formance(?![a-z])|(?<![a-z])practice(?![a-z])|퍼포먼스|연습");
    private static final Pattern SPECIAL_CLIP = Pattern.compile("(?i)special\\s*clip|스페셜\\s*클립");
    private static final Pattern FANCAM = Pattern.compile("직캠");
    private static final Pattern FACE_CAM = Pattern.compile("(?i)페이스캠|얼빡직캠|face\\s*cam");
    private static final Pattern FULL_CAM = Pattern.compile("(?i)풀캠|full\\s*cam");
    private static final Pattern BACKSTAGE = Pattern.compile("(?i)백스테이지|(?<![a-z])backstage(?![a-z])");

    private static final List<Show> SHOWS = List.of(
            show(MediaSubsection.THE_SHOW_CHANNEL, "the show", "더쇼"),
            show(MediaSubsection.SHOW_CHAMP_CHANNEL, "쇼챔", "쇼챔피언", "show champion"),
            show(MediaSubsection.MCOUNTDOWN_CHANNEL, "엠카", "엠카운트다운", "m countdown"),
            show(MediaSubsection.MUSIC_BANK_CHANNEL, "뮤뱅", "뮤직뱅크", "music bank"),
            show(MediaSubsection.MUSIC_CORE_CHANNEL, "음중", "음악중심", "show 음악중심", "music core"),
            show(MediaSubsection.INKIGAYO_CHANNEL, "인가", "인기가요", "inkigayo"));

    private MediaKeywordPlacement() {}

    public static boolean isMvTitle(String title) {
        return title != null && MV_SUFFIX.matcher(title.strip()).find();
    }

    public static Destination place(Facts facts, List<Tab> tabs) {
        if (facts == null || tabs == null || tabs.isEmpty()) return Destination.manual();
        String title = facts.title() == null ? "" : facts.title();
        if (facts.platformShort()) {
            Tab shorts = tabByKey(tabs, MediaTab.SHORTS.getKey());
            if (shorts == null) shorts = tabContaining(tabs, "shorts", "릴스");
            return shorts == null ? Destination.manual() : Destination.of(shorts.key(), tightestSub(shorts, title));
        }
        tabs = tabs.stream().filter(tab -> !containsAny(tab.label(), "shorts", "숏츠", "쇼츠")).toList();
        if (isMvTitle(title)) return mvDestination(tabs, title, facts.official());
        if (facts.official() && award(title) && (BEHIND.matcher(title).find() || BACKSTAGE.matcher(title).find())) {
            return tabOrManual(tabs, "기타");
        }
        if (facts.official() && BEHIND.matcher(title).find()) return matchingSub(tabs, title, "비하인드", "behind");
        if (facts.official() && PERFORMANCE.matcher(title).find()) return matchingSub(tabs, title, "퍼포먼스", "performance");
        if (facts.official() && SPECIAL_CLIP.matcher(title).find()) return foundOrManual(tabs, title, "스페셜 클립");
        if (musicShow(title, facts.channelId())) return musicDestination(tabs, title, facts.channelId());
        if (FACE_CAM.matcher(title).find()) {
            Hit hit = best(tabs, title, "페이스캠", "face cam", "얼빡직캠");
            if (hit != null) return hit.destination();
            return foundOrManual(tabs, title, "직캠");
        }
        if (FULL_CAM.matcher(title).find()) {
            Hit hit = best(tabs, title, "풀캠", "full cam");
            if (hit != null) return hit.destination();
            return foundOrManual(tabs, title, "직캠");
        }
        if (FANCAM.matcher(title).find()) return fancamDestination(tabs, title);
        if (title.contains("마법소녀 정하연")) return foundOrManual(tabs, title, "마법소녀 정하연");
        if (sameChannel(facts.channelId(), MediaSubsection.CHAEYEON_CHANNEL)) return foundOrManual(tabs, title, "13년차 김채연");
        if (title.contains("배지전쟁")) return badgeDestination(tabs, title);
        if (LIVE.matcher(title).find()) return foundOrManual(tabs, title, "라이브", "live");
        if (SECRET.matcher(title).find()) return secretDestination(tabs, title);
        if (SIGNAL.matcher(title).find()) return signalDestination(tabs, facts);
        if (title.contains("응원법")) return foundOrManual(tabs, title, "응원법");
        if (containsAny(title, "teaser", "티저")) return foundOrManual(tabs, title, "티저", "teaser");
        if (containsAny(title, "하이라이트 메들리", "하라메", "highlight medley")) return foundOrManual(tabs, title, "하라메", "하이라이트 메들리", "highlight medley");
        if (facts.official() && containsAny(title, "리액션", "reaction")) return foundOrManual(tabs, title, "리액션", "reaction");
        if (award(title)) return foundOrManual(tabs, title, "시상식");
        Destination series = seriesDestination(tabs, title, facts.official());
        if (series != null) return series;
        if (containsAny(title, "그래비티", "gravity")) return foundOrManual(tabs, title, "그래비티", "gravity");
        return leftover(tabs, facts.official());
    }

    private static Destination mvDestination(List<Tab> tabs, String title, boolean official) {
        Hit mv = best(tabs, title, "뮤비", "mv");
        if (mv == null) return Destination.manual();
        Matcher matcher = PAREN.matcher(title);
        while (matcher.find()) {
            String keyword = matcher.group(1).trim();
            if (keyword.isBlank()) continue;
            Hit sub = bestWithin(tabs, mv.tab, title, keyword);
            if (sub != null) return sub.destination();
        }
        if (official) {
            Hit clip = bestWithin(tabs, mv.tab, title, "스페셜 클립", "클립");
            if (clip != null) return clip.destination();
        }
        Hit video = bestWithin(tabs, mv.tab, title, "뮤비");
        return video == null ? mv.destination() : video.destination();
    }

    private static Destination musicDestination(List<Tab> tabs, String title, String channelId) {
        Hit tab = best(tabs, title, "음악방송", "음방");
        if (tab == null) return Destination.manual();
        String tabKey = tab.tab;
        Show show = showByChannel(channelId);
        if (show != null) {
            Hit sub = bestWithin(tabs, tabKey, title, show.keywords);
            return Destination.of(tabKey, sub == null ? null : sub.sub);
        }
        Hit other = bestWithin(tabs, tabKey, title, "기타");
        return Destination.of(tabKey, other == null ? null : other.sub);
    }

    private static Destination fancamDestination(List<Tab> tabs, String title) {
        Hit hit = best(tabs, title, "직캠");
        if (hit == null) return Destination.manual();
        if (hit.sub != null) return hit.destination();
        String kind = MemberPortraitOptions.distinctMemberCount(title) == 1 ? "개인" : "단체";
        if (!hasExactSubLabel(tabs, hit.tab, kind)) return hit.destination();
        Hit sub = bestWithin(tabs, hit.tab, title, kind);
        return sub == null ? hit.destination() : Destination.of(hit.tab, sub.sub);
    }

    private static Destination badgeDestination(List<Tab> tabs, String title) {
        Matcher matcher = BADGE_NUMBER.matcher(title);
        if (matcher.find()) {
            String label = "배지전쟁" + matcher.group(1);
            Hit exact = exactLabel(tabs, label);
            if (exact != null) return exact.destination();
            Hit parent = best(tabs, title, "배지전쟁");
            if (parent == null) return Destination.manual();
            return new Destination(parent.tab, null, label);
        }
        return foundOrManual(tabs, title, "배지전쟁");
    }

    private static Destination secretDestination(List<Tab> tabs, String title) {
        Hit hit = best(tabs, title, "시크릿베이스", "secret base");
        if (hit == null) return Destination.manual();
        if (hit.sub != null) return hit.destination();
        String season = MediaSubsection.seasonTwo(title) ? "시즌2" : "시즌1";
        String key = MediaSubsection.seasonTwo(title) ? "s2" : "s1";
        Sub sub = subByKeyOrLabel(tabs, hit.tab, key, season);
        return Destination.of(hit.tab, sub == null ? null : sub.key());
    }

    private static Destination signalDestination(List<Tab> tabs, Facts facts) {
        Hit named = best(tabs, facts.title(), "signal", "시그널");
        Tab signal = named == null ? null : tabByKey(tabs, named.tab);
        if (signal == null) signal = tabByKey(tabs, MediaTab.SIGNAL.getKey());
        if (named != null && named.sub != null) return named.destination();
        if (signal == null) return Destination.manual();
        String day = facts.publishedOn() == null ? null : facts.publishedOn().toString();
        MediaSignalEra era = MediaSignalEra.from(day, facts.title());
        Sub sub = subByKeyOrLabel(tabs, signal.key(), era.getKey(), era.getLabel());
        return Destination.of(signal.key(), sub == null ? null : sub.key());
    }

    private static Destination seriesDestination(List<Tab> tabs, String title, boolean official) {
        if (!official) return null;
        String matched = null;
        if (title.contains("주만사")) matched = "주만사";
        else if (title.contains("운명의 미소녀")) matched = "운명의 미소녀";
        else if (containsAny(title, "asssmr")) matched = "aSSSmr";
        else if (title.contains("식탁")) matched = "식탁";
        else if (title.contains("교실")) matched = "교실";
        else if (title.toLowerCase(Locale.ROOT).contains("[song]")) matched = "[SONG]";
        if (matched == null) return null;
        Hit hit = best(tabs, title, matched);
        if (hit != null) return hit.destination();
        Hit content = contentTab(tabs);
        return content == null ? Destination.manual() : content.destination();
    }

    private static Destination leftover(List<Tab> tabs, boolean official) {
        if (official) {
            Hit content = contentTab(tabs);
            if (content == null) return Destination.manual();
            Hit other = bestWithin(tabs, content.tab, "", "기타");
            return other == null ? content.destination() : Destination.of(content.tab, other.sub);
        }
        Hit external = null;
        for (Tab tab : tabs) {
            if (tab.label() != null && norm(tab.label()).contains(norm("외부 콘텐츠"))) {
                external = new Hit(tab.key(), null, 2, 0);
            }
        }
        if (external == null) return Destination.manual();
        Hit other = bestWithin(tabs, external.tab, "", "기타");
        return other == null ? external.destination() : Destination.of(external.tab, other.sub);
    }

    private static Destination tabOrManual(List<Tab> tabs, String keyword) {
        Hit hit = null;
        for (Tab tab : tabs) {
            if (tab.label() == null) continue;
            String label = norm(tab.label());
            if (label.contains("외부")) continue;
            if (label.equals(norm(keyword)) || label.contains(norm(keyword))) {
                hit = prefer(hit, new Hit(tab.key(), null, label.equals(norm(keyword)) ? 2 : 1, overlap("", tab.label())));
            }
        }
        return hit == null ? Destination.manual() : hit.destination();
    }

    private static Hit contentTab(List<Tab> tabs) {
        Hit hit = null;
        for (Tab tab : tabs) {
            if (tab.label() == null) continue;
            String label = norm(tab.label());
            if (!label.contains("콘텐츠") || label.contains("외부")) continue;
            hit = prefer(hit, new Hit(tab.key(), null, label.equals("콘텐츠") ? 2 : 1, 0));
        }
        return hit;
    }

    private static Destination foundOrManual(List<Tab> tabs, String title, String... keywords) {
        Hit hit = best(tabs, title, keywords);
        return hit == null ? Destination.manual() : hit.destination();
    }

    private static Destination matchingSub(List<Tab> tabs, String title, String... keywords) {
        Hit hit = best(tabs, title, keywords);
        if (hit == null) return Destination.manual();
        if (hit.sub != null) return hit.destination();
        return Destination.of(hit.tab, tightestSub(tabByKey(tabs, hit.tab), title));
    }

    private static String tightestSub(Tab tab, String title) {
        if (tab.subsections() == null) return null;
        Sub best = null;
        int bestScore = 0;
        for (Sub sub : tab.subsections()) {
            int shared = overlap(title, sub.label());
            if (shared <= 0) continue;
            int score = shared * 100 - tokens(sub.label()).size();
            if (best == null || score > bestScore) {
                best = sub;
                bestScore = score;
            }
        }
        return best == null ? null : best.key();
    }

    private static Hit best(List<Tab> tabs, String title, String... keywords) {
        Hit exact = null;
        Hit contains = null;
        for (Tab tab : tabs) {
            exact = prefer(exact, score(tab.key(), null, tab.label(), title, keywords, true));
            contains = prefer(contains, score(tab.key(), null, tab.label(), title, keywords, false));
        }
        if (exact != null || contains != null) return exact != null ? exact : contains;
        for (Tab tab : tabs) {
            if (tab.subsections() == null) continue;
            for (Sub sub : tab.subsections()) {
                exact = prefer(exact, score(tab.key(), sub.key(), sub.label(), title, keywords, true));
                contains = prefer(contains, score(tab.key(), sub.key(), sub.label(), title, keywords, false));
            }
        }
        return exact != null ? exact : contains;
    }

    private static Hit bestWithin(List<Tab> tabs, String tabKey, String title, String... keywords) {
        Hit exact = null;
        Hit contains = null;
        for (Tab tab : tabs) {
            if (!tab.key().equals(tabKey) || tab.subsections() == null) continue;
            for (Sub sub : tab.subsections()) {
                exact = prefer(exact, score(tab.key(), sub.key(), sub.label(), title, keywords, true));
                contains = prefer(contains, score(tab.key(), sub.key(), sub.label(), title, keywords, false));
            }
        }
        return exact != null ? exact : contains;
    }

    private static Hit exactLabel(List<Tab> tabs, String label) {
        Hit hit = best(tabs, label, label);
        if (hit == null || hit.sub == null || !hasExactSubLabel(tabs, hit.tab, label)) return null;
        return hit;
    }

    private static Hit score(String tab, String sub, String label, String title, String[] keywords, boolean exact) {
        if (label == null || label.isBlank()) return null;
        String folded = norm(label);
        int hits = 0;
        boolean exactHit = false;
        for (String keyword : keywords) {
            if (keyword == null || keyword.isBlank()) continue;
            String probe = norm(keyword);
            if (folded.equals(probe)) {
                exactHit = true;
                hits++;
            } else if (folded.contains(probe)) {
                hits++;
            }
        }
        if (exact) return exactHit ? new Hit(tab, sub, hits, overlap(title, label)) : null;
        if (exactHit || hits == 0) return null;
        return new Hit(tab, sub, hits, overlap(title, label));
    }

    private static Hit prefer(Hit current, Hit candidate) {
        if (candidate == null) return current;
        if (current == null) return candidate;
        if (candidate.keywords != current.keywords) return candidate.keywords > current.keywords ? candidate : current;
        return candidate.overlap >= current.overlap ? candidate : current;
    }

    private static boolean musicShow(String title, String channelId) {
        if (showByChannel(channelId) != null) return true;
        return MediaTabClassifier.isMusicShow(title);
    }

    private static Show showByChannel(String channelId) {
        for (Show show : SHOWS) {
            if (sameChannel(channelId, show.channel)) return show;
        }
        return null;
    }

    private static boolean hasExactSubLabel(List<Tab> tabs, String tabKey, String label) {
        for (Tab tab : tabs) {
            if (!tab.key().equals(tabKey) || tab.subsections() == null) continue;
            for (Sub sub : tab.subsections()) {
                if (norm(sub.label()).equals(norm(label))) return true;
            }
        }
        return false;
    }

    private static boolean award(String title) {
        return AWARD.matcher(title).find() || AAA_YEAR.matcher(title).find();
    }

    private static boolean containsAny(String title, String... keywords) {
        String folded = norm(title);
        for (String keyword : keywords) {
            if (folded.contains(norm(keyword))) return true;
        }
        return false;
    }

    private static Tab tabByKey(List<Tab> tabs, String key) {
        for (Tab tab : tabs) if (tab.key().equals(key)) return tab;
        return null;
    }

    private static Tab tabContaining(List<Tab> tabs, String... keywords) {
        for (Tab tab : tabs) {
            if (tab.label() != null && containsAny(tab.label(), keywords)) return tab;
        }
        return null;
    }

    private static Sub subByKeyOrLabel(List<Tab> tabs, String tabKey, String key, String label) {
        for (Tab tab : tabs) {
            if (!tab.key().equals(tabKey) || tab.subsections() == null) continue;
            for (Sub sub : tab.subsections()) {
                if (sub.key().equals(key) || norm(sub.label()).equals(norm(label))) return sub;
            }
        }
        return null;
    }

    private static int overlap(String title, String label) {
        Set<String> words = tokens(title);
        int shared = 0;
        for (String token : tokens(label)) if (words.contains(token)) shared++;
        return shared;
    }

    private static Set<String> tokens(String text) {
        Set<String> words = new LinkedHashSet<>();
        if (text == null) return words;
        Matcher matcher = TOKEN.matcher(norm(text));
        while (matcher.find()) words.add(matcher.group());
        return words;
    }

    static String norm(String value) {
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFC).trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private static boolean sameChannel(String channelId, String expected) {
        return channelId != null && expected.equalsIgnoreCase(channelId.trim());
    }

    private static Show show(String channel, String... keywords) {
        return new Show(channel, keywords);
    }

    private record Show(String channel, String[] keywords) {
    }

    private record Hit(String tab, String sub, int keywords, int overlap) {
        private Destination destination() {
            return Destination.of(tab, sub);
        }
    }

}
