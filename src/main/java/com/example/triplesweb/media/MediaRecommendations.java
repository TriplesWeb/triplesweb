package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.util.MemberPortraitOptions;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;

public final class MediaRecommendations {
    private static final Set<String> COMMON_WORDS = Set.of(
            "triples", "트리플에스", "official", "video", "shorts", "signal", "behind",
            "비하인드", "직캠", "fancam", "full", "performance", "stage", "kpop", "youtube");

    private MediaRecommendations() {}

    public static List<MediaDto> choose(MediaDto anchor, List<MediaDto> candidates) {
        return choose(anchor, candidates, null, ThreadLocalRandom.current());
    }

    public static List<MediaDto> choose(MediaDto anchor, List<MediaDto> candidates, MediaViewerProfile profile) {
        return choose(anchor, candidates, profile, ThreadLocalRandom.current());
    }

    public static List<MediaDto> choose(MediaDto anchor, List<MediaDto> candidates, MediaViewerProfile profile,
                                        RandomGenerator random) {
        boolean personalized = profile != null && !profile.isEmpty();
        Set<String> anchorMembers = members(anchor);
        Set<String> anchorKeywords = keywords(anchor.getTitle());
        LocalDate anchorDate = date(anchor.getPublishedOn());
        Set<String> seen = new HashSet<>();
        seen.add(anchor.getYoutubeId());
        List<WeightedVideo> pool = candidates.stream()
                .filter(video -> anchor.getTab().equals(video.getTab()))
                .filter(video -> video.getYoutubeId() != null && !video.getYoutubeId().isBlank())
                .filter(video -> !personalized || !profile.inPlaylist(video.getYoutubeId()))
                .filter(video -> seen.add(video.getYoutubeId()))
                .map(video -> {
                    Set<String> videoMembers = members(video);
                    long matchedMembers = videoMembers.stream().filter(anchorMembers::contains).count();
                    double castWeight = 6.0 * matchedMembers / Math.max(1, Math.max(anchorMembers.size(), videoMembers.size()));
                    Set<String> videoKeywords = keywords(video.getTitle());
                    long matchedKeywords = videoKeywords.stream().filter(anchorKeywords::contains).count();
                    LocalDate videoDate = date(video.getPublishedOn());
                    double dateWeight = anchorDate == null || videoDate == null ? 0.0
                            : 1.0 / (1.0 + Math.abs(ChronoUnit.DAYS.between(anchorDate, videoDate)) / 30.0);
                    double weight = 1.0 + castWeight + Math.min(matchedKeywords, 4) + dateWeight;
                    if (!personalized) return new WeightedVideo(video, weight, weight);
                    double multiplier = profile.viewingMultiplier(video.getYoutubeId());
                    return new WeightedVideo(video, weight * multiplier,
                            (weight + profile.preference(video, videoMembers, videoKeywords)) * multiplier);
                })
                .toList();
        if (!personalized || pool.size() < 5) return sample(pool, random, 5, false);

        MediaDto exploration = sample(pool, random, 1, true).get(0);
        List<MediaDto> chosen = new ArrayList<>(sample(
                pool.stream().filter(row -> row.video() != exploration).toList(), random, 4, false));
        chosen.add(exploration);
        return List.copyOf(chosen);
    }

    private static List<MediaDto> sample(List<WeightedVideo> pool, RandomGenerator random, int limit, boolean explore) {
        // Independent exponential scores sample without replacement in proportion to weight.
        return pool.stream()
                .map(row -> new RankedVideo(row.video(), -Math.log1p(-random.nextDouble())
                        / (explore ? row.baseWeight() : row.personalizedWeight())))
                .sorted(Comparator.comparingDouble(RankedVideo::score))
                .limit(limit)
                .map(RankedVideo::video)
                .toList();
    }

    static Set<String> members(MediaDto video) {
        String names = video.getArtistNames();
        if (names == null || names.isBlank()) {
            List<String> lineup = MemberPortraitOptions.koreanOrder();
            return MediaHashtags.tags(video.getTitle(), null).stream()
                    .mapToInt(MemberPortraitOptions::memberIndex)
                    .filter(index -> index < lineup.size())
                    .mapToObj(lineup::get)
                    .collect(Collectors.toSet());
        }
        return Arrays.stream(names.split(","))
                .map(MemberPortraitOptions::memberName)
                .filter(name -> !name.isBlank())
                .collect(Collectors.toSet());
    }

    static Set<String> keywords(String title) {
        if (title == null || title.isBlank()) return Set.of();
        return Arrays.stream(title.toLowerCase(Locale.ROOT).split("[^\\p{L}]+"))
                .filter(word -> word.length() >= 2 && !COMMON_WORDS.contains(word))
                .collect(Collectors.toSet());
    }

    private static LocalDate date(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private record WeightedVideo(MediaDto video, double baseWeight, double personalizedWeight) {}
    private record RankedVideo(MediaDto video, double score) {}
}
