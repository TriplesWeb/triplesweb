package com.example.triplesweb.media;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.util.MemberPortraitOptions;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 제목·설명의 해시태그와 본명·활동명으로 출연 멤버를 고른다. */
public final class MediaStoredCast {
    private static final Pattern CHUNK = Pattern.compile("[\\p{L}\\p{M}]+");
    private static final Pattern NUMBER_TAG = Pattern.compile("s[0-9]+");

    private MediaStoredCast() {}

    public static Set<Artist> match(String title, String description, List<Artist> artists) {
        Set<Artist> matched = new LinkedHashSet<>();
        if (artists == null || artists.isEmpty()) return matched;
        Set<String> tokens = chunks(title, description);
        List<String> tagged = MediaHashtags.taggedTripleSMembers(title, description);
        for (Artist artist : artists) {
            if (artist == null) continue;
            if (taggedHit(artist, tagged) || nameHit(tokens, artist)) matched.add(artist);
        }
        return matched;
    }

    private static boolean taggedHit(Artist artist, List<String> tagged) {
        int artistIndex = MemberPortraitOptions.memberIndex(artist.getName());
        for (String name : tagged) {
            if (name == null || name.isBlank()) continue;
            if (name.equals(artist.getName())) return true;
            int taggedIndex = MemberPortraitOptions.memberIndex(name);
            if (artistIndex < 24 && artistIndex == taggedIndex) return true;
        }
        return false;
    }

    private static boolean nameHit(Set<String> tokens, Artist artist) {
        if (fieldHit(tokens, artist.getName()) || fieldHit(tokens, artist.getEngName())
                || fieldHit(tokens, artist.getRealName())) {
            return true;
        }
        int index = MemberPortraitOptions.memberIndex(artist.getName());
        if (index >= 24) return false;
        for (String alias : MemberPortraitOptions.memberAliases(artist.getName())) {
            if (alias == null || alias.length() < 2 || NUMBER_TAG.matcher(alias).matches()) continue;
            if (tokens.contains(alias)) return true;
        }
        return false;
    }

    private static boolean fieldHit(Set<String> tokens, String raw) {
        if (raw == null || raw.isBlank()) return false;
        String compact = String.join("", chunks(raw));
        if (compact.length() >= 2 && tokens.contains(compact)) return true;
        for (String token : chunks(raw)) {
            if (token.length() >= 2 && tokens.contains(token)) return true;
        }
        return false;
    }

    private static Set<String> chunks(String... parts) {
        Set<String> tokens = new LinkedHashSet<>();
        StringBuilder text = new StringBuilder();
        for (String part : parts) {
            if (part == null || part.isBlank()) continue;
            if (!text.isEmpty()) text.append(' ');
            text.append(part);
        }
        Matcher matcher = CHUNK.matcher(text.toString().toLowerCase(Locale.ROOT));
        while (matcher.find()) tokens.add(matcher.group());
        return tokens;
    }
}
