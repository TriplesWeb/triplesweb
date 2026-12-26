package com.example.triplesweb.media;

import com.example.triplesweb.media.MediaKeywordPlacement.Destination;
import com.example.triplesweb.media.MediaKeywordPlacement.Sub;
import com.example.triplesweb.media.MediaKeywordPlacement.Tab;
import com.example.triplesweb.media.MediaUploadPlacement.Upload;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MediaUploadPlacementTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 19);
    private static final List<Tab> NAV = List.of(
            tab("a", "MV 모음", "뮤비", "티저", "하라메", "리액션", "스페셜 클립"),
            tab("b", "시그널 모음", "ing~", "WEEKLY"),
            tab("c", "비하인드", "퍼포먼스", "오브젝트", "음방♪", "행사 · 해외", "시구 · 시타", "스페셜 클립"),
            tab("d", "시크릿 베이스", "시즌1", "시즌2", "시즌3"),
            tab("e", "숏츠 & 릴스", "틱톡 미리보기", "챌린지 품앗이", "챌린지", "기타", "비하인드", "미리보기"),
            tab("f", "음악방송 모음", "음중", "뮤뱅", "기타"),
            tab("g", "모든 직캠", "개인", "단체"),
            tab("h", "자컨", "SIGNAL LIVE", "주만사", "운명의 미소녀", "aSSSmr", "( )인의 식탁", "ㅇㅇ교실",
                    "SONG", "그래비티", "기타", "응원법"),
            tab("i", "외부 콘텐츠", "행사 & 시상식", "기타",
                    "13년 차 신인 김채연", "마법소녀 정하연", "나서지유", "모짜렐라"),
            tab("k", "응원법"), tab("l", "배지전쟁", "시즌4", "비하인드", "티저"));
    private final MediaUploadPlacement rules = new MediaUploadPlacement(NAV, List.of(), TODAY);

    private static Tab tab(String key, String label, String... names) {
        return new Tab(key, label, Arrays.stream(names).map(s -> new Sub("key-" + s, s)).toList());
    }

    private static Upload upload(String title, boolean official) {
        return new Upload(title, "", "other", official, false, false, 0);
    }

    @ParameterizedTest
    @ValueSource(strings = {"운명의 미소녀 촬영 Behind | SIGNAL 261027", "운명의 미소녀 EP.2"})
    void destinyOfThePrettyGirlUsesTheConfiguredSubsection(String title) {
        assertThat(rules.place(upload(title, true))).isEqualTo(Destination.of("h", "key-운명의 미소녀"));
        var renamed = new MediaUploadPlacement(List.of(tab("new", "트리플에스 콘텐츠", "특집 운명의 미소녀")),
                List.of(), TODAY);
        assertThat(renamed.place(upload(title, true))).isEqualTo(Destination.of("new", "key-특집 운명의 미소녀"));
    }

    @Test
    void usesDetectedSoloForAnActiveMemberSubsectionWhenTitleHasNoDestination() {
        var placement = new MediaUploadPlacement(
                List.of(new Tab("fancam", "직캠", List.of(new Sub("yeonji", "곽연지")))),
                List.of(), LocalDate.of(2026, 12, 20));
        var upload = new MediaUploadPlacement.Upload("현장 직캠", "#tripleS #연지", "channel",
                false, false, false, 1, "곽연지");
        assertThat(placement.place(upload).subsection()).isEqualTo("yeonji");
    }

    @Test
    void destinyOfThePrettyGirlPreservesFormatPriorityAndFallbacks() {
        String title = "운명의 미소녀 촬영 Behind | SIGNAL 261027";
        assertThat(rules.place(new Upload(title, "", "x", true, true, false, 1)))
                .isEqualTo(Destination.of("e", "key-챌린지"));
        assertThat(rules.place(new Upload(title, "", "x", true, false, true, 1)))
                .isEqualTo(Destination.of("a", "key-뮤비"));
        assertThat(rules.place(upload(title + " Teaser", true))).isEqualTo(Destination.of("a", "key-티저"));
        assertThat(rules.place(upload(title + " Highlight Medley", true))).isEqualTo(Destination.of("a", "key-하라메"));
        assertThat(rules.place(upload(title + " MV Reaction", true))).isEqualTo(Destination.of("a", "key-리액션"));
        assertThat(rules.place(upload("운명의 미소녀 EP.2", false))).isEqualTo(Destination.of("i", "key-기타"));
        assertThat(rules.place(upload("Behind | SIGNAL 261027", true))).isEqualTo(Destination.of("c", null));
        assertThat(rules.place(upload("촬영 | SIGNAL 261027", true))).isEqualTo(Destination.of("b", "key-ing~"));
        var inactive = new MediaUploadPlacement(NAV, List.<Object[]>of(
                new Object[]{"h", "key-운명의 미소녀", TODAY.minusYears(3)},
                new Object[]{"h", "key-기타", TODAY}), TODAY);
        assertThat(inactive.place(upload(title, true))).isEqualTo(Destination.of("h", null));
        var missing = new MediaUploadPlacement(List.of(tab("signal", "시그널", "ing")), List.of(), TODAY);
        assertThat(missing.place(upload(title, true))).isEqualTo(Destination.manual());
    }

    @Test
    void overlappingLongFormKeywordsStayWithinTheWinningParent() {
        var nav = new MediaUploadPlacement(List.of(
                tab("s", "쇼츠", "비하인드", "챌린지", "기타"),
                tab("b", "배지전쟁", "비하인드", "챌린지", "기타", "퍼포먼스", "응원법", "티저"),
                tab("c", "자컨", "기타", "그래비티", "교실"), tab("behind", "비하인드", "퍼포먼스", "행사 · 해외"),
                tab("gravity", "그래비티"), tab("class", "교실"),
                tab("p", "퍼포먼스"), tab("cheer", "응원법"), tab("ch", "챌린지"),
                tab("etc", "기타"), tab("t", "티저")), List.of(), TODAY);
        assertThat(nav.place(upload("배지전쟁 비하인드", true))).isEqualTo(Destination.of("behind", null));
        assertThat(nav.place(upload("Performance 해외 행사 비하인드", true))).isEqualTo(Destination.of("behind", "key-퍼포먼스"));
        assertThat(nav.place(upload("해외 행사 비하인드", true))).isEqualTo(Destination.of("behind", "key-행사 · 해외"));
        assertThat(nav.place(upload("Dance Practice", true))).isEqualTo(Destination.of("behind", "key-퍼포먼스"));
        assertThat(nav.place(upload("응원법", true))).isEqualTo(Destination.of("cheer", null));
        assertThat(nav.place(upload("챌린지", true))).isEqualTo(Destination.of("ch", null));
        assertThat(nav.place(upload("기타", true))).isEqualTo(Destination.of("c", "key-기타"));
        assertThat(nav.place(upload("Gravity", true))).isEqualTo(Destination.of("c", "key-그래비티"));
        assertThat(nav.place(upload("교실", true))).isEqualTo(Destination.of("c", "key-교실"));
        assertThat(nav.place(upload("Teaser 비하인드", true))).isEqualTo(Destination.of("c", "key-기타"));
        assertThat(nav.place(new Upload("챌린지 비하인드", "", "x", true, true, false, 0)))
                .isEqualTo(Destination.of("s", "key-챌린지"));
        assertThat(nav.place(new Upload("기타", "", "x", false, true, false, 0)))
                .isEqualTo(Destination.of("s", "key-기타"));
    }

    @Test
    void inactiveOrShortsOnlyParentsDoNotCaptureLongForms() {
        var nav = new MediaUploadPlacement(List.of(tab("s", "쇼츠 퍼포먼스", "퍼포먼스"),
                tab("c", "자컨", "퍼포먼스"), tab("p", "퍼포먼스")),
                List.<Object[]>of(new Object[]{"p", null, TODAY.minusYears(2)}), TODAY);
        assertThat(nav.place(upload("Dance", true))).isEqualTo(Destination.manual());
        assertThat(nav.place(upload("Dance", false))).isEqualTo(Destination.manual());
    }

    @Test
    void playlistBeatsTeaserAndOfficialMvOnlyLooksInsideTheMvTab() {
        var mv = new Upload("Andless Official MV Teaser", "", "x", true, false, true, 0);
        assertThat(rules.place(mv)).isEqualTo(Destination.of("a", "key-뮤비"));
        assertThat(rules.place(upload("Andless Official MV", true))).isEqualTo(Destination.of("a", "key-뮤비"));
        var renamed = new MediaUploadPlacement(List.of(tab("mv", "MV", "티저"), tab("x", "싱글", "뮤직비디오 모음")),
                List.of(), TODAY);
        assertThat(renamed.place(mv)).isEqualTo(Destination.of("mv", null));
        assertThat(new MediaUploadPlacement(List.of(tab("mv", "MV")), List.of(), TODAY).place(mv))
                .isEqualTo(Destination.of("mv", null));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            Andless preTEASER Highlight |true|a|티저
            tripleS Official Teaser     |false|i|기타
            ASSEMBLE Highlight          |true|a|하라메
            Aura MEDLEY Remix           |true|a|하라메
            트리플에스 medley             |false|i|기타
            M/V 리액션                   |true|a|리액션
            뮤비 reaction                |true|a|리액션
            Dance reaction              |true|c|퍼포먼스
            MV Reaction                 |false|i|기타
            Rising Official Audio       |true|a|스페셜 클립
            Rising remix                |true|a|스페셜 클립
            Rising remix                |false|i|기타
            SIGNAL 261212 Behind        |true|c|
            SIGNAL 261212               |false|i|기타
            어제의 무대 비하인드          |false|i|기타
            Behind the stage            |true|c|
            Andless 음악방송 Behind       |true|c|음방♪
            2026 TMA Behind             |true|c|행사 · 해외
            ANDLESS VCR Behind          |true|c|스페셜 클립
            Official Dance Practice     |true|c|퍼포먼스
            Performance Behind          |true|c|퍼포먼스
            Dance Practice              |false|i|기타
            tripleS 트리플에스 ; Kaede.objekt|true|c|오브젝트
            크리스마스 오브젝트 촬영 현장  |true|c|오브젝트
            Objekt 교환 EVENT            |true|h|기타
            크리스마스 Objekt 촬영        |false|i|기타
            승요의 시구 비하인드          |false|i|기타
            야구장 안타 직관             |true|c|시구 · 시타
            첫 시타 도전                 |true|c|시구 · 시타
            야구장 나들이               |false|i|기타
            Secret Base                 |true|d|시즌2
            SECRET season 3             |true|d|시즌3
            secret season30             |true|d|시즌2
            secret season4              |false|i|기타
            뮤직뱅크 직캠                |false|g|
            Simply KPop                 |false|f|기타
            스튜디오 직캠                |false|g|
            SIGNAL LIVE 261204          |true|h|SIGNAL LIVE
            주만사                      |true|h|주만사
            운명의 미소녀                |true|h|운명의 미소녀
            aSSSmr                      |true|h|aSSSmr
            4인의 식탁                   |true|h|( )인의 식탁
            유연 교실                    |true|h|ㅇㅇ교실
            [SONG] 윤서연                |true|h|SONG
            Gravity                     |true|h|그래비티
            Gravity                     |false|i|기타
            tripleS의 잠을 모짜렐라        |false|i|모짜렐라
            모짜렐라 먹방                 |false|i|기타
            AAA 단독 무대                |false|i|기타
            KGMA BACKSTAGE              |false|i|기타
            2026 가요대제전 비하인드       |false|i|기타
            KCON                        |true|h|기타
            Andless 응원법               |true|k|
            Andless 응원법               |false|i|기타
            """)
    void longForms(String title, boolean official, String tab, String sub) {
        var dest = rules.place(upload(title, official));
        assertThat(dest).isEqualTo(Destination.of(tab, sub == null ? null : "key-" + sub));
    }

    @ParameterizedTest
    @ValueSource(strings = {"awards", "AAA 2028", "AAA2027", "어워즈", "KGMA", "페스티벌", "Festival",
            "가요대축제", "가요대제전", "festa", "MMA", "HMA", "MAMA", "골든디스크", "KCON"})
    void awardShowVersusBackstage(String name) {
        assertThat(rules.place(upload(name + " tripleS", false))).isEqualTo(Destination.of("i", "key-행사 & 시상식"));
        assertThat(rules.place(upload(name + " 비하인드", false))).isEqualTo(Destination.of("i", "key-기타"));
    }

    @Test
    void exactParentAndExistingBadgeSeason() {
        var nav = new MediaUploadPlacement(List.of(tab("behind", "비하인드 모음"), tab("p", "배지전쟁", "비하인드"),
                tab("q", "기타", "응원법")), List.of(), TODAY);
        assertThat(nav.place(upload("배지전쟁 비하인드", true))).isEqualTo(Destination.manual());
        assertThat(nav.place(upload("배지전쟁5 비하인드", true))).isEqualTo(Destination.manual());
        assertThat(rules.place(upload("배지전쟁4 외전 WHO'S MVP", true))).isEqualTo(Destination.of("l", "key-시즌4"));
        assertThat(nav.place(upload("팬 응원법", true))).isEqualTo(Destination.of("q", null));
        assertThat(rules.place(upload("Secret Base Season4", true))).isEqualTo(new Destination("d", null, "시즌4"));
    }

    @Test
    void badgeNumbersUseCanonicalThenLegacyNamesAndNeverGuessAnotherSeason() {
        var nav = new MediaUploadPlacement(List.of(tab("p", "배지 전쟁", "배지전쟁4", "시즌 4", "배지 전쟁 3",
                "시즌1", "배지전쟁5", "시즌6")), List.of(
                new Object[]{"p", "key-시즌6", TODAY.minusYears(2)}, new Object[]{"p", "key-시즌 4", TODAY}), TODAY);
        assertThat(nav.place(upload("배지전쟁4", true))).isEqualTo(Destination.of("p", "key-시즌 4"));
        assertThat(nav.place(upload("배지전쟁 시즌3", false))).isEqualTo(Destination.of("p", "key-배지 전쟁 3"));
        assertThat(nav.place(upload("배지전쟁 Season 5", true))).isEqualTo(Destination.of("p", "key-배지전쟁5"));
        for (String title : List.of("배지전쟁", "배지전쟁7", "배지전쟁 1화", "배지전쟁 시즌2", "배지전쟁 시즌6")) {
            assertThat(nav.place(upload(title, true))).as(title).isEqualTo(Destination.of("p", null));
        }
        assertThat(nav.place(upload("다른 방송 시즌5", true))).isEqualTo(Destination.manual());
        assertThat(rules.place(upload("배지전쟁5", true))).isEqualTo(Destination.of("l", null));
        for (String title : List.of("배지전쟁 2024", "배지전쟁 2025 결승", "배지전쟁 12회", "배지전쟁 EP.5")) {
            assertThat(rules.place(upload(title, true))).as(title).isEqualTo(Destination.of("l", null));
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"배지전쟁 시즌5", "배지 전쟁 | Season 5", "배지전쟁 SEASON5 EP.1"})
    void explicitNewBadgeSeasonOnlyCreatesCanonicalName(String title) {
        assertThat(rules.place(upload(title, true))).isEqualTo(new Destination("l", null, "시즌5"));
    }

    @Test
    void officialShortsStayAtTheTopWhenTheirSubsectionIsMissing() {
        var nav = List.of(tab("x", "Shorts & 릴스", "도우인 챌린지", "릴스 챌린지", "공식 챌린지", "기타", "비하인드"));
        var fresh = new MediaUploadPlacement(nav, List.of(), TODAY);
        var regular = new Upload("비하인드", "", "x", true, true, false, 0);
        var collab = new Upload("님과 함께", "", "x", true, true, false, 0);
        var external = new Upload("공식 챌린지", "", "x", false, true, false, 0);
        assertThat(fresh.place(regular)).isEqualTo(Destination.of("x", "key-공식 챌린지"));
        assertThat(fresh.place(collab)).isEqualTo(Destination.of("x", null));
        assertThat(fresh.place(external)).isEqualTo(Destination.of("x", "key-기타"));
        var dormant = new MediaUploadPlacement(nav, List.of(new Object[]{"x", "key-공식 챌린지", TODAY.minusYears(2)},
                new Object[]{"x", "key-기타", TODAY}), TODAY);
        assertThat(dormant.place(regular)).isEqualTo(Destination.of("x", null));
        assertThat(dormant.place(collab)).isEqualTo(Destination.of("x", null));
        var missing = new MediaUploadPlacement(List.of(tab("x", "쇼츠", "챌린지 품앗이", "비하인드")), List.of(), TODAY);
        assertThat(missing.place(regular)).isEqualTo(Destination.of("x", null));
        assertThat(missing.place(collab)).isEqualTo(Destination.of("x", "key-챌린지 품앗이"));
    }

    @Test
    void platformAndAccountConstrainShortsEvenWithOverlappingKeywords() {
        assertThat(rules.place(new Upload("윤서연 Behind Dance", "Stan your favorite S and get special Objekts.", "x", true, true, false, 1)))
                .isEqualTo(Destination.of("e", "key-챌린지"));
        assertThat(rules.place(new Upload("윤서연 쇼츠", "", "x", true, true, false, 1)))
                .isEqualTo(Destination.of("e", "key-챌린지"));
        assertThat(rules.place(new Upload("공식 쇼츠 일상", "", "x", true, true, false, 0)))
                .isEqualTo(Destination.of("e", "key-챌린지"));
        assertThat(rules.place(new Upload("윤서연", "#아이브", "x", true, true, false, 1)))
                .isEqualTo(Destination.of("e", "key-챌린지 품앗이"));
        assertThat(rules.place(new Upload("#SophiePowers 님과 함께 끝까지 Andless", "", "x", true, true, false, 1)))
                .isEqualTo(Destination.of("e", "key-챌린지 품앗이"));
        assertThat(rules.place(new Upload("with aespa", "", "x", true, true, false, 1)))
                .isEqualTo(Destination.of("e", "key-챌린지 품앗이"));
        assertThat(rules.place(new Upload("once bitten, twice shy ฅ^•ﻌ•^ฅ", "", "x", true, true, false, 0)))
                .isEqualTo(Destination.of("e", "key-챌린지"));
        assertThat(rules.place(new Upload("my favorite vibe, see u soon", "peace and nature", "x", true, true, false, 0)))
                .isEqualTo(Destination.of("e", "key-챌린지"));
        for (var collab : List.of(
                new Upload("with TWICE", "", "x", true, true, false, 1),
                new Upload("once bitten, twice shy #twice", "", "x", true, true, false, 1),
                new Upload("once bitten, twice shy", "#twice", "x", true, true, false, 1),
                new Upload("with @twice", "", "x", true, true, false, 1),
                new Upload("트와이스 챌린지", "", "x", true, true, false, 1))) {
            assertThat(rules.place(collab)).as(collab.title() + " / " + collab.description())
                    .isEqualTo(Destination.of("e", "key-챌린지 품앗이"));
        }
        var shortClip = new Upload("음악중심 윤서연 #IVE", "", MediaSubsection.MUSIC_CORE_CHANNEL, false, true, false, 1);
        assertThat(rules.place(shortClip)).isEqualTo(Destination.of("e", "key-미리보기"));
        var restricted = new MediaUploadPlacement(List.of(tab("z", "쇼츠", "도우인 기타", "인스타 미리보기",
                "틱톡 미리보기", "릴스 미리보기", "챌린지 품앗이")), List.of(), TODAY);
        assertThat(restricted.place(shortClip)).isEqualTo(Destination.of("z", null));
        assertThat(restricted.place(new Upload("윤서연", "", "x", true, true, false, 1))).isEqualTo(Destination.of("z", null));
        assertThat(new MediaUploadPlacement(List.of(tab("shorts", "릴스")), List.of(), TODAY).place(shortClip))
                .isEqualTo(Destination.manual());
    }

    @Test
    void channelOverridesAndCastCounts() {
        for (var entry : java.util.Map.of(MediaSubsection.CHAEYEON_CHANNEL, "13년 차 신인 김채연",
                MediaSubsection.HAYEON_CHANNEL, "마법소녀 정하연", MediaSubsection.NASEOJIYU_CHANNEL, "나서지유").entrySet()) {
            assertThat(rules.place(new Upload("인터뷰", "", entry.getKey(), false, false, false, 0)))
                    .isEqualTo(Destination.of("i", "key-" + entry.getValue()));
            assertThat(rules.place(new Upload("인터뷰", "", entry.getKey(), false, true, false, 1)).tab()).isEqualTo("e");
        }
        assertThat(rules.place(new Upload("[마법소녀 정하연] l 비하인드 EP.6", "", MediaSubsection.HAYEON_CHANNEL, false, false, false, 0)))
                .isEqualTo(Destination.of("i", "key-마법소녀 정하연"));
        assertThat(rules.place(new Upload("무대", "", MediaSubsection.MUSIC_CORE_CHANNEL, false, false, false, 0)))
                .isEqualTo(Destination.of("f", "key-음중"));
        for (int count : List.of(1, 2, 24)) {
            assertThat(rules.place(new Upload("직캠", "", "x", false, false, false, count)))
                    .isEqualTo(Destination.of("g", count == 1 ? "key-개인" : "key-단체"));
        }
    }

    @Test
    void fancamTitleHasPriorityOverBroadcastChannelAndShowName() {
        String solo = "[#최애직캠] 별빛 서아 | 쇼! 음악중심";
        String team = "별빛 단체 직캠 | 뮤직뱅크";
        var channelFancam = new Upload("별빛 직캠", "", MediaSubsection.MUSIC_CORE_CHANNEL, false, false, false, 1);
        assertThat(rules.place(new Upload(solo, "", "x", false, false, false, 1)))
                .isEqualTo(Destination.of("g", "key-개인"));
        assertThat(rules.place(new Upload(team, "", "x", true, false, false, 2)))
                .isEqualTo(Destination.of("g", "key-단체"));
        assertThat(rules.place(channelFancam)).isEqualTo(Destination.of("g", "key-개인"));
        assertThat(rules.place(upload(solo, false))).isEqualTo(Destination.of("g", null));
        assertThat(rules.place(upload("별빛 | 쇼! 음악중심", false))).isEqualTo(Destination.of("f", "key-음중"));

        var dormant = new MediaUploadPlacement(NAV,
                List.<Object[]>of(new Object[]{"g", null, TODAY.minusYears(3)}), TODAY);
        assertThat(dormant.place(channelFancam)).isEqualTo(Destination.of("f", "key-음중"));
        var withoutFancam = new MediaUploadPlacement(NAV.stream().filter(t -> !t.key().equals("g")).toList(),
                List.of(), TODAY);
        assertThat(withoutFancam.place(upload(team, true))).isEqualTo(Destination.of("f", "key-뮤뱅"));
        var withoutEither = new MediaUploadPlacement(NAV.stream()
                .filter(t -> !List.of("f", "g").contains(t.key())).toList(), List.of(), TODAY);
        assertThat(withoutEither.place(channelFancam)).isEqualTo(Destination.of("i", "key-기타"));
        assertThat(withoutEither.place(upload(team, true))).isEqualTo(Destination.of("h", "key-기타"));
    }

    @Test
    void excludesDormantParentsAndChildrenAtBoundaryButNotEmptyOrRecentlyUsedOnes() {
        LocalDate boundary = TODAY.minusYears(2);
        var rules = new MediaUploadPlacement(NAV, List.of(
                new Object[]{"b", null, boundary}, new Object[]{"d", "key-시즌3,key-시즌2", boundary},
                new Object[]{"d", "key-시즌2", boundary.plusDays(1)}), TODAY);
        assertThat(rules.place(upload("SIGNAL 261211", true))).isEqualTo(Destination.of("c", null));
        assertThat(rules.place(upload("secret season3", true))).isEqualTo(Destination.of("d", null));
        assertThat(rules.place(upload("secret", true))).isEqualTo(Destination.of("d", "key-시즌2"));
        assertThat(rules.place(upload("secret season4", true))).isEqualTo(new Destination("d", null, "시즌4"));
    }

    @Test
    void officialPromoDescriptionDoesNotForceObjektAndMissingShortsTabStaysManual() {
        var objektPromo = new Upload("주간 브이로그",
                "Collect limited seasonal Objekt. Stan your favorite S and get special Objekts.",
                "x", true, false, false, 0);
        assertThat(rules.place(objektPromo)).isEqualTo(Destination.of("h", "key-기타"));
        var shortClip = new Upload("윤서연", "", "x", true, true, false, 1);
        assertThat(new MediaUploadPlacement(List.of(tab("h", "자컨", "기타")), List.of(), TODAY).place(shortClip))
                .isEqualTo(Destination.manual());
        assertThat(rules.place(upload("외부 인터뷰 tripleS", false))).isEqualTo(Destination.of("i", "key-기타"));
        assertThat(rules.place(new Upload("SIGNAL LIVE 261204", "", "x", true, false, false, 0)))
                .isEqualTo(Destination.of("h", "key-SIGNAL LIVE"));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            tripleS(트리플에스) ‘Andless’ MV Behind DAY 1 |c|스페셜 클립
            tripleS(트리플에스) ‘Andless’ MV Behind DAY 2 |c|스페셜 클립
            tripleS(트리플에스) ‘Andless’ Photo Behind |c|스페셜 클립
            ＜ANDLESS＞ in Seoul Behind |c|행사 · 해외
            tripleS Come True in Bangkok Behind |c|행사 · 해외
            tripleS 2025 SEASON'S GREETINGS Behind |c|행사 · 해외
            2026 TMA Behind SIGNAL 261110 |c|행사 · 해외
            운명의 미소녀 촬영 Behind SIGNAL 261027 |h|운명의 미소녀
            Baby Flower 음악방송 Behind SIGNAL 260723 |c|음방♪
            tripleS(트리플에스) ‘Andless’ Jacket Behind |c|스페셜 클립
            tripleS(트리플에스) 'Andless' Album Photo Behind |c|스페셜 클립
            tripleS(트리플에스) ‘Andless’ MV 촬영 비하인드 |c|스페셜 클립
            tripleS 트리플에스 ‘Andless’ Concept Photo 비하인드 |c|스페셜 클립
            tripleS 월드투어 in Bangkok Behind |c|행사 · 해외
            tripleS 해외 일정 비하인드 in Paris |c|행사 · 해외
            tripleS(트리플에스) 팬미팅 비하인드 |c|행사 · 해외
            GongYuBin x ALL MY THINGS 첫 번째 팬사인회 BEHIND |c|행사 · 해외
            """)
    void behindTitlesFillSpecialClipOrEventSubs(String title, String tab, String sub) {
        assertThat(rules.place(upload(title, true))).isEqualTo(Destination.of(tab, "key-" + sub));
    }

    @Test
    void behindBeatsSignalOnlyWhenExactBehindTabIsActive() {
        assertThat(rules.place(upload("Behind | SIGNAL 261027", true))).isEqualTo(Destination.of("c", null));
        assertThat(rules.place(upload("SIGNAL 261027", true))).isEqualTo(Destination.of("b", "key-ing~"));
        var noBehind = new MediaUploadPlacement(List.of(
                tab("b", "시그널 모음", "ing~"), tab("h", "자컨", "기타")), List.of(), TODAY);
        assertThat(noBehind.place(upload("Behind | SIGNAL 261027", true))).isEqualTo(Destination.of("b", "key-ing~"));
        var dormant = new MediaUploadPlacement(NAV, List.<Object[]>of(
                new Object[]{"c", null, TODAY.minusYears(2)}), TODAY);
        assertThat(dormant.place(upload("Behind | SIGNAL 261027", true))).isEqualTo(Destination.of("b", "key-ing~"));
        assertThat(rules.place(new Upload("윤서연 Behind | SIGNAL 261027", "", "x", true, true, false, 1)))
                .isEqualTo(Destination.of("e", "key-챌린지"));
        assertThat(rules.place(upload("Teaser Behind", true))).isEqualTo(Destination.of("a", "key-티저"));
        assertThat(rules.place(upload("Highlight Behind", true))).isEqualTo(Destination.of("a", "key-하라메"));
        assertThat(rules.place(new Upload("Andless Official MV Behind", "", "x", true, false, true, 0)))
                .isEqualTo(Destination.of("a", "key-뮤비"));
        assertThat(rules.place(upload("Rising Official Audio Behind", true))).isEqualTo(Destination.of("a", "key-스페셜 클립"));
    }

    @Test
    void behindSubsectionKeepsPriorityAndLeavesAmbiguousTitlesEmpty() {
        assertThat(rules.place(upload("Official Performance Stage @ANDLESS in LA", true)))
                .isEqualTo(Destination.of("c", "key-퍼포먼스"));
        assertThat(rules.place(upload("Performance in LA", true))).isEqualTo(Destination.of("c", "key-퍼포먼스"));
        assertThat(rules.place(upload("Andless 음악방송 Behind", true))).isEqualTo(Destination.of("c", "key-음방♪"));
        assertThat(rules.place(upload("Objekt 촬영 현장 Behind", true))).isEqualTo(Destination.of("c", "key-오브젝트"));
        assertThat(rules.place(upload("첫 시구 Behind", true))).isEqualTo(Destination.of("c", "key-시구 · 시타"));
        assertThat(rules.place(upload("Behind the stage", true))).isEqualTo(Destination.of("c", null));
        assertThat(rules.place(upload("Andless MV in Seoul Behind", true))).isEqualTo(Destination.of("c", null));
        var noSubs = new MediaUploadPlacement(List.of(tab("c", "비하인드"), tab("b", "시그널 모음", "ing~")),
                List.of(), TODAY);
        assertThat(noSubs.place(upload("Andless MV Behind", true))).isEqualTo(Destination.of("c", null));
        var dormantSpecial = new MediaUploadPlacement(NAV, List.<Object[]>of(
                new Object[]{"c", "key-스페셜 클립", TODAY.minusYears(2)},
                new Object[]{"c", "key-퍼포먼스", TODAY}), TODAY);
        assertThat(dormantSpecial.place(upload("Andless MV Behind", true))).isEqualTo(Destination.of("c", null));
        assertThat(dormantSpecial.place(upload("Andless Photo Behind", true))).isEqualTo(Destination.of("c", null));
        assertThat(rules.place(upload("서울 접수하고 세계로 출발합니다🛫 | ＜ANDLESS＞ in Seoul Behind", true)))
                .isEqualTo(Destination.of("c", "key-행사 · 해외"));
        assertThat(rules.place(upload("2026 TMA Behind | SIGNAL 261110", true)))
                .isEqualTo(Destination.of("c", "key-행사 · 해외"));
        var withoutDestinySubtab = new MediaUploadPlacement(NAV, List.<Object[]>of(
                new Object[]{"h", "key-운명의 미소녀", TODAY.minusYears(3)},
                new Object[]{"h", "key-기타", TODAY}), TODAY);
        assertThat(withoutDestinySubtab.place(upload("되고파 너의 하연 | 운명의 미소녀 촬영 Behind | SIGNAL 261027", true)))
                .isEqualTo(Destination.of("h", null));
        assertThat(rules.place(upload("‘Baby Flower’ 음악방송 Behind | SIGNAL 260723", true)))
                .isEqualTo(Destination.of("c", "key-음방♪"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "우리가 누구? 렉스 렉스 Rolex😎 | EN JP CN | 'Rolex' Perfomance Video Behind",
            "tripleS 24인의 서사는 매일매일 업데이트! | EN JP CN |  '24' Perfomance Video Behind",
            "Performence Behind",
            "Perfromance Video Behind",
            "Performace Behind",
            "안무 연습 비하인드",
            "tripleS(트리플에스) 안무 연습 비하인드",
            "연습실 Behind",
            "댄스 프랙티스 비하인드"
    })
    void performanceTyposAndKoreanPracticeFillBehindPerformance(String title) {
        assertThat(rules.place(upload(title, true))).isEqualTo(Destination.of("c", "key-퍼포먼스"));
    }

    @Test
    void koreanPracticeWithoutBehindGoesToPerformanceOnlyWithDanceContext() {
        assertThat(rules.place(upload("안무 연습", true))).isEqualTo(Destination.of("c", "key-퍼포먼스"));
        assertThat(rules.place(upload("댄스 프랙티스", true))).isEqualTo(Destination.of("c", "key-퍼포먼스"));
        assertThat(rules.place(upload("연습 영상 Dance", true))).isEqualTo(Destination.of("c", "key-퍼포먼스"));
        assertThat(rules.place(upload("Perfomance Video", true))).isEqualTo(Destination.of("c", "key-퍼포먼스"));
    }

    @Test
    void stageNameBehindIsNotABehindKeywordAndSignalStaysSignal() {
        assertThat(rules.place(upload("서아와 지연의 예명 비하인드! | EN JP CN | SIGNAL 240408", true)))
                .isEqualTo(Destination.of("b", "key-ing~"));
        assertThat(rules.place(upload("예명 비하인드 | SIGNAL 240408", true)))
                .isEqualTo(Destination.of("b", "key-ing~"));
        assertThat(rules.place(upload("예명 비하인드", true))).isEqualTo(Destination.of("h", "key-기타"));
        assertThat(rules.place(upload("예명 비하인드", false))).isEqualTo(Destination.of("i", "key-기타"));
        assertThat(rules.place(upload("Behind | SIGNAL 261027", true))).isEqualTo(Destination.of("c", null));
        assertThat(rules.place(upload("연습량 채우겠습니다 | SIGNAL 220712", true)))
                .isEqualTo(Destination.of("b", "key-ing~"));
        assertThat(rules.place(upload("연습량 채우겠습니다", true))).isEqualTo(Destination.of("h", "key-기타"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"perfume Behind", "performer Behind", "performing Behind", "Perfect Moment Behind",
            "xPerfomanceVideo Behind", "formance Behind"})
    void unrelatedPerformanceLookalikesDoNotFillPerformance(String title) {
        assertThat(rules.place(upload(title, true))).isEqualTo(Destination.of("c", null));
    }

    @Test
    void shortsIgnoreBehindPerformanceAndPracticeKeywords() {
        assertThat(rules.place(new Upload("'Rolex' Perfomance Video Behind", "", "x", true, true, false, 1)))
                .isEqualTo(Destination.of("e", "key-챌린지"));
        assertThat(rules.place(new Upload("안무 연습 비하인드", "", "x", true, true, false, 0)))
                .isEqualTo(Destination.of("e", "key-챌린지"));
        assertThat(rules.place(new Upload("서아와 지연의 예명 비하인드! | SIGNAL 240408", "", "x", true, true, false, 1)))
                .isEqualTo(Destination.of("e", "key-챌린지"));
        assertThat(rules.place(new Upload("윤서연 Behind Dance", "Stan your favorite S and get special Objekts.",
                "x", true, true, false, 1))).isEqualTo(Destination.of("e", "key-챌린지"));
    }
}
