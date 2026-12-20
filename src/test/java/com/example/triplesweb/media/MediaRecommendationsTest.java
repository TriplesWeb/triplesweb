package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class MediaRecommendationsTest {
    private static final int TRIALS = 2_000;
    private final MediaDto anchor = video("anchor", "");
    private final List<MediaDto> candidates = IntStream.range(0, 12)
            .mapToObj(i -> video("video" + i, i < 6 ? "김유연" : "김나경")).toList();

    @Test
    void emptyProfileAndLegacyPathDrawIdenticallyWithTheSameSeed() {
        var empty = new MediaViewerProfile(List.of("unknown"), List.of(), Map.of());
        for (int seed = 0; seed < 20; seed++) {
            var legacy = legacyChoose(anchor, candidates, new Random(seed));
            assertThat(MediaRecommendations.choose(anchor, candidates, empty, new Random(seed))).isEqualTo(legacy);
            assertThat(MediaRecommendations.choose(anchor, candidates, null, new Random(seed))).isEqualTo(legacy);
        }
    }

    @Test
    void memberPreferenceRaisesSelectionFrequency() {
        var saved = video("saved", "김유연");
        var profile = new MediaViewerProfile(List.of(), List.of("saved"), Map.of("saved", saved));
        assertThat(memberPicks(profile)).isGreaterThan(memberPicks(null) + 500);
    }

    @Test
    void excludesSavedVideosAndHandlesSmallCandidatePools() {
        MediaDto saved = candidates.get(0);
        MediaDto other = candidates.get(1);
        var profile = new MediaViewerProfile(List.of(), List.of(saved.getYoutubeId()), Map.of(saved.getYoutubeId(), saved));
        assertThat(MediaRecommendations.choose(anchor, List.of(anchor, saved, other, other), profile, new Random(1)))
                .containsExactly(other);
    }

    @Test
    void recentViewsAreSelectedLessOftenThanOlderViews() {
        var history = new ArrayList<String>();
        var catalog = new java.util.HashMap<String, MediaDto>();
        history.add(candidates.get(0).getYoutubeId());
        catalog.put(history.get(0), candidates.get(0));
        for (int i = 0; i < 20; i++) {
            String id = "previous" + i;
            history.add(id);
            catalog.put(id, video(id, "김유연"));
        }
        history.add(candidates.get(1).getYoutubeId());
        catalog.put(history.get(history.size() - 1), candidates.get(1));
        var profile = new MediaViewerProfile(history, List.of(), catalog);
        int recent = 0;
        int older = 0;
        Random random = new Random(1234);
        for (int i = 0; i < TRIALS; i++) {
            var chosen = MediaRecommendations.choose(anchor, candidates, profile, random);
            if (chosen.contains(candidates.get(0))) recent++;
            if (chosen.contains(candidates.get(1))) older++;
        }
        assertThat(recent).isPositive().isLessThan(older - 300);
    }

    @Test
    void explorationUsesTheBaseDrawEvenWithDifferentMemberPreferences() {
        var saved = video("saved", "김유연");
        var profile = new MediaViewerProfile(List.of(), List.of("saved"), Map.of("saved", saved));
        Random draws = new Random(1234) {
            private int index;

            @Override
            public double nextDouble() {
                return switch (index++) {
                    case 0 -> .20;
                    case 6 -> .15;
                    default -> .9;
                };
            }
        };
        var chosen = MediaRecommendations.choose(anchor, candidates, profile, draws);
        assertThat(chosen).hasSize(5).doesNotHaveDuplicates();
        assertThat(chosen.get(4)).isSameAs(candidates.get(6));
    }

    private static List<MediaDto> legacyChoose(MediaDto anchor, List<MediaDto> candidates, Random random) {
        var anchorMembers = MediaRecommendations.members(anchor);
        var anchorKeywords = MediaRecommendations.keywords(anchor.getTitle());
        var seen = new java.util.HashSet<String>();
        seen.add(anchor.getYoutubeId());
        record Ranked(MediaDto video, double score) {}
        return candidates.stream()
                .filter(video -> anchor.getTab().equals(video.getTab()))
                .filter(video -> video.getYoutubeId() != null && !video.getYoutubeId().isBlank())
                .filter(video -> seen.add(video.getYoutubeId()))
                .map(video -> {
                    var videoMembers = MediaRecommendations.members(video);
                    long matchedMembers = videoMembers.stream().filter(anchorMembers::contains).count();
                    double castWeight = 6.0 * matchedMembers / Math.max(1, Math.max(anchorMembers.size(), videoMembers.size()));
                    long matchedKeywords = MediaRecommendations.keywords(video.getTitle()).stream()
                            .filter(anchorKeywords::contains).count();
                    double dateWeight = 0.0;
                    double weight = 1.0 + castWeight + Math.min(matchedKeywords, 4) + dateWeight;
                    return new Ranked(video, -Math.log1p(-random.nextDouble()) / weight);
                })
                .sorted(java.util.Comparator.comparingDouble(Ranked::score))
                .limit(5)
                .map(Ranked::video)
                .toList();
    }

    private int memberPicks(MediaViewerProfile profile) {
        Random random = new Random(1234);
        int count = 0;
        for (int i = 0; i < TRIALS; i++) {
            count += MediaRecommendations.choose(anchor, candidates, profile, random).stream()
                    .filter(video -> video.getArtistNames().equals("김유연")).count();
        }
        return count;
    }

    private static MediaDto video(String id, String cast) {
        MediaDto video = new MediaDto();
        video.setYoutubeId(id);
        video.setTab("mv");
        video.setTitle("official video");
        video.setArtistNames(cast);
        return video;
    }
}
