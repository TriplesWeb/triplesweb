package com.example.triplesweb.media;

import com.example.triplesweb.media.MediaKeywordPlacement.Destination;
import com.example.triplesweb.media.MediaKeywordPlacement.Sub;
import com.example.triplesweb.media.MediaKeywordPlacement.Tab;
import com.example.triplesweb.util.MediaOrdering;
import com.example.triplesweb.util.MemberPortraitOptions;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** 통과한 신규 유튜브 영상 전용. 관리자 탭 삭제 시 기존 영상 이동은 MediaNavRelocation이 담당한다. */
public final class MediaUploadPlacement {
    public record Upload(String title, String description, String channelId, boolean official,
                         boolean shorts, boolean mvPlaylist, int castSize, String soloMember) {
        public Upload(String title, String description, String channelId, boolean official,
                      boolean shorts, boolean mvPlaylist, int castSize) {
            this(title, description, channelId, official, shorts, mvPlaylist, castSize, null);
        }
    }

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
    private static final Pattern GRAVITY_VOTE = Pattern.compile(
            "(?:골라|선택해|정해|투표|참여해)\\s*주세요|직접\\s*(?:정해|골라|선택)");
    private static final Pattern OFFICIAL_MV = Pattern.compile("(?i)(?<![a-z0-9])official\\s+m/?v(?![a-z0-9])");
    private static final Pattern MV_EXCLUSION = Pattern.compile(
            "(?i)teaser|티저|reaction|리액션|behind|비하인드|making|메이킹|dance\\s+practice|lyric|performance|퍼포먼스");
    private static final Pattern STAGE_NAME_BEHIND = Pattern.compile("예명\\s*비하인드");
    /** 공식 쇼츠 품앗이 판정에서만 일반 소문자 영어 단어 오인식을 막는다. 대문자·해시태그·핸들·한글은 그대로 둔다. */
    private static final Pattern LOWERCASE_COMMON_WORD = Pattern.compile(
            "(?<![#@A-Za-z0-9_])(?:april|challenger|chaser|comma|cookie|crave|dignity|drop|episode|"
                    + "fanatics|favorite|glam|god|ham|highway|in a minute|limelight|nature|noir|peace|"
                    + "previous|puzzle|rendezvous|save|see u|speed|tan|target|tempest|treasure|twice|"
                    + "unlock|vibe|violet|winner|wow|yours|zenith|zest)(?![A-Za-z0-9_가-힣])");
    private static final Pattern SPACE = Pattern.compile("\\s+");
    private static final Pattern NON_LABEL = Pattern.compile("[^a-z0-9가-힣]");
    private static final Pattern LABEL_TOKEN = Pattern.compile("[가-힣]{2,}|[a-z0-9]{2,}");
    private static final String[] SHORTS = {"shorts", "숏츠", "쇼츠"};
    private static final String[] GENERIC_SUB = {"기타", "other", "챌린지", "미리보기"};
    private enum Owner {
        MV("mv", "뮤직비디오", "뮤비"),
        SIGNAL("signal", "시그널"),
        BEHIND("비하인드"),
        CONTENTS("트리플에스콘텐츠", "자컨", "기타콘텐츠", "기타"),
        EXTERNAL("외부"),
        SECRET("시크릿베이스"),
        BADGE("배지전쟁"),
        CHEER("응원법"),
        MUSIC("음방", "음악방송"),
        FANCAM("직캠"),
        SHORTS(MediaUploadPlacement.SHORTS);

        private final String[] names;

        Owner(String... names) {
            this.names = names;
        }
    }

    // 생략된 마지막 단계는 항상 보류함이다. 기타 전용 경로는 해당 하위 탭이 있어야 한다.
    private record Step(Owner owner, String subsection, boolean requireSubsection) {}

    private static final Step CONTENTS_OTHER = new Step(Owner.CONTENTS, "기타", true);
    private static final Step EXTERNAL_OTHER = new Step(Owner.EXTERNAL, "기타", true);
    private static final List<Step> GENERAL = List.of(new Step(Owner.CONTENTS, "기타", false));
    private static final List<Step> SIGNAL_MISSING = List.of(new Step(Owner.BEHIND, null, false), CONTENTS_OTHER);
    private static final List<Step> BEHIND_WITH_SIGNAL = List.of(new Step(Owner.SIGNAL, "ing", false), CONTENTS_OTHER);
    private static final List<Step> BEHIND_MISSING = List.of(CONTENTS_OTHER);
    private static final List<Step> SPECIAL_CLIP = List.of(new Step(Owner.MV, "스페셜클립", true),
            new Step(Owner.BEHIND, "스페셜클립", true));

    private final List<Tab> tabs;
    private final List<Tab> all;
    private final Map<String, MediaKeywordChannels.Rule> designated;

    /** 공개일을 모르는 탭과 새 빈 탭은 열어 둔다. 복수 속탭은 각 속탭의 최신일에 반영한다. */
    public MediaUploadPlacement(List<Tab> all, List<Object[]> publications, LocalDate today) {
        this.all = List.copyOf(all);
        designated = MediaKeywordChannels.active(all);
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
                        .filter(s -> !any(t.label(), SHORTS) || !any(s.label(), "도우인", "틱톡", "인스타", "릴스",
                                "douyin", "tiktok", "instagram", "reels"))
                        .toList())).toList();
    }

    private static LocalDate later(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    public Destination place(Upload video) {
        Destination destination = placeByTitleAndSource(video);
        if (destination.tab() == null || destination.subsection() != null || destination.newSubsectionLabel() != null
                || video.castSize() != 1 || video.soloMember() == null) return destination;
        int member = MemberPortraitOptions.memberIndex(video.soloMember());
        if (member >= 24) return destination;
        return tabs.stream().filter(tab -> tab.key().equals(destination.tab()))
                .flatMap(tab -> tab.subsections().stream())
                .filter(sub -> MemberPortraitOptions.memberIndex(sub.label()) == member)
                .findFirst().map(sub -> Destination.of(destination.tab(), sub.key())).orElse(destination);
    }

    private Destination placeByTitleAndSource(Upload video) {
        String raw = video.title() == null ? "" : video.title();
        String title = fold(raw);
        if (video.shorts()) return shortDestination(video, raw);
        if (video.channelId() != null && designated.containsKey(video.channelId())) {
            return designatedLongForm(video, designated.get(video.channelId()));
        }
        if (video.mvPlaylist()) return route(Owner.MV, title, GENERAL, "뮤비", "뮤직비디오", "mv");
        return video.official() ? officialLongForm(video, raw, title) : externalLongForm(video, raw, title);
    }

    private Destination shortDestination(Upload video, String raw) {
        Tab tab = owner(Owner.SHORTS);
        if (tab == null) return Destination.manual();
        if (!video.official()) return within(tab, raw, "미리보기", "기타");
        String description = video.description() == null ? "" : video.description()
                .replace("Stan your favorite S and get special Objekts.", "");
        if (collaborationShort(raw, description)) return within(tab, raw, "품앗이");
        return within(tab, raw, "챌린지");
    }

    private Destination officialLongForm(Upload video, String raw, String title) {
        if (title.contains("teaser")) return route(Owner.MV, title, GENERAL, "티저");
        if (any(title, "highlight", "medley")) return route(Owner.MV, title, GENERAL, "하라메");
        if (any(title, "reaction", "리액션") && any(title, "mv", "m/v", "뮤비")) {
            return route(Owner.MV, title, GENERAL, "리액션");
        }
        String destiny = "운명의미소녀";
        if (title.contains(destiny) || fold(video.description()).contains(destiny)) {
            return route(Owner.CONTENTS, title, GENERAL, destiny);
        }
        if (GRAVITY_VOTE.matcher(raw).find()) {
            return route(Owner.CONTENTS, title, GENERAL, "그래비티");
        }
        if (OFFICIAL_MV.matcher(raw).find() && !MV_EXCLUSION.matcher(raw).find()) {
            return route(Owner.MV, title, GENERAL, "뮤비");
        }
        if (any(title, "officialaudio", "remix")) return specialClip(title);

        boolean signal = title.contains("signal") && !title.contains("signallive");
        Tab behind = owner(Owner.BEHIND);
        boolean baseball = any(title, "시구", "시타", "승요", "안타");
        if (baseball && behind != null) return within(behind, title, "시구");
        if (hasBehindKeyword(raw)) {
            return behind == null ? behindFallback(signal, title) : behindTopic(behind, video, raw, title);
        }
        if (signal) return route(Owner.SIGNAL, title, SIGNAL_MISSING, "ing");
        if (performanceTopic(raw, title)) {
            return route(Owner.BEHIND, title, BEHIND_MISSING, "퍼포먼스");
        }
        if (OBJEKT.matcher(raw).find()) {
            return route(Owner.BEHIND, title, BEHIND_MISSING, "오브젝트");
        }
        if (title.contains("secret")) return secretDestination(raw, title);

        Destination broadcast = broadcastDestination(video, raw, title);
        if (broadcast != null) return broadcast;
        if (title.contains("배지전쟁")) return badgePlacement(video, raw, title);
        if (any(title, "specialvisual", "스페셜클립", "specialclip")) return specialClip(title);
        if (title.contains("응원법")) return route(Owner.CHEER, title, GENERAL);

        String[] series = contentKeywords(title);
        if (series.length > 0) return route(Owner.CONTENTS, title, GENERAL, series);
        Tab named = namedTab(title);
        return named == null ? fallback(title, GENERAL) : infer(named, video);
    }

    private Destination designatedLongForm(Upload video, MediaKeywordChannels.Rule rule) {
        Tab external = owner(Owner.EXTERNAL);
        Destination firstSubsection = Destination.manual();
        Destination externalSubsection = null;
        for (Tab tab : tabs) {
            if (any(tab.label(), SHORTS)) continue;
            if (rule.matches(tab.label())) return infer(tab, video);
            for (Sub sub : tab.subsections()) {
                if (!rule.matches(sub.label())) continue;
                Destination destination = Destination.of(tab.key(), sub.key());
                if (firstSubsection.tab() == null) firstSubsection = destination;
                if (externalSubsection == null && external != null && external.key().equals(tab.key())) {
                    externalSubsection = destination;
                }
            }
        }
        return externalSubsection == null ? firstSubsection : externalSubsection;
    }

    private Destination externalLongForm(Upload video, String raw, String title) {
        String channel = video.channelId();
        if (MediaSubsection.CHAEYEON_CHANNEL.equals(channel)) return external(title, "김채연");
        if (MediaSubsection.HAYEON_CHANNEL.equals(channel)) return external(title, "마법소녀정하연");
        var legacyRule = MediaKeywordChannels.configuredRule(channel);
        if (legacyRule != null) return external(title, legacyRule.keyword());
        if (title.contains("triples의잠을모짜렐라")) return external(title, "모짜렐라");

        Destination broadcast = broadcastDestination(video, raw, title);
        if (broadcast != null) return broadcast;
        if (title.contains("배지전쟁")) return badgePlacement(video, raw, title);
        if (AWARD.matcher(raw).find() && !any(title, "backstage") && !hasBehindKeyword(raw)) {
            return external(title, "시상식");
        }
        return external(title, "기타");
    }

    private Destination external(String title, String name) {
        return within(owner(Owner.EXTERNAL), title, name);
    }

    private Destination broadcastDestination(Upload video, String raw, String title) {
        boolean fancam = MediaTabClassifier.isFancam(raw);
        Tab cam = owner(Owner.FANCAM);
        if (fancam && cam != null) {
            if (video.castSize() == 0) return top(cam);
            return within(cam, title, video.castSize() == 1 ? "개인" : "단체");
        }

        String show = MediaSubsection.musicLabel(video.channelId(), raw);
        if (show != null || MediaTabClassifier.isMusicShow(raw)) {
            Tab music = owner(Owner.MUSIC);
            if (music != null) return show == null ? within(music, title, "기타") : within(music, title, show, "기타");
            return fallback(title, List.of(video.official() ? CONTENTS_OTHER : EXTERNAL_OTHER));
        }
        if (fancam) return video.official() ? fallback(title, GENERAL) : external(title, "기타");
        return null;
    }

    private Destination secretDestination(String raw, String title) {
        Tab secret = owner(Owner.SECRET);
        if (secret == null) return fallback(title, GENERAL);
        var season = SEASON.matcher(raw);
        if (!season.find()) return within(secret, title, "시즌2");
        String name = "시즌" + season.group(1);
        Destination existing = within(secret, title, name);
        if (existing.subsection() != null) return existing;
        boolean present = all.stream().filter(t -> t.key().equals(secret.key()))
                .flatMap(t -> t.subsections().stream()).anyMatch(s -> fold(s.label()).contains(name));
        return present ? existing : new Destination(secret.key(), null, name);
    }

    private Destination badgePlacement(Upload video, String raw, String title) {
        Tab badge = owner(Owner.BADGE);
        if (badge == null) return video.official() ? fallback(title, GENERAL) : external(title, "기타");
        Destination season = badgeDestination(badge, raw);
        return season == null ? infer(badge, video) : season;
    }

    private Destination specialClip(String title) {
        Tab mv = owner(Owner.MV);
        Tab behind = owner(Owner.BEHIND);
        Destination hit = fallback(title, SPECIAL_CLIP);
        if (hit.tab() != null) return hit;
        if (mv != null) return top(mv);
        return behind == null ? fallback(title, GENERAL) : top(behind);
    }

    private Destination behindFallback(boolean signal, String title) {
        return fallback(title, signal ? BEHIND_WITH_SIGNAL : BEHIND_MISSING);
    }

    private Destination route(Owner owner, String title, List<Step> steps, String... names) {
        Tab tab = owner(owner);
        return tab == null ? fallback(title, steps) : within(tab, title, names);
    }

    private Destination fallback(String title, List<Step> steps) {
        for (Step step : steps) {
            Tab tab = owner(step.owner());
            if (tab == null) continue;
            if (step.subsection() == null) return top(tab);
            Destination hit = within(tab, title, step.subsection());
            if (!step.requireSubsection() || hit.subsection() != null) return hit;
        }
        return Destination.manual();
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
            if (fold(sub.label()).equals(name)) return Destination.of(tab.key(), sub.key());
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
            if (label.length() < 3 || any(tab.label(), SHORTS) || tab.label().contains("비하인드")) continue;
            if (compactTitle.contains(label) && label.length() > bestLen) {
                best = tab;
                bestLen = label.length();
            }
        }
        return best;
    }

    /** 규칙 23: 상위 탭만 정해진 영상은 현재 하위 탭 이름과 제목을 맞춰 최대한 채운다. */
    private Destination infer(Tab tab, Upload video) {
        boolean badge = tab.label().contains("배지전쟁");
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
        return best == null ? top(tab) : Destination.of(tab.key(), best.key());
    }

    private static int subsectionScore(String title, String label, Upload video) {
        String compact = compact(label);
        if (compact.length() < 2 || genericSub(compact)) return 0;
        int hit = overlap(title, compact);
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

    /** 비하인드 세부 규칙이 맞으면 하위 탭 부재 시 상위에 둔다. */
    private Destination behindTopic(Tab tab, Upload video, String raw, String title) {
        if (performanceTopic(raw, title)) return within(tab, title, "퍼포먼스");
        if (OBJEKT.matcher(raw).find()) return within(tab, title, "오브젝트");
        if (title.contains("음악방송") || title.contains("음방") || MediaTabClassifier.isMusicShow(raw)
                || MediaSubsection.musicLabel(video.channelId(), raw) != null) {
            return within(tab, title, "음방");
        }
        String compactTitle = compact(title);
        boolean special = behindSpecial(raw, compactTitle);
        boolean event = behindEvent(raw, compactTitle);
        if (special && event) return top(tab);
        if (special) return within(tab, title, "스페셜클립");
        if (event) return within(tab, title, "행사", "해외");
        return infer(tab, video);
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

    private static boolean collaborationShort(String title, String description) {
        if (OtherIdolNames.inTitle(stripLowercaseCommonWords(title))
                || OtherIdolNames.inTitle(stripLowercaseCommonWords(description))) return true;
        String folded = fold(title) + fold(description);
        return folded.contains("님과함께");
    }

    private static String stripLowercaseCommonWords(String text) {
        return text == null || text.isBlank() ? "" : LOWERCASE_COMMON_WORD.matcher(text).replaceAll(" ");
    }

    static String compact(String raw) {
        return NON_LABEL.matcher(fold(raw)).replaceAll("");
    }

    private static boolean genericSub(String compact) {
        for (String name : GENERIC_SUB) if (compact.equals(name)) return true;
        return false;
    }

    private static String[] contentKeywords(String title) {
        if (title.contains("signallive")) return new String[]{"라이브", "라방", "live"};
        for (String name : List.of("주만사", "asssmr", "식탁", "교실", "[song]", "그래비티", "gravity")) {
            if (!title.contains(name)) continue;
            if (name.equals("[song]")) return new String[]{"song"};
            if (any(name, "gravity", "그래비티")) return new String[]{"그래비티", "gravity"};
            return new String[]{name};
        }
        return new String[0];
    }

    private Tab owner(Owner owner) {
        for (String name : owner.names) {
            Tab partial = null;
            for (Tab tab : tabs) {
                if (any(tab.label(), SHORTS) != (owner == Owner.SHORTS)) continue;
                if (tab.label().equals(name)) return tab;
                if (owner != Owner.BEHIND && !name.equals("기타")
                        && partial == null && tab.label().contains(name)) {
                    partial = tab;
                }
            }
            if (partial != null) return partial;
        }
        return null;
    }

    private static Destination top(Tab tab) {
        return tab == null ? Destination.manual() : Destination.of(tab.key(), null);
    }

    private static Destination within(Tab tab, String title, String... names) {
        if (tab == null) return Destination.manual();
        String compactTitle = compact(title);
        for (String name : names) {
            Sub best = null;
            int bestScore = -1;
            for (Sub sub : tab.subsections()) {
                String label = fold(sub.label());
                boolean exact = label.equals(name);
                if (!exact && (name.equals("기타") || !label.contains(name))) continue;
                if (name.equals("챌린지") && label.contains("품앗이")) continue;
                int score = overlap(compactTitle, sub.label());
                if (score > bestScore) {
                    best = sub;
                    bestScore = score;
                }
            }
            if (best != null) return Destination.of(tab.key(), best.key());
        }
        return top(tab);
    }

    private static int overlap(String title, String label) {
        String compactLabel = compact(label);
        if (title.contains(compactLabel)) return compactLabel.length();
        var tokens = LABEL_TOKEN.matcher(label.toLowerCase(Locale.ROOT));
        int hit = 0;
        while (tokens.find()) {
            String token = tokens.group();
            if (!genericSub(token) && title.contains(token)) hit = Math.max(hit, token.length());
        }
        return hit;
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
