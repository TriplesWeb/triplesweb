package com.example.triplesweb.media;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MediaKeywordPlacementTest {
    private static final String OFFICIAL = "UCJnL-TBcsYrF2SLs7tmiC8Q";
    private static final String CHAEYEON = "UC6vdeY4HiiAIBsb4JpYex3Q";

    @Test
    void shortsStayOnTheShortsTabAndPickTheCloserSubtab() {
        var dest = MediaKeywordPlacement.place(facts("코토네 챌린지", "other", false, true), defaults());
        assertThat(dest.tab()).isEqualTo("shorts");
        assertThat(dest.subsection()).isEqualTo("challenge");
    }

    @Test
    void mvEndingTitlesUseTheExactMusicVideoTabBeforeALooserTitle() {
        List<MediaKeywordPlacement.Tab> tabs = List.of(
                tab("mv", "뮤비", sub("clip", "스페셜 클립")),
                tab("extra", "뮤비 모음"));
        var dest = MediaKeywordPlacement.place(facts("Rising MV", OFFICIAL, true, false), tabs);
        assertThat(dest.tab()).isEqualTo("mv");
    }

    @Test
    void twoMusicVideoTabsFollowTheTitleOverlap() {
        List<MediaKeywordPlacement.Tab> tabs = List.of(
                tab("stage", "뮤비 무대"),
                tab("dance", "뮤비 안무"));
        var dest = MediaKeywordPlacement.place(facts("안무 뮤비 MV", OFFICIAL, true, false), tabs);
        assertThat(dest.tab()).isEqualTo("dance");
    }

    @Test
    void missingMusicVideoKeywordLeavesTheVideoUnassigned() {
        var dest = MediaKeywordPlacement.place(facts("Rising MV", OFFICIAL, true, false),
                List.of(tab("behind", "비하인드")));
        assertThat(dest.tab()).isNull();
    }

    @Test
    void officialBehindPerformanceAndSpecialClipUseTheirKeywords() {
        assertThat(MediaKeywordPlacement.place(facts("Behind the scenes", OFFICIAL, true, false), defaults()).tab())
                .isEqualTo("behind");
        assertThat(MediaKeywordPlacement.place(facts("Dance practice", OFFICIAL, true, false),
                List.of(tab("perf", "퍼포먼스"))).tab()).isEqualTo("perf");
        assertThat(MediaKeywordPlacement.place(facts("Special Clip", OFFICIAL, true, false),
                List.of(tab("clip", "스페셜 클립"))).tab()).isEqualTo("clip");
    }

    @Test
    void musicShowAccountsUseShowSubtabsAndOtherUploadersUseEtc() {
        var bank = MediaKeywordPlacement.place(
                facts("Rising", MediaSubsection.MUSIC_BANK_CHANNEL, false, false), defaults());
        assertThat(bank.tab()).isEqualTo("music");
        assertThat(bank.subsection()).isEqualTo("musicbank");
        var other = MediaKeywordPlacement.place(facts("뮤직뱅크 컴백 무대", "UCfan", false, false), defaults());
        assertThat(other.tab()).isEqualTo("music");
        assertThat(other.subsection()).isEqualTo("other");
    }

    @Test
    void fancamUsesSoloOnlyWhenThatSubtabExists() {
        var solo = MediaKeywordPlacement.place(facts("윤서연 직캠", "UCfan", false, false), defaults());
        assertThat(solo.tab()).isEqualTo("fancam");
        assertThat(solo.subsection()).isEqualTo("solo");
        var face = MediaKeywordPlacement.place(facts("윤서연 페이스캠", "UCfan", false, false),
                List.of(tab("fancam", "직캠", sub("face", "페이스캠"), sub("solo", "개인"))));
        assertThat(face.subsection()).isEqualTo("face");
        var missing = MediaKeywordPlacement.place(facts("윤서연 직캠", "UCfan", false, false), List.of(tab("mv", "뮤비")));
        assertThat(missing.tab()).isNull();
    }

    @Test
    void chaeyeonAndBadgeWarAndNewBadgeSeason() {
        var chaeyeon = MediaKeywordPlacement.place(facts("브이로그", CHAEYEON, false, false),
                List.of(tab("external", "외부 콘텐츠", sub("years", "13년차 김채연"))));
        assertThat(chaeyeon.subsection()).isEqualTo("years");
        var badge = MediaKeywordPlacement.place(facts("배지전쟁 예고", "UCfan", false, false),
                List.of(tab("external", "외부 콘텐츠", sub("badge", "배지전쟁"))));
        assertThat(badge.subsection()).isEqualTo("badge");
        var season = MediaKeywordPlacement.place(facts("배지전쟁5 예고", "UCfan", false, false),
                List.of(tab("external", "외부 콘텐츠", sub("badge", "배지전쟁"))));
        assertThat(season.tab()).isEqualTo("external");
        assertThat(season.newSubsectionLabel()).isEqualTo("배지전쟁5");
    }

    @Test
    void liveSecretSignalAndCheerFollowKeywords() {
        assertThat(MediaKeywordPlacement.place(facts("SIGNAL LIVE", OFFICIAL, true, false), defaults()).subsection())
                .isEqualTo("live");
        assertThat(MediaKeywordPlacement.place(facts("시크릿베이스 시즌 2", OFFICIAL, true, false), defaults()).tab())
                .isEqualTo("secret");
        assertThat(MediaKeywordPlacement.place(facts("시크릿베이스 시즌 2", OFFICIAL, true, false), defaults()).subsection())
                .isEqualTo("s2");
        var signal = MediaKeywordPlacement.place(
                facts("SIGNAL", OFFICIAL, true, false, LocalDate.of(2024, 6, 1)), defaults());
        assertThat(signal.tab()).isEqualTo("signal");
        assertThat(signal.subsection()).isEqualTo("debut24");
        assertThat(MediaKeywordPlacement.place(facts("응원법", OFFICIAL, true, false),
                List.of(tab("cheer", "응원법"))).tab()).isEqualTo("cheer");
        assertThat(MediaKeywordPlacement.place(facts("응원법", OFFICIAL, true, false), defaults()).tab()).isNull();
    }

    @Test
    void teaserHighlightReactionAwardsSeriesGravityAndLeftovers() {
        assertThat(MediaKeywordPlacement.place(facts("Teaser", OFFICIAL, true, false), defaults()).subsection())
                .isEqualTo("teaser");
        assertThat(MediaKeywordPlacement.place(facts("Highlight Medley", OFFICIAL, true, false),
                List.of(tab("contents", "기타 콘텐츠", sub("hl", "하라메")))).subsection()).isEqualTo("hl");
        assertThat(MediaKeywordPlacement.place(facts("MV Reaction", OFFICIAL, true, false),
                List.of(tab("react", "리액션"))).tab()).isEqualTo("react");
        assertThat(MediaKeywordPlacement.place(facts("MV Reaction", OFFICIAL, true, false), defaults()).tab()).isNull();
        assertThat(MediaKeywordPlacement.place(facts("AAA 2027", OFFICIAL, true, false),
                List.of(tab("award", "시상식"))).tab()).isEqualTo("award");
        assertThat(MediaKeywordPlacement.place(facts("AAA 2027 비하인드", OFFICIAL, true, false), defaults()).tab())
                .isEqualTo("contents");
        assertThat(MediaKeywordPlacement.place(facts("주만사", OFFICIAL, true, false),
                List.of(tab("contents", "기타 콘텐츠"), tab("series", "주만사"))).tab()).isEqualTo("series");
        assertThat(MediaKeywordPlacement.place(facts("Gravity", OFFICIAL, true, false),
                List.of(tab("grav", "그래비티"))).tab()).isEqualTo("grav");
        var officialLeft = MediaKeywordPlacement.place(facts("평범한 영상", OFFICIAL, true, false), defaults());
        assertThat(officialLeft.tab()).isEqualTo("contents");
        assertThat(officialLeft.subsection()).isEqualTo("other");
        var outside = MediaKeywordPlacement.place(facts("평범한 영상", "UCfan", false, false), defaults());
        assertThat(outside.tab()).isEqualTo("external");
        assertThat(outside.subsection()).isNull();
    }

    @Test
    void parentKeywordBeatsChildEvenIfChildIsAnExactMatch() {
        var tabs = List.of(tab("p", "퍼포먼스 모음"), tab("b", "비하인드"),
                tab("other", "기타", sub("perf", "퍼포먼스"), sub("behind", "비하인드")));
        assertThat(MediaKeywordPlacement.place(facts("Dance practice", OFFICIAL, true, false), tabs).tab()).isEqualTo("p");
        assertThat(MediaKeywordPlacement.place(facts("비하인드", OFFICIAL, true, false), tabs).tab()).isEqualTo("b");
    }

    @Test
    void duplicateKeywordTitlesPreferTheCloserLabel() {
        List<MediaKeywordPlacement.Tab> tabs = List.of(
                tab("a", "티저 모음"),
                tab("b", "티저 하이라이트"));
        var dest = MediaKeywordPlacement.place(facts("하이라이트 티저", OFFICIAL, true, false), tabs);
        assertThat(dest.tab()).isEqualTo("b");
    }

    @Test
    void firstRuleDoesNotFallThroughAndMvSubsectionsStayInsideMv() {
        var tabs = List.of(tab("mv", "MV", sub("clip", "클립"), sub("dance", "안무")),
                tab("other", "기타", sub("teaser", "티저")));
        assertThat(MediaKeywordPlacement.place(facts("티저", OFFICIAL, true, true), tabs).tab()).isNull();
        assertThat(MediaKeywordPlacement.place(facts("(티저) MV", OFFICIAL, true, false), tabs).subsection()).isEqualTo("clip");
        assertThat(MediaKeywordPlacement.place(facts("(안무) M/V", OFFICIAL, true, false), tabs).subsection()).isEqualTo("dance");
        assertThat(MediaKeywordPlacement.place(facts("시상식 백스테이지", OFFICIAL, true, false), tabs).tab()).isEqualTo("other");
    }

    @Test
    void koreanTitlesPickPerformanceBehindHighlightAndGravity() {
        var tabs = List.of(tab("p", "퍼포먼스", sub("practice", "연습")), tab("b", "비하인드", sub("tour", "투어")),
                tab("hl", "하라메"), tab("g", "그래비티"));
        assertThat(MediaKeywordPlacement.place(facts("안무 연습", OFFICIAL, true, false), tabs).subsection()).isEqualTo("practice");
        assertThat(MediaKeywordPlacement.place(facts("투어 비하인드", OFFICIAL, true, false), tabs).subsection()).isEqualTo("tour");
        assertThat(MediaKeywordPlacement.place(facts("하이라이트 메들리", OFFICIAL, true, false), tabs).tab()).isEqualTo("hl");
        assertThat(MediaKeywordPlacement.place(facts("그래비티", OFFICIAL, true, false), tabs).tab()).isEqualTo("g");
    }

    private static MediaKeywordPlacement.Facts facts(String title, String channel, boolean official, boolean shorts) {
        return facts(title, channel, official, shorts, null);
    }

    private static MediaKeywordPlacement.Facts facts(String title, String channel, boolean official, boolean shorts,
                                                      LocalDate published) {
        return new MediaKeywordPlacement.Facts(title, channel, official, shorts, published);
    }

    private static List<MediaKeywordPlacement.Tab> defaults() {
        return List.of(
                tab("mv", "MV"),
                tab("signal", "SIGNAL",
                        sub("gapyeong", "가평 HAUS"), sub("tokyo", "도쿄 HAUS"),
                        sub("seongsu", "성수/여의도/남산"), sub("allHaus", "모두 HAUS"),
                        sub("debut24", "24명 데뷔 이후")),
                tab("behind", "비하인드"),
                tab("secret", "시크릿베이스", sub("s1", "시즌1"), sub("s2", "시즌2")),
                tab("shorts", "Shorts & 릴스",
                        sub("collaboration", "챌린지 품앗이"), sub("challenge", "챌린지"),
                        sub("signal-preview", "시그널 미리보기")),
                tab("music", "음방",
                        sub("theshow", "더쇼"), sub("showchamp", "쇼챔"), sub("mcountdown", "엠카"),
                        sub("musicbank", "뮤뱅"), sub("musiccore", "음중"), sub("inkigayo", "인가"),
                        sub("other", "기타")),
                tab("fancam", "직캠", sub("group", "단체"), sub("solo", "개인")),
                tab("contents", "기타 콘텐츠",
                        sub("teaser", "티저"), sub("clip", "클립"), sub("live", "라이브"),
                        sub("cover", "커버곡"), sub("other", "기타")),
                tab("external", "외부 콘텐츠",
                        sub("chaeyeon", "채연 유튜브"), sub("badge", "배지전쟁"),
                        sub("hayeon", "하연 유튜브"), sub("guest", "게스트")));
    }

    private static MediaKeywordPlacement.Tab tab(String key, String label, MediaKeywordPlacement.Sub... subs) {
        return new MediaKeywordPlacement.Tab(key, label, List.of(subs));
    }

    private static MediaKeywordPlacement.Sub sub(String key, String label) {
        return new MediaKeywordPlacement.Sub(key, label);
    }
}
