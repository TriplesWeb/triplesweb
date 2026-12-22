package com.example.triplesweb.media;

import java.text.Normalizer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

public final class MediaKeywordChannels {
    public record Rule(String keyword, String channelId, String handle) {
        public boolean matches(String label) {
            return normalize(label).contains(normalize(keyword));
        }
    }

    private static final List<Rule> RULES = List.of(
            new Rule("나서지유", MediaSubsection.NASEOJIYU_CHANNEL, "@naseojiyu"));

    private MediaKeywordChannels() {}

    public static boolean designated(String channelId) {
        return configuredRule(channelId) != null;
    }

    static Rule configuredRule(String channelId) {
        return RULES.stream().filter(rule -> rule.channelId().equals(channelId)).findFirst().orElse(null);
    }

    public static Map<String, Rule> active(List<MediaKeywordPlacement.Tab> tabs) {
        return RULES.stream().filter(rule -> tabs.stream().anyMatch(tab -> rule.matches(tab.label())
                        || tab.subsections().stream().anyMatch(sub -> rule.matches(sub.label()))))
                .collect(Collectors.toUnmodifiableMap(Rule::channelId, Function.identity()));
    }

    private static String normalize(String label) {
        return label == null ? "" : Normalizer.normalize(label, Normalizer.Form.NFC)
                .toLowerCase(Locale.ROOT).replaceAll("(?U)\\s+", "");
    }
}
