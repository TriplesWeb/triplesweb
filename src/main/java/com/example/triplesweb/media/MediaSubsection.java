package com.example.triplesweb.media;

import com.example.triplesweb.util.MemberPortraitOptions;

import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 시크릿베이스·직캠·외부 콘텐츠·기타 콘텐츠·음방의 속탭.
 * 저장된 탭은 바꾸지 않고, 제목과 업로드 채널로 목록에서 가른다.
 */
public final class MediaSubsection {
    public static final long POPULAR_MIN_VIEWS = 50_000L;
    public static final String CHAEYEON_CHANNEL = "UC6vdeY4HiiAIBsb4JpYex3Q";
    public static final String NASEOJIYU_CHANNEL = "UCA2zudJ5hzqL_vW53YmpKoQ";
    public static final String HAYEON_CHANNEL = "UCoK8D7IDRkrD9h7Px5zaPlQ";
    /** @thekpop 더쇼 */
    public static final String THE_SHOW_CHANNEL = "UCoRXPcv8XK5fAplLbk9PTww";
    /** @ALLTHEKPOP 쇼챔 */
    public static final String SHOW_CHAMP_CHANNEL = "UCPde4guD9yFBRzkxk2PatoA";
    /** @Mnet 엠카 */
    public static final String MCOUNTDOWN_CHANNEL = "UCbD8EppRX3ZwJSou-TVo90A";
    /** @KBSKpop 뮤뱅 */
    public static final String MUSIC_BANK_CHANNEL = "UCeLPm9yH_a_QH8n6445G-Ow";
    /** @MBCkpop 음중 */
    public static final String MUSIC_CORE_CHANNEL = "UCe52oeb7Xv_KaJsEzcKXJJg";
    /** @SBSKPOP 인가 */
    public static final String INKIGAYO_CHANNEL = "UCS_hnpJLQTvBkqALgapi_4g";

    private static final Pattern SEASON_TWO = Pattern.compile("season\\s*2|시즌\\s*2", Pattern.CASE_INSENSITIVE);

    private MediaSubsection() {}

    public record Choice(String key, String label) {}

    public static boolean supported(String tab) {
        return "secret".equals(tab) || "fancam".equals(tab) || "external".equals(tab)
                || "contents".equals(tab) || "music".equals(tab);
    }

    public static String groupLabel(String tab) {
        return switch (tab) {
            case "secret" -> "시크릿베이스 시즌";
            case "fancam" -> "직캠 분류";
            case "external" -> "외부 콘텐츠 분류";
            case "contents" -> "기타 콘텐츠 분류";
            case "music" -> "음방 방송";
            default -> "하위 분류";
        };
    }

    public static List<Choice> choices(String tab) {
        return switch (tab) {
            case "secret" -> List.of(new Choice("s1", "시즌1"), new Choice("s2", "시즌2"));
            case "fancam" -> List.of(new Choice("group", "단체"), new Choice("solo", "개인"));
            case "external" -> List.of(
                    new Choice("chaeyeon", "채연 유튜브"),
                    new Choice("badge", "배지전쟁"),
                    new Choice("hayeon", "하연 유튜브"),
                    new Choice("guest", "게스트"));
            case "contents" -> List.of(
                    new Choice("teaser", "티저"),
                    new Choice("clip", "클립"),
                    new Choice("live", "라이브"),
                    new Choice("cover", "커버곡"),
                    new Choice("other", "기타"));
            case "music" -> List.of(
                    new Choice("theshow", "더쇼"),
                    new Choice("showchamp", "쇼챔"),
                    new Choice("mcountdown", "엠카"),
                    new Choice("musicbank", "뮤뱅"),
                    new Choice("musiccore", "음중"),
                    new Choice("inkigayo", "인가"),
                    new Choice("other", "기타"));
            default -> List.of();
        };
    }

    /** 알 수 없는 값과 전체는 null. */
    public static String normalize(String tab, String raw) {
        if (raw == null || raw.isBlank() || !supported(tab)) return null;
        String key = raw.trim();
        for (Choice choice : choices(tab)) {
            if (choice.key().equals(key)) return key;
        }
        return null;
    }

    public static boolean matches(String tab, String sub, String title, String channelId) {
        return matches(tab, sub, title, channelId, null);
    }

    public static boolean matches(String tab, String sub, String title, String channelId, String stored) {
        if (sub == null || sub.isBlank()) return true;
        return sub.equals(effectiveKey(tab, title, channelId, stored));
    }

    /** 저장할 속탭. 전체·자동·알 수 없는 값은 null. */
    public static String storedKey(String tab, String raw) {
        if ("signal".equals(tab)) {
            MediaSignalEra era = MediaSignalEra.fromKey(raw);
            return era == null ? null : era.getKey();
        }
        if ("shorts".equals(tab)) {
            MediaShortsCategory category = MediaShortsCategory.fromKey(raw);
            return category == null ? null : category.getKey();
        }
        return normalize(tab, raw);
    }

    public static String effectiveKey(String tab, String title, String channelId, String stored) {
        if ("signal".equals(tab)) {
            MediaSignalEra pinned = MediaSignalEra.fromKey(stored);
            if (pinned != null) return pinned.getKey();
            MediaSignalEra era = MediaSignalEra.from(null, title);
            return era == null ? "" : era.getKey();
        }
        String pinned = normalize(tab, stored);
        if (pinned != null) return pinned;
        return keyFor(tab, title, channelId);
    }

    /** 저장된 속탭이 없는 영상을 제목·채널·날짜로 가른다. 기준이 없으면 null. */
    public static String automaticKey(String tab, String title, String channelId, LocalDate publishedOn) {
        if ("signal".equals(tab)) {
            String day = publishedOn == null ? null : publishedOn.toString();
            MediaSignalEra era = MediaSignalEra.from(day, title);
            return era == null ? null : era.getKey();
        }
        if ("shorts".equals(tab)) {
            MediaShortsCategory category = MediaShortsCategory.fromVideo(title, channelId);
            return category == null ? null : category.getKey();
        }
        String key = keyFor(tab, title, channelId);
        return key == null || key.isBlank() ? null : key;
    }

    public static String keyFor(String tab, String title, String channelId) {
        return switch (tab) {
            case "secret" -> seasonTwo(title) ? "s2" : "s1";
            case "fancam" -> fancamKey(title);
            case "external" -> externalKey(title, channelId);
            case "contents" -> contentsKey(title);
            case "music" -> musicKey(channelId, title);
            default -> "";
        };
    }

    /** 채널·제목 판정만 공유한다. 실제 속탭 키는 현재 이름으로 찾는다. */
    static String musicLabel(String channelId, String title) {
        String show = musicKey(channelId, title);
        if ("other".equals(show)) return null;
        return choices("music").stream().filter(c -> c.key().equals(show)).map(Choice::label).findFirst().orElse(null);
    }

    private static String musicKey(String channelId, String title) {
        if (sameChannel(channelId, THE_SHOW_CHANNEL)) return "theshow";
        if (sameChannel(channelId, SHOW_CHAMP_CHANNEL)) return "showchamp";
        if (sameChannel(channelId, MCOUNTDOWN_CHANNEL)) return "mcountdown";
        if (sameChannel(channelId, MUSIC_BANK_CHANNEL)) return "musicbank";
        if (sameChannel(channelId, MUSIC_CORE_CHANNEL)) return "musiccore";
        if (sameChannel(channelId, INKIGAYO_CHANNEL)) return "inkigayo";
        return musicKeyFromTitle(title);
    }

    /** 채널 ID가 없을 때 제목의 방송명으로 속탭을 정한다. */
    private static String musicKeyFromTitle(String title) {
        if (title == null || title.isBlank()) return "other";
        String compact = title.toUpperCase(Locale.ROOT).replaceAll("[^0-9A-Z가-힣]", "");
        if (title.contains("뮤직뱅크") || compact.contains("MUSICBANK")) return "musicbank";
        if (title.contains("인기가요") || compact.contains("INKIGAYO")) return "inkigayo";
        if (title.contains("음악중심") || compact.contains("MUSICCORE")) return "musiccore";
        if (title.contains("엠카운트다운") || compact.contains("MCOUNTDOWN")) return "mcountdown";
        if (title.contains("쇼챔피언") || compact.contains("SHOWCHAMPION")) return "showchamp";
        if (title.contains("더쇼") || compact.contains("THESHOW")) return "theshow";
        return "other";
    }

    public static boolean isMemberChannel(String channelId) {
        return memberKey(channelId) != null;
    }

    /** 채연·하연 유튜브 계정이면 그 속탭 키. 제목과 관계없이 채널만 본다. */
    public static String memberKey(String channelId) {
        if (sameChannel(channelId, CHAEYEON_CHANNEL)) return "chaeyeon";
        if (sameChannel(channelId, HAYEON_CHANNEL)) return "hayeon";
        return null;
    }

    public static boolean notable(String title, String description, Long views) {
        if (views == null || views < POPULAR_MIN_VIEWS) return false;
        return notableContent(title, description);
    }

    /**
     * 트리플에스를 언급하고 팬메이드·다른 가수 영상이 아니다.
     * 저장된 조회수나 이번 조회수 중 큰 값이 5만 이상이면 나무위키에 없어도 유지한다.
     * 조회수가 낮아진 값으로 이미 덮인 뒤에는 일반 정리 규칙을 따른다.
     */
    public static boolean keepNotable(String title, String description, Long storedViews, Long liveViews) {
        if (!notableContent(title, description)) return false;
        long stored = storedViews == null ? 0L : storedViews;
        long live = liveViews == null ? 0L : liveViews;
        return Math.max(stored, live) >= POPULAR_MIN_VIEWS;
    }

    public static boolean notableContent(String title, String description) {
        if (!MediaHashtags.mentionsTripleS(title, description)) return false;
        if (MediaHashtags.looksFanMade(title, description)) return false;
        return !MediaHashtags.overlapsOtherKpopAct(title, description);
    }

    static boolean seasonTwo(String title) {
        return title != null && SEASON_TWO.matcher(title).find();
    }

    private static String fancamKey(String title) {
        if (title != null && title.contains("단체")) return "group";
        return MemberPortraitOptions.distinctMemberCount(title) == 1 ? "solo" : "group";
    }

    private static String externalKey(String title, String channelId) {
        String member = memberKey(channelId);
        if (member != null) return member;
        if (title != null && title.contains("배지전쟁")) return "badge";
        return "guest";
    }

    private static String contentsKey(String title) {
        if (title == null || title.isBlank()) return "other";
        String upper = title.toUpperCase(Locale.ROOT);
        String compact = upper.replace(" ", "").replace("-", "");
        if (compact.contains("SIGNALLIVE") || title.contains("시그널 라이브") || compact.contains("시그널라이브")) {
            return "live";
        }
        if (upper.contains("[SONG]")) return "cover";
        if (upper.contains("TEASER") || compact.contains("HIGHLIGHTMEDLEY")) return "teaser";
        if (upper.contains("CLIP")) return "clip";
        return "other";
    }

    private static boolean sameChannel(String channelId, String expected) {
        return channelId != null && expected.equalsIgnoreCase(channelId.trim());
    }
}
