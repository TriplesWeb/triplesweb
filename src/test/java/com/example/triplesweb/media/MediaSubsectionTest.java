package com.example.triplesweb.media;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class MediaSubsectionTest {
    @Test
    void splitsSecretBaseBySeasonTwoInTheTitle() {
        assertThat(MediaSubsection.keyFor("secret", "Secret Base Season 2 #3", null)).isEqualTo("s2");
        assertThat(MediaSubsection.keyFor("secret", "secretbase season2", null)).isEqualTo("s2");
        assertThat(MediaSubsection.keyFor("secret", "시크릿베이스 시즌 2", null)).isEqualTo("s2");
        assertThat(MediaSubsection.keyFor("secret", "Secret Base #12", null)).isEqualTo("s1");
        assertThat(MediaSubsection.matches("secret", "s1", "Secret Base Season 2", null)).isFalse();
        assertThat(MediaSubsection.normalize("secret", "전체")).isNull();
    }

    @Test
    void splitsFancamsByHowManyMembersAreNamed() {
        assertThat(MediaSubsection.keyFor("fancam", "트리플에스 서연 직캠 Rising", null)).isEqualTo("solo");
        assertThat(MediaSubsection.keyFor("fancam", "tripleS SeoYeon FanCam", null)).isEqualTo("solo");
        assertThat(MediaSubsection.keyFor("fancam", "윤서연 직캠", null)).isEqualTo("solo");
        assertThat(MediaSubsection.keyFor("fancam", "tripleS 직캠 Rising", null)).isEqualTo("group");
        assertThat(MediaSubsection.keyFor("fancam", "서연 채연 직캠", null)).isEqualTo("group");
        assertThat(MediaSubsection.keyFor("fancam", "단체 직캠 서연", null)).isEqualTo("group");
    }

    @Test
    void memberChannelWinsOverBadgeTitle() {
        assertThat(MediaSubsection.keyFor("external", "배지전쟁 1화", MediaSubsection.CHAEYEON_CHANNEL))
                .isEqualTo("chaeyeon");
        assertThat(MediaSubsection.keyFor("external", "배지전쟁 1화", "UC1thekxxxxxxxxxxxxxxx"))
                .isEqualTo("badge");
        assertThat(MediaSubsection.keyFor("external", "채연 브이로그", MediaSubsection.CHAEYEON_CHANNEL))
                .isEqualTo("chaeyeon");
        assertThat(MediaSubsection.keyFor("external", "하연 일상", MediaSubsection.HAYEON_CHANNEL))
                .isEqualTo("hayeon");
        assertThat(MediaSubsection.keyFor("external", "GAP CRUSH #tripleS", "UC1thekxxxxxxxxxxxxxxx"))
                .isEqualTo("guest");
    }

    @Test
    void contentsKeywordsUseTheMoreSpecificTitleFirst() {
        assertThat(MediaSubsection.keyFor("contents", "캠퍼스 여신 | SIGNAL LIVE 261120", null)).isEqualTo("live");
        assertThat(MediaSubsection.keyFor("contents", "시그널 라이브", null)).isEqualTo("live");
        assertThat(MediaSubsection.keyFor("contents", "tripleS [Song] Cover", null)).isEqualTo("cover");
        assertThat(MediaSubsection.keyFor("contents", "Andless Highlight Medley", null)).isEqualTo("teaser");
        assertThat(MediaSubsection.keyFor("contents", "Andless Teaser Clip", null)).isEqualTo("teaser");
        assertThat(MediaSubsection.keyFor("contents", "Dance Practice Clip", null)).isEqualTo("clip");
        assertThat(MediaSubsection.keyFor("contents", "Dance Practice", null)).isEqualTo("other");
        assertThat(MediaSubsection.matches("contents", "other", "Dance Practice", null)).isTrue();
        assertThat(MediaSubsection.matches("contents", "teaser", "Dance Practice", null)).isFalse();
        assertThat(MediaSubsection.matches("contents", null, "Dance Practice", null)).isTrue();
    }

    @Test
    void musicShowsFollowTheUploadingChannel() {
        assertThat(MediaSubsection.choices("music").stream().map(MediaSubsection.Choice::label).toList())
                .containsExactly("더쇼", "쇼챔", "엠카", "뮤뱅", "음중", "인가", "기타");
        assertThat(MediaSubsection.keyFor("music", "tripleS 직캠", MediaSubsection.THE_SHOW_CHANNEL)).isEqualTo("theshow");
        assertThat(MediaSubsection.keyFor("music", "뮤직뱅크", MediaSubsection.SHOW_CHAMP_CHANNEL)).isEqualTo("showchamp");
        assertThat(MediaSubsection.keyFor("music", "엠카운트다운", MediaSubsection.MCOUNTDOWN_CHANNEL)).isEqualTo("mcountdown");
        assertThat(MediaSubsection.keyFor("music", "무대", MediaSubsection.MUSIC_BANK_CHANNEL)).isEqualTo("musicbank");
        assertThat(MediaSubsection.keyFor("music", "무대", MediaSubsection.MUSIC_CORE_CHANNEL)).isEqualTo("musiccore");
        assertThat(MediaSubsection.keyFor("music", "인가", MediaSubsection.INKIGAYO_CHANNEL)).isEqualTo("inkigayo");
        assertThat(MediaSubsection.keyFor("music", "무대", "UCother")).isEqualTo("other");
        assertThat(MediaSubsection.keyFor("music", "뮤직뱅크 직캠", "UCother")).isEqualTo("musicbank");
        assertThat(MediaSubsection.keyFor("music", "tripleS - Bubble Gum Girl | Show! MusicCore | MBC251206방송", ""))
                .isEqualTo("musiccore");
        assertThat(MediaSubsection.keyFor("music", "[COMEBACK] tripleS - Christmas Alone l Show Champion l EP.580", null))
                .isEqualTo("showchamp");
        assertThat(MediaSubsection.keyFor("music", "tripleS, Girls Never Die [THE SHOW 240528]", null)).isEqualTo("theshow");
        assertThat(MediaSubsection.keyFor("music", "tripleS - Girls Never Die @인기가요 inkigayo 20240526", null))
                .isEqualTo("inkigayo");
        assertThat(MediaSubsection.keyFor("music", "'최초 공개' tripleS - Hit the Floor #엠카운트다운 EP.868 | Mnet 241024 방송", null))
                .isEqualTo("mcountdown");
        assertThat(MediaSubsection.keyFor("music", "뮤직뱅크 무대", MediaSubsection.INKIGAYO_CHANNEL)).isEqualTo("inkigayo");
        assertThat(MediaSubsection.matches("music", "musicbank", "무대", MediaSubsection.INKIGAYO_CHANNEL)).isFalse();
    }

    @Test
    void automaticKeyFillsAnEmptySubsectionFromTheSameRules() {
        assertThat(MediaSubsection.automaticKey("music", "인가 무대", MediaSubsection.INKIGAYO_CHANNEL, null))
                .isEqualTo("inkigayo");
        assertThat(MediaSubsection.automaticKey("music", "무대 모음", "UCother", null)).isEqualTo("other");
        assertThat(MediaSubsection.automaticKey("contents", "Dance Practice", null, null)).isEqualTo("other");
        assertThat(MediaSubsection.automaticKey("external", "이름 없는 방송", "UCother", null)).isEqualTo("guest");
        assertThat(MediaSubsection.automaticKey("signal", "SIGNAL", null, LocalDate.of(2022, 11, 1)))
                .isEqualTo("gapyeong");
        assertThat(MediaSubsection.automaticKey("mv", "Official MV", null, null)).isNull();
    }

    @Test
    void notableVideosNeedViewsAndAreNotFanMade() {
        assertThat(MediaSubsection.notable("tripleS 인터뷰", "공식", 50_000L)).isTrue();
        assertThat(MediaSubsection.notable("tripleS 인터뷰", "공식", 49_999L)).isFalse();
        assertThat(MediaSubsection.notable("tripleS fanmade", "", 80_000L)).isFalse();
        assertThat(MediaSubsection.notable("LE SSERAFIM - EASY", "#tripleS", 80_000L)).isFalse();
        assertThat(MediaSubsection.keepNotable("tripleS 인터뷰", "", 80_000L, 1_000L)).isTrue();
        assertThat(MediaSubsection.keepNotable("tripleS 인터뷰", "", 1_000L, 1_000L)).isFalse();
    }

    @Test
    void storesAChosenShortsCategoryAndIgnoresAnUnknownOne() {
        assertThat(MediaSubsection.storedKey("shorts", "signal-preview")).isEqualTo("signal-preview");
        assertThat(MediaSubsection.storedKey("shorts", "collaboration")).isEqualTo("collaboration");
        assertThat(MediaSubsection.storedKey("shorts", "")).isNull();
        assertThat(MediaSubsection.storedKey("shorts", "s1")).isNull();
        assertThat(MediaShortsCategory.effective("일반 챌린지", null, "collaboration"))
                .isEqualTo(MediaShortsCategory.COLLABORATION);
        assertThat(MediaShortsCategory.effective("Episode #SIGNAL", null, null))
                .isEqualTo(MediaShortsCategory.SIGNAL_PREVIEW);
    }
}
