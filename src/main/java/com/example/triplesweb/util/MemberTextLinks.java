package com.example.triplesweb.util;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Artist;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** 미디어 문장 안의 멤버 이름·활동명을 멤버 페이지 링크로 바꾼다. */
public final class MemberTextLinks {
    private static final Pattern MEMBER_NUMBER = Pattern.compile("(?i)^s0*\\d{1,2}$");

    private MemberTextLinks() {}

    public record Alias(String text, long artistId) {}

    public static List<Alias> aliases(List<Artist> artists) {
        Map<String, Alias> byKey = new LinkedHashMap<>();
        if (artists == null) return List.of();
        for (Artist artist : artists) {
            if (artist == null || artist.getArtistId() == null) continue;
            add(byKey, artist.getArtistId(), artist.getName());
            add(byKey, artist.getArtistId(), artist.getEngName());
            add(byKey, artist.getArtistId(), artist.getRealName());
            if (artist.getName() != null) {
                for (String alias : MemberPortraitOptions.memberAliases(artist.getName())) {
                    add(byKey, artist.getArtistId(), alias);
                }
            }
        }
        List<Alias> list = new ArrayList<>(byKey.values());
        list.sort(Comparator.comparingInt((Alias alias) -> alias.text().length()).reversed());
        return list;
    }

    public static void apply(MediaDto video, List<Alias> aliases) {
        if (video == null) return;
        video.setLinkedTitle(html(video.getTitle(), aliases, false));
        video.setLinkedHeading(html(video.getTitle(), aliases, true));
        video.setLinkedDescription(html(video.getDescription(), aliases, true));
    }

    /** 본문은 이스케이프하고, 이름만 링크로 넣는다. 카드 안에서는 겹치는 a를 피하려고 span을 쓴다. */
    public static String html(String raw, List<Alias> aliases, boolean anchor) {
        if (raw == null || raw.isEmpty()) return "";
        if (aliases == null || aliases.isEmpty()) return escape(raw);
        StringBuilder out = new StringBuilder(raw.length() + 32);
        int index = 0;
        while (index < raw.length()) {
            Alias found = matchAt(raw, index, aliases);
            if (found == null) {
                out.append(escape(String.valueOf(raw.charAt(index))));
                index++;
                continue;
            }
            int end = index + found.text().length();
            appendLink(out, raw.substring(index, end), found.artistId(), anchor);
            index = end;
        }
        return out.toString();
    }

    private static void add(Map<String, Alias> byKey, long artistId, String raw) {
        if (raw == null) return;
        String text = raw.trim();
        if (text.length() < 2 || MEMBER_NUMBER.matcher(text).matches()) return;
        byKey.putIfAbsent(text.toLowerCase(Locale.ROOT), new Alias(text, artistId));
    }

    private static Alias matchAt(String raw, int index, List<Alias> aliases) {
        for (Alias alias : aliases) {
            int end = index + alias.text().length();
            if (end > raw.length()) continue;
            if (!raw.regionMatches(true, index, alias.text(), 0, alias.text().length())) continue;
            if (insideLongerName(raw, index, end, aliases)) continue;
            if (latin(alias.text()) && latinJoined(raw, index, end)) continue;
            return alias;
        }
        return null;
    }

    /** 김유연 안의 유연처럼, 더 긴 이름에 들어 있는 조각은 링크하지 않는다. */
    private static boolean insideLongerName(String raw, int start, int end, List<Alias> aliases) {
        for (Alias alias : aliases) {
            int length = alias.text().length();
            if (length <= end - start) continue;
            int from = end - length;
            if (from < 0 || from >= start) continue;
            if (from + length > raw.length()) continue;
            if (raw.regionMatches(true, from, alias.text(), 0, length)) return true;
        }
        return false;
    }

    private static boolean latin(String text) {
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c > 127 || !Character.isLetterOrDigit(c)) return false;
        }
        return true;
    }

    private static boolean latinJoined(String raw, int start, int end) {
        if (start > 0 && latinChar(raw.charAt(start - 1))) return true;
        return end < raw.length() && latinChar(raw.charAt(end));
    }

    private static boolean latinChar(char c) {
        return c <= 127 && Character.isLetterOrDigit(c);
    }

    private static void appendLink(StringBuilder out, String visible, long artistId, boolean anchor) {
        String href = "/about/members/" + artistId;
        if (anchor) {
            out.append("<a class=\"media-member-link\" href=\"").append(href).append("\">");
        } else {
            out.append("<span class=\"media-member-link\" role=\"link\" tabindex=\"0\" data-member-href=\"")
                    .append(href).append("\">");
        }
        out.append(escape(visible));
        out.append(anchor ? "</a>" : "</span>");
    }

    private static String escape(String raw) {
        StringBuilder out = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            switch (raw.charAt(i)) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&#39;");
                default -> out.append(raw.charAt(i));
            }
        }
        return out.toString();
    }
}
