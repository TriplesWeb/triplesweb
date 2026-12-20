package com.example.triplesweb.media;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.function.Predicate;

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

    /** 케미·유닛 이름을 한 번만 펼쳐 둔 검색표. 영상마다 다시 정렬하지 않는다. */
    public record Prepared(List<Needle> needles) {
        public static final Prepared EMPTY = new Prepared(List.of());

        public Prepared {
            needles = needles == null ? List.of() : List.copyOf(needles);
        }
    }

    public record Needle(String folded, String squashed, List<String> members) {}

    public static Prepared prepare(List<Group> groups) {
        if (groups == null || groups.isEmpty()) return Prepared.EMPTY;
        List<Needle> ordered = new ArrayList<>();
        for (Group group : groups) {
            if (group == null || group.members() == null || group.members().isEmpty()) continue;
            for (String alias : aliases(group.alias())) {
                String folded = alias.toLowerCase(Locale.ROOT);
                ordered.add(new Needle(folded, folded.replace(" ", ""), group.members()));
            }
        }
        ordered.sort(Comparator.comparingInt((Needle needle) -> needle.folded().length()).reversed());
        return new Prepared(ordered);
    }

    public static List<String> membersIn(String title, String description, List<Group> groups) {
        return membersIn(title, description, prepare(groups));
    }

    public static List<String> membersIn(String title, String description, Prepared prepared) {
        if (prepared == null || prepared.needles().isEmpty()) return List.of();
        String text = fold(title) + "\n" + fold(description);
        if (text.isBlank()) return List.of();
        String compact = text.replace(" ", "").replace("\n", "");
        LinkedHashSet<String> found = new LinkedHashSet<>();
        for (Needle needle : prepared.needles()) {
            if (!mentioned(text, compact, needle)) continue;
            for (String member : needle.members()) {
                if (member != null && !member.isBlank()) found.add(member.trim());
            }
        }
        return List.copyOf(found);
    }

    /** 한 영상에서 여러 그룹의 일치 여부를 확인할 때 정규화된 텍스트를 재사용한다. */
    public static Predicate<Prepared> matcher(String title, String description) {
        String text = fold(title) + "\n" + fold(description);
        String compact = text.replace(" ", "").replace("\n", "");
        return prepared -> prepared.needles().stream().anyMatch(needle -> mentioned(text, compact, needle));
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

    private static boolean mentioned(String text, String compact, Needle needle) {
        if (hashtag(text, needle.squashed())) return true;
        if (bounded(text, needle.folded())) return true;
        return !needle.squashed().equals(needle.folded()) && bounded(compact, needle.squashed());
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
