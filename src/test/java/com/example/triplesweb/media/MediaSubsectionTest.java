package com.example.triplesweb.media;

import org.junit.jupiter.api.Test;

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
    void badgeTitleWinsOverMemberChannels() {
        assertThat(MediaSubsection.keyFor("external", "배지전쟁 1화", MediaSubsection.CHAEYEON_CHANNEL))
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
        assertThat(MediaSubsection.keyFor("contents", "Dance Practice", null)).isEmpty();
        assertThat(MediaSubsection.matches("contents", null, "Dance Practice", null)).isTrue();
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
}
