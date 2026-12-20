package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;

import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

public final class MediaViewerProfile {
    static final double RANK_DECAY = 0.92;
    static final double PLAYLIST_WEIGHT = 2.0;
    private static final double RECENT_VIEW_MIN_WEIGHT = 0.25;
    private static final double MEMBER_WEIGHT = 4.0;
    private static final double KEYWORD_WEIGHT = 3.0;
    private static final double TAB_WEIGHT = 2.0;
    private static final double SUBSECTION_WEIGHT = 1.5;

    private record Subsection(String tab, String key) {}

    private final Map<String, Double> history = new LinkedHashMap<>();
    private final Set<String> playlist;
    private final Map<String, Double> members = new HashMap<>();
    private final Map<String, Double> keywords = new HashMap<>();
    private final Map<String, Double> tabs = new HashMap<>();
    private final Map<Subsection, Double> subsections = new HashMap<>();

    public MediaViewerProfile(List<String> historyIds, List<String> playlistIds, Map<String, MediaDto> catalog) {
        List<String> knownHistory = historyIds.stream().filter(catalog::containsKey).distinct().toList();
        List<String> knownPlaylist = playlistIds.stream().filter(catalog::containsKey).distinct().toList();
        playlist = Set.copyOf(knownPlaylist);
        for (int rank = 0; rank < knownHistory.size(); rank++) {
            String id = knownHistory.get(rank);
            double weight = Math.pow(RANK_DECAY, rank);
            history.put(id, weight);
            add(catalog.get(id), weight);
        }
        for (int rank = 0; rank < knownPlaylist.size(); rank++) {
            add(catalog.get(knownPlaylist.get(rank)), PLAYLIST_WEIGHT * Math.pow(RANK_DECAY, rank));
        }
        normalize(members);
        normalize(keywords);
        normalize(tabs);
        normalize(subsections);
    }

    boolean isEmpty() {
        return history.isEmpty() && playlist.isEmpty();
    }

    boolean inPlaylist(String id) {
        return playlist.contains(id);
    }

    double viewingMultiplier(String id) {
        return 1.0 - (1.0 - RECENT_VIEW_MIN_WEIGHT) * history.getOrDefault(id, 0.0);
    }

    double preference(MediaDto video, Set<String> cast, Set<String> words) {
        return MEMBER_WEIGHT * overlap(members, cast)
                + KEYWORD_WEIGHT * overlap(keywords, words)
                + TAB_WEIGHT * tabs.getOrDefault(video.getTab(), 0.0)
                + SUBSECTION_WEIGHT * overlap(subsections, subsections(video));
    }

    private void add(MediaDto video, double weight) {
        MediaRecommendations.members(video).forEach(key -> members.merge(key, weight, Double::sum));
        MediaRecommendations.keywords(video.getTitle()).forEach(key -> keywords.merge(key, weight, Double::sum));
        if (video.getTab() != null && !video.getTab().isBlank()) tabs.merge(video.getTab(), weight, Double::sum);
        subsections(video).forEach(key -> subsections.merge(key, weight, Double::sum));
    }

    private static Set<Subsection> subsections(MediaDto video) {
        if (video.getSubsection() == null) return Set.of();
        return Arrays.stream(video.getSubsection().split(","))
                .map(String::strip)
                .filter(key -> !key.isEmpty())
                .map(key -> new Subsection(video.getTab(), key))
                .collect(Collectors.toSet());
    }

    private static <K> void normalize(Map<K, Double> weights) {
        double sum = weights.values().stream().mapToDouble(Double::doubleValue).sum();
        weights.replaceAll((key, weight) -> weight / sum);
    }

    private static <K> double overlap(Map<K, Double> weights, Set<K> keys) {
        return keys.stream().mapToDouble(key -> weights.getOrDefault(key, 0.0)).sum();
    }
}
