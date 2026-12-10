package com.example.triplesweb.service;

import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelAudience;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelVideo;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MediaShortsPolicyTest {
    @Test
    void protectsOfficialShortsAndAppliesTheSubscriberExceptionOnlyToKoreanGroupNames() {
        MediaShortsPolicy policy = policy(mock(YoutubeDataApiClient.class));
        var videos = List.of(
                video("own", "official", "논란이 생긴 Fanmade", ""),
                video("playlist", "", "제목만 있는 영상", ""),
                video("edge", "publisher", "코토네 챌린지", "#TripleS"),
                video("small-english", "small", "코토네", "tripleS와 함께"),
                video("small-korean", "small", "코토네의 챌린지", "트리플에스의 코토네"),
                video("korean-tag", "small", "안무 챌린지 #코토네", "#트리플에스"),
                video("english-title", "large", "tripleS 코토네 Fantastic challenge", "fan이라는 일반 단어"),
                video("missing-audience", "unknown", "코토네", "#tripleS"),
                video("hidden-audience", "hidden", "코토네", "#tripleS"),
                video("no-group", "large", "#코토네", "#triplesfan"),
                video("no-member", "large", "tripleS 챌린지", "#코토네"),
                new ChannelVideo("lookalike", "챌린지", "", "0:30", "PT30S", 5L,
                        "none", "other", "tripleS official", ""));
        var audience = Map.of(
                "publisher", new ChannelAudience(10_000, ""),
                "small", new ChannelAudience(9_999, ""),
                "large", new ChannelAudience(10_001, ""),
                "hidden", new ChannelAudience(0, "", false));

        assertThat(policy.eligible(videos, Set.of("playlist"), Set.of("코토네"), audience))
                .containsExactlyInAnyOrder("own", "playlist", "small-korean", "korean-tag", "english-title");
        assertThat(policy.evaluate(videos, Set.of("playlist"), Set.of("코토네"), audience))
                .containsEntry("missing-audience", MediaShortsPolicy.Decision.AUDIENCE_UNAVAILABLE)
                .containsEntry("hidden-audience", MediaShortsPolicy.Decision.AUDIENCE_UNAVAILABLE);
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
        assertThat(policy.eligible(List.of(video("member", "external", "트리플에스 정혜린의 챌린지", "")),
                Set.of(), names, Map.of())).containsExactly("member");
    }

    @Test
    void checksTheActualYoutubeSourceForManualRegistration() {
        YoutubeDataApiClient youtube = mock(YoutubeDataApiClient.class);
        MediaShortsPolicy policy = policy(youtube);
        when(youtube.fetchChannelVideos(any())).thenReturn(
                List.of(video("verified", "official", "Fan made", "")),
                List.of(video("rejected", "external", "동명이인 카에데", "#트리플에스")),
                List.of());
        assertThat(policy.requireRegistration("verified", Set.of())).isEqualTo("official");
        assertThatThrownBy(() -> policy.requireRegistration("rejected", Set.of("카에데")))
                .isInstanceOf(MediaShortsPolicy.Rejected.class).hasMessageContaining("무관한");
        assertThatThrownBy(() -> policy.requireRegistration("missing", Set.of()))
                .isInstanceOf(MediaShortsPolicy.Rejected.class).hasMessageContaining("원본 정보");
    }

    private static MediaShortsPolicy policy(YoutubeDataApiClient youtube) {
        MediaShortsPolicy policy = new MediaShortsPolicy(youtube);
        ReflectionTestUtils.setField(policy, "officialChannelId", "official");
        return policy;
    }

    private static ChannelVideo video(String id, String channel, String title, String description) {
        return new ChannelVideo(id, title, "2026-12-09", "0:30", "PT30S", 5L, "none", channel, "채널", description);
    }
}
