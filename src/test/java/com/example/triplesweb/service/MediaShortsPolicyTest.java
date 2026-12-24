package com.example.triplesweb.service;

import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelAudience;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelVideo;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class MediaShortsPolicyTest {
    @Test
    void requiresMoreThanTenThousandEvenWithGroupTagsOrOfficialChannelNames() {
        MediaShortsPolicy policy = policy(mock(YoutubeDataApiClient.class));
        var videos = List.of(
                video("own", "official", "코토네 챌린지", ""),
                video("playlist", "large", "제목만 있는 영상", ""),
                video("edge", "publisher", "코토네 챌린지", "#TripleS"),
                video("small-english", "small", "코토네", "tripleS와 함께"),
                video("small-korean", "small", "코토네의 챌린지", "트리플에스의 코토네"),
                video("korean-tag", "small", "안무 챌린지 #코토네", "#트리플에스"),
                video("english-title", "large", "tripleS 코토네 Fantastic challenge", "fan이라는 일반 단어"),
                video("missing-audience", "unknown", "코토네", "#tripleS"),
                video("hidden-audience", "hidden", "코토네", "#tripleS"),
                video("no-group", "large", "#코토네", "#triplesfan"),
                video("no-member", "large", "tripleS 챌린지", "#코토네"),
                new ChannelVideo("fake-official", "트리플에스 코토네 챌린지", "", "0:30", "PT30S", 5L,
                        "none", "small", "tripleS official", ""),
                new ChannelVideo("lookalike", "챌린지", "", "0:30", "PT30S", 5L,
                        "none", "other", "tripleS official", ""));
        var audience = Map.of(
                "publisher", new ChannelAudience(10_000, ""),
                "official", new ChannelAudience(30_000, ""),
                "small", new ChannelAudience(9_999, ""),
                "large", new ChannelAudience(10_001, ""),
                "hidden", new ChannelAudience(0, "", false));

        String show = "UCqq-ovGE01ErlXakPihhKDA";
        var ready = video("low-ready", show, "코토네 #트리플에스 #tripleS", "#트리플에스 #tripleS");
        String bank = MediaSubsection.MUSIC_BANK_CHANNEL;
        var hiddenReady = video("hidden-ready", bank, "코토네 #트리플에스 #tripleS", "#트리플에스 #tripleS");
        var withReady = new java.util.ArrayList<>(videos);
        withReady.add(ready);
        withReady.add(hiddenReady);
        var audienceWithShow = new java.util.HashMap<>(audience);
        audienceWithShow.put(show, new ChannelAudience(10_000, ""));
        audienceWithShow.put(bank, new ChannelAudience(0, "", false));

        assertThat(policy.eligible(videos, Set.of("playlist"), Set.of("코토네"), audience))
                .containsExactly("own");
        assertThat(policy.evaluate(withReady, Set.of("playlist"), Set.of("코토네"), audienceWithShow))
                .containsEntry("english-title", MediaShortsPolicy.Decision.GROUP_TAG_REQUIRED)
                .containsEntry("edge", MediaShortsPolicy.Decision.GROUP_TAG_REQUIRED)
                .containsEntry("korean-tag", MediaShortsPolicy.Decision.GROUP_TAG_REQUIRED)
                .containsEntry("fake-official", MediaShortsPolicy.Decision.GROUP_TAG_REQUIRED)
                .containsEntry("low-ready", MediaShortsPolicy.Decision.LOW_SUBSCRIBERS)
                .containsEntry("missing-audience", MediaShortsPolicy.Decision.GROUP_TAG_REQUIRED)
                .containsEntry("hidden-ready", MediaShortsPolicy.Decision.AUDIENCE_UNAVAILABLE);
        assertThat(policy.evaluate(List.of(videos.get(0)), Set.of(), Set.of("코토네"),
                Map.of("official", new ChannelAudience(10_000, ""))))
                .containsEntry("own", MediaShortsPolicy.Decision.LOW_SUBSCRIBERS);
    }

    @Test
    void rejectsFanTagsNegativeTitlesAndUnrelatedIdentitiesEvenWithAGroupTag() {
        MediaShortsPolicy policy = policy(mock(YoutubeDataApiClient.class));
        Set<String> names = Set.of("지연", "김수민", "수민", "린", "혜린", "정혜린", "소현", "유빈", "카에데", "코토네", "sumin");
        List<String> blocked = List.of("티아라 지연", "아나운서 김수민", "가수 린", "트로트가수 정혜린", "가수 SUMIN",
                "박소현의 러브레터", "오마이걸 유빈", "동명이인 카에데", "코토네 팬캠", "코토네 Fan cam",
                "코토네 열애설", "코토네 논란", "코토네 사망 추측", "코토네 자살 관련");
        var videos = blocked.stream().map(title -> video(title, "external", title, "#트리플에스")).toList();
        assertThat(policy.eligible(videos, Set.of(), names, Map.of())).isEmpty();
        for (String tag : List.of("#fan", "#fancam", "#fanMade", "#팬캠", "#팬메이드")) {
            assertThat(policy.eligible(List.of(video(tag, "external", "코토네", "#트리플에스 " + tag)),
                    Set.of(), names, Map.of())).isEmpty();
        }
        String show = "UCqq-ovGE01ErlXakPihhKDA";
        var audience = Map.of(show, new ChannelAudience(10_001, ""));
        assertThat(policy.eligible(List.of(video("member", "external", "트리플에스 정혜린의 챌린지", "")),
                Set.of(), names, audience)).isEmpty();
        assertThat(policy.eligible(List.of(video("ready", show, "정혜린의 챌린지 #트리플에스 #tripleS", "#트리플에스 #tripleS")),
                Set.of(), names, audience)).containsExactly("ready");
        assertThat(policy.eligible(List.of(video("sexy", show, "정혜린 섹시 #트리플에스 #tripleS", "#트리플에스 #tripleS")),
                Set.of(), names, audience)).isEmpty();
        var both = "#트리플에스 #tripleS";
        ChannelVideo otherIdol = video("ive", "large", "IVE와 정혜린 무대 " + both, both);
        assertThat(policy.admit(otherIdol, false, Set.of(), names, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.OTHER_IDOL);
        assertThat(policy.admit(video("ive-short", show, "IVE와 정혜린 " + both, both), true, Set.of(), names, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        assertThat(policy.admit(video("clean", "large", "정혜린 무대 " + both, both), false, Set.of(), names, Set.of(), Set.of("large")))
                .isEqualTo(MediaShortsPolicy.Decision.FANCAM_CHANNEL);
        assertThat(policy.admit(video("desc-member", show, "챌린지 " + both, both + " #정혜린"), true, Set.of(), names, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        assertThat(policy.admit(video("desc-sexy", show, "정혜린 챌린지 " + both, both + " 글래머"), true, Set.of(), names, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.SEXUAL_CONTENT);
        assertThat(policy.admit(video("korean-idol", "large", "트와이스 정혜린 " + both, both), false, Set.of(), names, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.OTHER_IDOL);
        assertThat(policy.admit(video("open-short", "large", "정혜린 " + both, both), true, Set.of(), names, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.UNDESIGNATED_SHORT);
        assertThat(policy.admit(video("official-free", "official", "하이라이트", ""), false, Set.of(), names, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        assertThat(policy.admit(video("plain-long", "large", "트리플에스 코토네 tripleS 무대", "본문 표기"), false, Set.of(), names, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        assertThat(policy.admit(video("plain-split", "large", "트리플에스 무대", "tripleS 코토네"), false, Set.of(), names, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        assertThat(policy.admit(video("plain-lower", "large", "트리플에스 코토네", "triples와 함께"), false, Set.of(), names, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.GROUP_TAG_REQUIRED);
        assertThat(policy.admit(video("plain-short", show, "코토네 트리플에스 tripleS 챌린지", "본문"), true, Set.of(), names, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
    }

    @Test
    void repeatedRunsRejectTheEnglishWordTriplesAndKeepStylizedTripleS() {
        MediaShortsPolicy policy = policy(mock(YoutubeDataApiClient.class));
        Set<String> names = Set.of("코토네", "지연", "린", "다현", "lynn", "dahyun", "kotone");
        var audience = Map.of("large", new ChannelAudience(10_001, ""));
        List<ChannelVideo> unrelated = List.of(
                video("math", "large", "Lynn explains Pythagorean triples", "number theory"),
                video("verb", "large", "Dahyun triples her score", "gaming highlight"),
                video("vlog", "large", "지연 브이로그", "this triples my day"),
                video("lower", "large", "코토네", "triples와 함께"),
                video("capital-t", "large", "코토네 Triples challenge", ""),
                video("baseball", "large", "three triples and a walk", ""));
        String show = "UCqq-ovGE01ErlXakPihhKDA";
        String both = "#트리플에스 #tripleS";
        List<ChannelVideo> related = List.of(
                video("styled", "large", "tripleS 코토네 Fantastic challenge", ""),
                video("caps", "large", "TRIPLES 코토네 stage", ""),
                video("hash", "large", "코토네", "#tripleS"),
                video("korean", "large", "코토네의 챌린지", "트리플에스의 코토네"),
                video("attached", "large", "코토네", "tripleS와 함께"),
                video("short-ok", show, "코토네 챌린지 " + both, both),
                video("plain-short", show, "코토네 트리플에스 tripleS 챌린지", "본문"),
                video("short-open", "large", "코토네 챌린지 " + both, both));
        var showAudience = Map.of("large", new ChannelAudience(10_001, ""), show, new ChannelAudience(10_001, ""));
        for (int run = 1; run <= 5; run++) {
            assertThat(policy.eligible(unrelated, Set.of(), names, audience))
                    .as("run %s unrelated", run).isEmpty();
            assertThat(policy.eligible(related, Set.of(), names, showAudience))
                    .as("run %s related", run)
                    .containsExactlyInAnyOrder("short-ok", "plain-short");
            assertThat(policy.admit(video("long-ok", "large", "코토네 무대 " + both, both), false, Set.of(), names, Set.of(), Set.of()))
                    .as("run %s long", run).isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
            assertThat(policy.admit(video("plain-long", "large", "트리플에스 코토네 tripleS 무대", "본문"), false, Set.of(), names, Set.of(), Set.of()))
                    .as("run %s long", run).isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        }
    }

    @Test
    void onlyGroupMarksAreOptionalForOfficialUploads() {
        var policy = policy(mock(YoutubeDataApiClient.class));
        Set<String> members = Set.of("서아");
        for (String title : List.of("서아 직캠", "서아 팬캠", "서아 비공식", "서아 루머", "서아 @IVEofficial")) {
            assertThat(policy.admit(video("id", "official", title, ""), true, Set.of("id"), members, Set.of(), Set.of()))
                    .as(title).isNotEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        }
        assertThat(policy.admit(video("id", "official", "챌린지", ""), true, Set.of("id"), members, Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        assertThat(policy.admit(video("joint", "channel", "tripleS와 IVE 합동 무대", "#트리플에스"),
                false, Set.of(), members, Set.of(), Set.of())).isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        assertThat(policy.admit(video("fan", "official", "Fan Meeting", ""),
                false, Set.of(), members, Set.of(), Set.of())).isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        assertThat(MediaShortsPolicy.hasBothGroupMarks("#트리플에스", "#triples")).isFalse();
        assertThat(MediaShortsPolicy.hasBothGroupMarks("트리플에스", "#tripleS")).isTrue();
    }

    @Test
    void appliesChannelSpecificExceptionsToNewUploads() {
        var policy = policy(mock(YoutubeDataApiClient.class));
        String hayeon = MediaSubsection.HAYEON_CHANNEL;
        String chaeyeon = MediaSubsection.CHAEYEON_CHANNEL;
        String mbc = MediaSubsection.MUSIC_CORE_CHANNEL;
        String m2 = "configured-m2";
        String reviewed = "UCKNZsAeQXpvI-Mpoc0ZKhsA";
        String marks = "#트리플에스 #tripleS";
        var audience = new ChannelAudience(20_000, "");
        var cases = List.of(
                video("CoXlsuSL2O4", "official", "Christmas with 카코마린🎅", ""),
                video("zl6s32aKSuU", "official", "once bitten, twice shy ฅ^•ﻌ•^ฅ", ""),
                video("hayeon", hayeon, "난 여기서 이런 선택을 해버려",
                        "🪄여러분의 반짝임을 수거할게요 🪄 #트리플에스 #tripleS #정하연 #아이돌 #idol #마법소녀 #마법소녀정하연"),
                video("hayeon-no-member", hayeon, "난 여기서 이런 선택을 해버려", marks),
                video("-oBKb1OcG70", m2, "'Baby Flower' Carol Remix - tripleS(트리플에스) | 릴레이댄스", ""),
                video("3R_KICqYctw", mbc, "[쇼! 음악중심] 트리플에스는 아련발라드도 잘합니다 #tripleS_Aura #트리플에스 #tripleS #shorts", ""));
        for (var candidate : cases) {
            assertThat(policy.autoDecision(candidate, audience, true, true, false, Set.of(), Set.of(m2), Set.of()))
                    .as(candidate.id()).isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        }

        assertThat(policy.admit(video("brian", hayeon, "회사원 브라이언", ""), true, Set.of(), Set.of(), Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.GROUP_TAG_REQUIRED);
        assertThat(policy.admit(video("reviewed", reviewed, "챌린지", marks), true, Set.of(), Set.of(), Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.MEMBER_REQUIRED);
        assertThat(policy.admit(video("mbc-single", mbc, "트리플에스 챌린지", ""), true, Set.of(), Set.of(), Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.GROUP_TAG_REQUIRED);
        assertThat(policy.admit(video("official-fancam", "official", "서아 직캠", ""), true, Set.of(), Set.of(), Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.FANCAM_CHANNEL);

        assertThat(policy.autoDecision(video("_7stSons8gQ", chaeyeon,
                "[ENG] 나랑 크리스마스에 데이트 할래요?", "크리스마스 기념 김채연의 첫 소개팅🎄"),
                null, false, false, false, Set.of(), Set.of(), Set.of()))
                .isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        for (boolean shorts : List.of(true, false)) {
            assertThat(policy.autoDecision(video("chaeContent", chaeyeon, "김채연 브이로그", "팬캠 논란"),
                    null, shorts, shorts, false, Set.of(), Set.of(), Set.of()))
                    .isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        }
    }

    private static MediaShortsPolicy policy(YoutubeDataApiClient youtube) {
        MediaShortsPolicy policy = new MediaShortsPolicy(youtube);
        ReflectionTestUtils.setField(policy, "officialChannelId", "official");
        return policy;
    }

    @Test
    void designatedChannelBypassesContentAndAudienceRestrictionsForAvailableVideos() {
        MediaShortsPolicy policy = policy(mock(YoutubeDataApiClient.class));
        assertThat(policy.designatedDecision(video("id", "small", "직캠", "")))
                .isEqualTo(MediaShortsPolicy.Decision.ACCEPTED);
        assertThat(policy.designatedDecision(video("id", "small", "", "")))
                .isEqualTo(MediaShortsPolicy.Decision.VIDEO_UNAVAILABLE);
        assertThat(policy.designatedDecision(new ChannelVideo("id", "생방송", "2026-12-01",
                "0:00", "PT0S", 100L, "upcoming", "small", "나서지유", "")))
                .isEqualTo(MediaShortsPolicy.Decision.VIDEO_UNAVAILABLE);
        assertThat(policy.designatedDecision(video("id", "small", "https://youtu.be/abcdefghijk", "")))
                .isEqualTo(MediaShortsPolicy.Decision.VIDEO_UNAVAILABLE);
    }

    private static ChannelVideo video(String id, String channel, String title, String description) {
        return new ChannelVideo(id, title, "2026-12-09", "0:30", "PT30S", 5L, "none", channel, "채널", description);
    }
}
