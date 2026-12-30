package com.example.triplesweb.media;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.util.MemberPortraitOptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MediaCastDetectorTest {
    private static final LocalDate DATE = LocalDate.of(2026, 12, 20);
    private static final String PROMOTION = """
            tripleS
            Aura - ＜Dream Drip＞
            2026.12.11 6PM KST
            Pre-save
            🔗 bit.ly/49DWMLN
            #tripleS #tripleS_msnz #tripleS_Aura
            """;
    private static final List<String> AURA = List.of("윤서연", "주빈", "박시온", "서아");
    private static final List<String> SUN = List.of("정혜린", "김채연", "김유연", "신위", "마유", "김채원");
    private static final List<String> NEPTUNE = List.of("윤서연", "김나경", "서다현", "코토네", "니엔", "서아");
    private static final List<String> MOON = List.of("카에데", "박소현", "린", "박시온", "설린", "지연");
    private final MediaCastDetector detector = new MediaCastDetector(
            MemberPortraitOptions.koreanOrder().stream().map(MediaCastDetectorTest::artist).toList(),
            List.of(unit("Aura", "Aura", AURA), unit("msnz sun", "sun", SUN),
                    unit("msnz neptune", "neptune", NEPTUNE), unit("msnz moon", "moon", MOON),
                    unit("msnz zenith", "zenith", List.of("곽연지", "박시온")),
                    unit("msnz", "msnz", MemberPortraitOptions.koreanOrder()),
                    unit("∞!", "Hatch!", List.of("김채원", "박시온")),
                    unit("Acid Angel from Asia", "AAA", List.of("김유연", "정혜린")),
                    unit("LOVElution", "LOVEL", List.of("윤서연", "곽연지")),
                    unit("EVOLution", "EVOL", List.of("이지우", "김채연")),
                    chemistry("빵냠즈", "김유연", "공유빈"), chemistry("마유연", "마유", "김유연"),
                    chemistry("모찌즈", "정하연", "김채원"), chemistry("맏막즈", "김유연", "서아"),
                    chemistry("02즈", "김나경", "박소현", "신위", "마유"),
                    chemistry("05즈", "이지우", "공유빈", "카에데"),
                    chemistry("장신즈", "이지우", "김채연", "신위", "린"),
                    chemistry("막내즈", "곽연지", "주빈", "서아"),
                    chemistry("가족즈", "이지우", "공유빈", "주빈"),
                    chemistry("레전드", "김채원", "서아"), chemistry("프로즌", "곽연지", "린")));

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            YoonSeoYeon.SSS | 윤서연
            ParkShiOn | 박시온
            LeeJiWoo | 이지우
            수민이의 | 김수민
            혜린이한테 | 정혜린
            유연아씨의 음악방송 MC데뷔 | 김유연
            유연한테 물어봐 | 김유연
            서아로부터 도착한 선물 | 서아
            하연쌤도 힘들잖아 | 정하연
            지우는 마유 언니가 귀엽다 | 이지우,마유
            서연 니엔이 | 윤서연,니엔
            주빈이세요 | 주빈
            김수민입니다 | 김수민
            여신위 | 신위
            혜린❤️연지 | 정혜린,곽연지
            #시온#채원 | 박시온,김채원
            𝑱𝒐𝒐𝑩𝒊𝒏 | 주빈
            ＰａｒｋＳｈｉＯｎ | 박시온
            린이 | 린
            Lynn, Nien, Mayu | 니엔,마유,린
            S13 Nien 니엔 | 니엔
            정해린의 하루 | 서아
            빵냠즈와 연지 | 곽연지
            소현 신위 02즈 | 박소현,신위
            05즈 #지우 #유빈 | 이지우,공유빈
            장신즈 #지우 #채연 | 이지우,김채연
            막내즈 까탈레나 #수민 #연지 | 김수민,곽연지
            먹짱 정하연 (feat.모찌즈) | 정하연
            """)
    void findsBoundedTitleNamesWithoutAddingChemistry(String title, String expected) {
        var result = find(title, PROMOTION);
        assertThat(result.names()).containsExactlyInAnyOrder(expected.split(","));
        assertThat(result.confidence()).isEqualTo("high");
        assertThat(result.autoSave()).isTrue();
    }

    @Test
    void separatesPairChemistryFromGroupNicknamesAndExcludedNicknames() {
        var pair = find("마유연", PROMOTION);
        assertThat(pair.names()).containsExactlyInAnyOrder("김유연", "마유");
        assertThat(pair.confidence()).isEqualTo("medium");
        assertThat(pair.autoSave()).isTrue();

        for (String nickname : List.of("가족즈의 하루", "02즈 모임", "05즈 브이로그", "장신즈 출근길")) {
            var group = find(nickname, "");
            assertThat(group.names()).as(nickname).hasSizeGreaterThanOrEqualTo(3);
            assertThat(group.confidence()).as(nickname).isEqualTo("low");
            assertThat(group.autoSave()).as(nickname).isFalse();
        }
        for (String excluded : List.of("막내즈의 하루", "이제야 조금 알 것 같은 맏막즈", "레전드 프로즌")) {
            assertThat(find(excluded, "").names()).as(excluded).isEmpty();
        }
    }

    @Test
    void keepsSecretBaseCastSeparateFromPromotionAndRoster() {
        var result = find("S12 YeonJi 연지 | SecretBase season2", PROMOTION +
                "#서연 #혜린 #지우 #채연 #유연 #수민 #나경 #유빈 #카에데 #다현 #코토네 #연지");
        assertThat(result.names()).containsExactly("곽연지");
        assertThat(result.reasons()).containsExactly("제목에 \"연지\"");
    }

    @Test
    void treatsBlankChannelOnOldVideosAsOfficial() {
        String tags = "#트리플에스 #tripleS #SeoYeon #HyeRin #JiWoo #ChaeYeon #YooYeon";
        var result = detector.detect("tripleS 트리플에스 ; KimYooYeon.objekt", tags, "", false, false,
                LocalDate.of(2022, 8, 16));
        assertThat(result.names()).containsExactly("김유연");
        assertThat(result.confidence()).isEqualTo("high");
        assertThat(result.autoSave()).isTrue();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', textBlock = """
            지연 안내 |
            지연되다 |
            지연으로 출발 |
            유연하고 멋진 무대 |
            유연한 무대 |
            유연하게 대처 |
            지우는 법 알려드려요 |
            지우고 다시 쓰기 |
            지우개 추천 |
            우린 어린이 그린룸 |
            기린과 마린 린스 |
            연지곤지 마유크림 서아시아 주빈국 시온성 |
            BeyondLynn Nien2026 Mayumi |
            레전드 프로즌 |
            이채연이나경 |
            NCT 시온 |
            르세라핌 김채원입니다 |
            이채연 이나경 |
            10.18(SUN) |
            #AAA2026 |
            #MMA2024 |
            화면 속 로고 ∞! |
            설명 속 유닛만 | tripleS Aura 빵냠즈
            """)
    void ignoresUnrelatedNamesAndAmbiguousUnits(String title, String description) {
        assertThat(find(title, description).names()).isEmpty();
    }

    @Test
    void checksGroupContextAndDesignatedChannels() {
        assertThat(detector.detect("연지", "", "external", false, false, DATE).names()).isEmpty();
        assertThat(detector.detect("일상", "", MediaSubsection.HAYEON_CHANNEL, false, false, DATE).names())
                .containsExactly("정하연");
        assertThat(detector.detect("일상", "", MediaSubsection.CHAEYEON_CHANNEL, false, false, DATE).names())
                .containsExactly("김채연");
        assertThat(detector.detect("일상", "", MediaSubsection.NASEOJIYU_CHANNEL, false, false, DATE).names())
                .containsExactlyInAnyOrder("윤서연", "이지우", "김나경", "공유빈");
    }

    @Test
    void usesOnlyUsefulDescriptionTagsAndDoesNotBlockProseWhenRosterTagsPresent() {
        String tags = "#tripleS #연지 #HyeRin";
        assertThat(detector.detect("연지", tags, "external", false, false, DATE).names())
                .containsExactlyInAnyOrder("곽연지", "정혜린");
        assertThat(find("연지", tags).names()).containsExactly("곽연지");
        assertThat(find("✨", tags).confidence()).isEqualTo("medium");
        assertThat(find("✨", "#tripleS #서연 #주빈 #시온 #서아").names()).isEmpty();
        assertThat(find("✨", "Pre-save #tripleS #연지").names()).isEmpty();
        assertThat(detector.detect("✨", "#윤서연 #정혜린", "official", true, true,
                LocalDate.of(2022, 5, 25)).names()).isEmpty();
        assertThat(find("일상", "곽연지와 함께 산책했어요.").autoSave()).isFalse();

        String fullRosterTags = MemberPortraitOptions.koreanOrder().stream()
                .map(name -> "#" + MemberPortraitOptions.shortMemberName(name))
                .collect(java.util.stream.Collectors.joining(" "));
        var proseWithRoster = find("일상 브이로그", "오늘은 곽연지와 함께했어요.\n" + fullRosterTags);
        assertThat(proseWithRoster.names()).containsExactly("곽연지");
        assertThat(proseWithRoster.confidence()).isEqualTo("low");
        assertThat(proseWithRoster.autoSave()).isFalse();
    }

    @Test
    void usesTitleUnitsAddsSeveralUnitsAndDemotesBareMsnzToSuggestionOnly() {
        assertThat(find("tripleS_Aura", "").names()).containsExactlyInAnyOrderElementsOf(AURA);
        assertThat(find("트리플에스 아우라", "").names()).containsExactlyInAnyOrderElementsOf(AURA);
        assertThat(find("tripleS msnz moon", "").names()).containsExactlyInAnyOrderElementsOf(MOON);
        assertThat(find("tripleS msnz moon", "").autoSave()).isTrue();
        assertThat(find("sun & neptune", "").names())
                .containsExactlyInAnyOrderElementsOf(java.util.stream.Stream.concat(SUN.stream(), NEPTUNE.stream()).toList());
        assertThat(find("LOVElution | EVOLution", "").names()).containsExactly("윤서연", "이지우", "김채연", "곽연지");
        assertThat(find("EVOLution | LOVElution", "").names()).containsExactly("윤서연", "이지우", "김채연", "곽연지");

        for (String bareMsnz : List.of(
                "응원법도 귀여운 ⟨Bubble Gum Girl⟩! 같이 외쳐보겠썬? | EN JP CN | tripleS msnz",
                "같이 ⟨Fly Up⟩ 할 준비 해왕성?🪐 | EN JP CN | tripleS msnz",
                "#tripleS_msnz")) {
            var msnz = find(bareMsnz, "");
            assertThat(msnz.names()).as(bareMsnz).hasSize(24);
            assertThat(msnz.confidence()).as(bareMsnz).isEqualTo("low");
            assertThat(msnz.autoSave()).as(bareMsnz).isFalse();
        }
        var msnzShort = detector.detect("#tripleS_msnz", "", "official", true, true, DATE);
        assertThat(msnzShort.confidence()).isEqualTo("low");
        assertThat(msnzShort.autoSave()).isFalse();

        var weak = find("녹음실에 뜬 sun☀️", "");
        assertThat(weak.names()).containsExactlyInAnyOrderElementsOf(SUN);
        assertThat(weak.autoSave()).isFalse();
    }

    @Test
    void autoSavesOnlyStrictGroupFormatsAndSuggestsMixedOrEpisodeFormats() {
        var group = detector.detect("tripleS 안무 영상", "", "official", true, false, LocalDate.of(2022, 5, 25));
        assertThat(group.names()).containsExactly("윤서연", "정혜린");
        assertThat(group.confidence()).isEqualTo("low");
        assertThat(group.autoSave()).isTrue();

        String fullRosterTags = MemberPortraitOptions.koreanOrder().stream()
                .map(name -> "#" + MemberPortraitOptions.shortMemberName(name))
                .collect(java.util.stream.Collectors.joining(" "));
        var danceWithRoster = find("tripleS(트리플에스) 'Girls Never Die' Official Dance Ver.", fullRosterTags);
        assertThat(danceWithRoster.names()).hasSize(24);
        assertThat(danceWithRoster.autoSave()).isTrue();

        var musicShow = detector.detect("tripleS(트리플에스) '깨어' | KBS 251219 방송", fullRosterTags,
                "kbs", false, false, DATE);
        assertThat(musicShow.names()).hasSize(24);
        assertThat(musicShow.autoSave()).isTrue();

        for (String suggestTitle : List.of(
                "Intro + 깨어(Are You Alive) - tripleS(트리플에스) [2025 가요대축제 글로벌 페스티벌] | KBS 251219 방송",
                "서바이벌에 반전이 빠지면 안 되지｜Strong Girl:배지전쟁 EP.4｜tripleS",
                "냅다 침샘 어택 | tripleS 편의점꿀조합 EP.6",
                "WAV와 함께! 모든 가능성의 응원법!! | tripleS ASSEMBLE24",
                "[#AAA2026] tripleS (트리플에스) | Full Stage Cam",
                "tripleS 'Girls Never Die' MV Behind",
                "tripleS World Tour Concert in Seoul",
                "tripleS 커버 무대")) {
            var suggested = find(suggestTitle, fullRosterTags);
            assertThat(suggested.names()).as(suggestTitle).hasSize(24);
            assertThat(suggested.confidence()).as(suggestTitle).isEqualTo("low");
            assertThat(suggested.autoSave()).as(suggestTitle).isFalse();
            assertThat(suggested.reasons().get(0)).contains("일부만 나올 수 있어요");
        }

        assertThat(detector.detect("tripleS 안무 영상", "", "official", true, true, DATE).names()).isEmpty();
        for (String title : List.of("안무 영상 #tripleS", "tripleS 일상", "tripleS @% 퍼포먼스",
                "tripleS ∞! 퍼포먼스", "zenith 러닝 크루 | tripleS 예능 EP.4", "Commentary : moon | tripleS 예능 EP.1")) {
            assertThat(find(title, "").autoSave()).as(title).isFalse();
        }
    }

    @Test
    void exposesCastScopeForFancamPlacementEvenWithoutAutoSave() {
        assertThat(find("트리플에스 직캠", "").scope()).isEqualTo(MediaCastDetector.CastScope.GROUP);
        assertThat(find("단체 직캠", "").scope()).isEqualTo(MediaCastDetector.CastScope.GROUP);
        assertThat(find("Aura 직캠", "").scope()).isEqualTo(MediaCastDetector.CastScope.GROUP);
        assertThat(find("무대 직캠", "이 영상의 주인공은 서아입니다.").scope()).isEqualTo(MediaCastDetector.CastScope.SOLO);
        assertThat(find("무대 직캠", "").scope()).isEqualTo(MediaCastDetector.CastScope.UNKNOWN);
    }

    private MediaCastDetector.Result find(String title, String description) {
        return detector.detect(title, description, "official", true, false, DATE);
    }

    private static MediaCastDetector.Group unit(String label, String alias, List<String> members) {
        return new MediaCastDetector.Group(label, List.of(label, alias).stream().distinct().toList(), members, true, null);
    }

    private static MediaCastDetector.Group chemistry(String label, String... members) {
        return new MediaCastDetector.Group(label, List.of(label), List.of(members), false, null);
    }

    private static Artist artist(String name) {
        var artist = new Artist();
        artist.setName(name);
        artist.setRevealDate(switch (name) {
            case "윤서연" -> "2022-05-01";
            case "정혜린" -> "2022-05-18";
            default -> "2024-04-04";
        });
        if (name.equals("서아")) artist.setRealName("정해린");
        return artist;
    }
}
