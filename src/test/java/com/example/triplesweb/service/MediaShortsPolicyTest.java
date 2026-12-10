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
import static org.mockito.Mockito.mock;

class MediaShortsPolicyTest {
    @Test
    void officialUploadsAndQualifiedExternalShortsPass() {
        MediaShortsPolicy policy = new MediaShortsPolicy(mock(YoutubeDataApiClient.class));
        ReflectionTestUtils.setField(policy, "officialChannelId", "official");
        var videos = List.of(
                video("own", "official", "tripleS official", "미리보기", "", 5),
                video("edge", "publisher", "방송사", "챌린지", "#TripleS", 10_000),
                video("views", "publisher", "방송사", "챌린지", "#TripleS", 9_999),
                video("subs", "small", "작은 방송사", "챌린지", "#트리플에스", 10_000),
                video("similar", "publisher", "방송사", "트리플에스", "#triplesfan", 20_000),
                video("provenance", "unknown", "미확인 채널", "챌린지", "#tripleS", 20_000),
                video("fan", "publisher", "방송사", "팬메이드", "#tripleS", 20_000),
                video("wrong", "wrong", "IVE Official", "IVE 안무", "#tripleS", 20_000),
                video("collab", "wrong", "IVE Official", "IVE와 코토네 챌린지", "#tripleS", 20_000));
        var audience = Map.of(
                "publisher", new ChannelAudience(10_000, ""),
                "small", new ChannelAudience(9_999, ""),
                "unknown", new ChannelAudience(30_000, ""),
                "wrong", new ChannelAudience(50_000, ""));

        assertThat(policy.eligible(videos, Set.of(), Set.of("publisher", "small"), Set.of("코토네"), audience))
                .containsExactlyInAnyOrder("own", "edge", "collab");
    }

    private static ChannelVideo video(String id, String channel, String publisher, String title, String description, long views) {
        return new ChannelVideo(id, title, "2026-12-09", "0:30", "PT30S", views, "none", channel, publisher, description);
    }
}
