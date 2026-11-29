package com.example.triplesweb.media;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * 제목·설명·해시태그에 나온 케미명과 유닛명을 출연 멤버로 펼친다.
 * 짧은 이름이 더 긴 이름 안에 끼어 맞지 않게 경계를 본다.
 */
public final class MediaGroupMentions {
    private static final String[] PARTICLES = {
            "이랑", "하고", "에서", "에게", "한테", "으로",
            "의", "은", "는", "이", "가", "을", "를", "와", "과", "도", "만", "로", "에", "랑"
    };

    private MediaGroupMentions() {}

    public record Group(String alias, List<String> members) {}

    public static List<String> membersIn(String title, String description, List<Group> groups) {
        String text = fold(title) + "\n" + fold(description);
        if (text.isBlank() || groups == null || groups.isEmpty()) return List.of();
        String compact = text.replace(" ", "").replace("\n", "");
        List<Group> ordered = new ArrayList<>();
        for (Group group : groups) {
            if (group == null || group.members() == null || group.members().isEmpty()) continue;
            for (String alias : aliases(group.alias())) {
                ordered.add(new Group(alias, group.members()));
            }
        }
        ordered.sort(Comparator.comparingInt((Group group) -> group.alias().length()).reversed());
        LinkedHashSet<String> found = new LinkedHashSet<>();
        for (Group group : ordered) {
            if (!mentioned(text, compact, group.alias())) continue;
            for (String member : group.members()) {
                if (member != null && !member.isBlank()) found.add(member.trim());
            }
        }
        return List.copyOf(found);
    }

    private static List<String> aliases(String raw) {
        if (raw == null || raw.isBlank()) return List.of();
        Set<String> names = new LinkedHashSet<>();
        addAlias(names, raw);
        if (raw.indexOf('\n') >= 0) {
            addAlias(names, raw.replace("\n", ""));
            for (String line : raw.split("\n")) addAlias(names, line);
        }
        return List.copyOf(names);
    }

    private static void addAlias(Set<String> names, String raw) {
        String alias = raw == null ? "" : raw.replace('\n', ' ').replaceAll("\\s+", " ").trim();
        String compact = alias.toLowerCase(Locale.ROOT).replace(" ", "");
        if (compact.length() < 2) return;
        if (compact.equals("triples") || compact.equals("트리플에스") || compact.matches("s\\d+")) return;
        names.add(alias);
    }

    private static boolean mentioned(String text, String compact, String alias) {
        String needle = alias.toLowerCase(Locale.ROOT);
        String squashed = needle.replace(" ", "");
        if (hashtag(text, squashed)) return true;
        if (bounded(text, needle)) return true;
        return !squashed.equals(needle) && bounded(compact, squashed);
    }

    private static boolean hashtag(String text, String alias) {
        String tag = "#" + alias;
        int from = 0;
        while (from < text.length()) {
            int at = text.indexOf(tag, from);
            if (at < 0) return false;
            int end = at + tag.length();
            if (end >= text.length() || !isNameChar(text.charAt(end))) return true;
            from = at + 1;
        }
        return false;
    }

    private static boolean bounded(String text, String needle) {
        if (needle.isEmpty()) return false;
        int from = 0;
        while (from <= text.length() - needle.length()) {
            int at = text.indexOf(needle, from);
            if (at < 0) return false;
            int end = at + needle.length();
            boolean before = at == 0 || !isNameChar(text.charAt(at - 1));
            boolean after = end >= text.length() || !isNameChar(text.charAt(end)) || particle(text, end);
            if (before && after) return true;
            from = at + 1;
        }
        return false;
    }

    private static boolean particle(String text, int index) {
        String tail = text.substring(index);
        for (String particle : PARTICLES) {
            if (!tail.startsWith(particle)) continue;
            int end = index + particle.length();
            return end >= text.length() || !isNameChar(text.charAt(end));
        }
        return false;
    }

    private static boolean isNameChar(char value) {
        return Character.isLetterOrDigit(value) || (value >= '가' && value <= '힣');
    }

    private static String fold(String value) {
        return value == null ? "" : value.toLowerCase(Locale.ROOT);
    }
}
