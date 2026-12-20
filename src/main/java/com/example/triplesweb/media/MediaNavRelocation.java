package com.example.triplesweb.media;

import java.math.BigInteger;
import java.text.Normalizer;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Stream;

/** Plans relocation for an administrator's deletion using a pre-deletion navigation snapshot. */
public final class MediaNavRelocation {
    public static final double SIMILARITY_THRESHOLD = 0.5;
    public static final String POOL_TAB = "pool";
    private static final Pattern NUMBER = Pattern.compile("[0-9]+");
    private static final List<Set<String>> SYNONYMS = List.of(
            Set.of("음방", "음악방송"), Set.of("뮤비", "뮤직비디오", "mv"),
            Set.of("직캠", "팬캠", "fancam"), Set.of("비하인드", "behind"),
            Set.of("시그널", "signal"), Set.of("티저", "teaser"));
    private static final Destination POOL = new Destination(POOL_TAB, null);

    public record Label(String key, String name, int order) {}
    public record Tab(Label label, List<Label> subsections) {}
    public record Destination(String tab, String subsection) {}

    private static final Comparator<Label> ORDER =
            Comparator.comparingInt(Label::order).thenComparing(Label::key);

    private final List<Tab> tabs;

    public MediaNavRelocation(List<Tab> tabs) {
        this.tabs = tabs.stream().filter(tab -> eligible(tab.label()))
                .map(tab -> new Tab(tab.label(), tab.subsections().stream()
                        .filter(MediaNavRelocation::eligible).sorted(ORDER).toList()))
                .sorted(Comparator.comparing(Tab::label, ORDER)).toList();
    }

    /** Applies to every stored subsection in the deleted tab, including null. */
    public Function<String, Destination> deleteTab(String key) {
        Tab deleted = tab(key);
        List<Tab> remaining = otherTabs(key);
        Tab target = bestTab(deleted.label().name(), remaining);
        if (target == null) {
            target = remaining.stream().filter(tab -> other(tab.label())).findFirst().orElse(null);
        }
        if (target != null) {
            Tab destination = target;
            Map<String, String> mapped = new HashMap<>();
            for (Label old : deleted.subsections()) {
                mapped.put(old.key(), mappedSubsection(old.name(), destination.subsections()));
            }
            String fallback = otherKey(destination.subsections());
            return stored -> {
                Set<String> keys = new LinkedHashSet<>();
                for (String old : keys(stored)) {
                    String next = mapped.getOrDefault(old, fallback);
                    if (!next.isEmpty()) keys.add(next);
                }
                return new Destination(destination.label().key(), String.join(",", keys));
            };
        }
        Destination fallback = remaining.stream()
                .filter(tab -> compact(tab.label().name()).contains("트리플에스콘텐츠"))
                .map(tab -> new Destination(tab.label().key(), otherKey(tab.subsections())))
                .filter(destination -> !destination.subsection().isEmpty())
                .findFirst().orElse(POOL);
        return stored -> fallback;
    }

    /** Returns null for stored subsections unaffected by the deletion. */
    public Function<String, Destination> deleteSubsection(String tabKey, String subKey) {
        Tab parent = tab(tabKey);
        String name = parent.subsections().stream().filter(sub -> sub.key().equals(subKey))
                .findFirst().orElseThrow().name();
        List<Label> remaining = parent.subsections().stream().filter(sub -> !sub.key().equals(subKey)).toList();
        Destination fallback = singleSubsectionDestination(tabKey, name, remaining);
        return stored -> {
            List<String> keys = keys(stored);
            if (!keys.contains(subKey)) return null;
            List<String> kept = keys.stream().filter(key -> !key.equals(subKey)).toList();
            return kept.isEmpty() ? fallback : new Destination(tabKey, String.join(",", kept));
        };
    }

    private Destination singleSubsectionDestination(String tabKey, String name, List<Label> remaining) {
        Label sibling = best(name, remaining);
        if (sibling != null) return new Destination(tabKey, sibling.key());
        Tab target = bestTab(name, otherTabs(tabKey));
        if (target != null) {
            return new Destination(target.label().key(), mappedSubsection(name, target.subsections()));
        }
        return new Destination(tabKey, remaining.stream().filter(MediaNavRelocation::other).findFirst()
                .or(() -> remaining.stream().findFirst()).map(Label::key).orElse(""));
    }

    private Tab tab(String key) {
        return tabs.stream().filter(tab -> tab.label().key().equals(key)).findFirst().orElseThrow();
    }

    private List<Tab> otherTabs(String key) {
        return tabs.stream().filter(tab -> !tab.label().key().equals(key)).toList();
    }

    private static Tab bestTab(String name, List<Tab> candidates) {
        Label label = best(name, candidates.stream().map(Tab::label).toList());
        return candidates.stream().filter(tab -> tab.label().equals(label)).findFirst().orElse(null);
    }

    private static String mappedSubsection(String name, List<Label> candidates) {
        Label similar = best(name, candidates);
        return similar != null ? similar.key() : otherKey(candidates);
    }

    private static String otherKey(List<Label> candidates) {
        return candidates.stream().filter(MediaNavRelocation::other).map(Label::key).findFirst().orElse("");
    }

    private static boolean other(Label label) {
        return compact(label.name()).contains("기타");
    }

    private static boolean eligible(Label label) {
        return !POOL_TAB.equals(label.key()) && !"all".equals(label.key());
    }

    private static List<String> keys(String stored) {
        return stored == null ? List.of() : Stream.of(stored.split(","))
                .map(String::trim).filter(key -> !key.isEmpty()).toList();
    }

    private record Match(Label label, double score, BigInteger distance) {}

    private static Label best(String name, List<Label> candidates) {
        BigInteger number = number(name);
        return candidates.stream()
                .map(label -> new Match(label, score(name, label.name()), distance(number, label.name())))
                .filter(match -> match.score() >= SIMILARITY_THRESHOLD)
                .min(Comparator.comparingDouble(Match::score).reversed()
                        .thenComparing(Match::distance, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(Match::label, ORDER))
                .map(Match::label).orElse(null);
    }

    private static BigInteger number(String name) {
        if (name == null || name.isBlank()) return null;
        var matcher = NUMBER.matcher(name);
        return matcher.find() ? new BigInteger(matcher.group()) : null;
    }

    private static BigInteger distance(BigInteger source, String name) {
        BigInteger target = number(name);
        return source == null || target == null ? null : source.subtract(target).abs();
    }

    private static String compact(String label) {
        if (label == null || label.isBlank()) return "";
        return MediaUploadPlacement.compact(Normalizer.normalize(label, Normalizer.Form.NFC));
    }

    static double score(String left, String right) {
        String a = compact(left);
        String b = compact(right);
        if (a.equals(b)) return 1;
        int shorter = Math.min(a.length(), b.length());
        if (shorter < 2) return 0;
        if (SYNONYMS.stream().anyMatch(group -> group.contains(a) && group.contains(b))) return 0.9;
        if (a.contains(b) || b.contains(a)) return 0.6 + 0.3 * shorter / Math.max(a.length(), b.length());

        Map<String, Integer> counts = new HashMap<>();
        for (int i = 1; i < a.length(); i++) counts.merge(a.substring(i - 1, i + 1), 1, Integer::sum);
        int shared = 0;
        for (int i = 1; i < b.length(); i++) {
            String pair = b.substring(i - 1, i + 1);
            if (counts.getOrDefault(pair, 0) <= 0) continue;
            counts.merge(pair, -1, Integer::sum);
            shared++;
        }
        return 2.0 * shared / (a.length() + b.length() - 2);
    }
}
