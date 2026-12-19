package com.example.triplesweb.media;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.service.MediaShortsPolicy;
import com.example.triplesweb.util.MemberPortraitOptions;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 제목·설명의 해시태그와 본명·활동명으로 출연 멤버를 고른다. 이름이 없는 단체 활동은 24명이다. */
public final class MediaStoredCast {
    private static final Pattern CHUNK = Pattern.compile("[\\p{L}\\p{M}]+");
    private static final Pattern PARTICLE = Pattern.compile("(?<=[가-힣])(?:이랑|에게|와|과|의|이|가|은|는|을|를|도|랑|님|양)$");
    private static final Pattern NUMBER_TAG = Pattern.compile("s[0-9]+");
    private static final Set<String> GROUP_TABS = Set.of("mv", "signal", "behind", "secret", "music");
    private static final Set<String> BROADCAST_CHANNELS = Set.of(
            MediaSubsection.THE_SHOW_CHANNEL,
            MediaSubsection.SHOW_CHAMP_CHANNEL,
            MediaSubsection.MCOUNTDOWN_CHANNEL,
            MediaSubsection.MUSIC_BANK_CHANNEL,
            MediaSubsection.MUSIC_CORE_CHANNEL,
            MediaSubsection.INKIGAYO_CHANNEL);

    private MediaStoredCast() {}

    public static Set<Artist> assign(String title, String description, String channelId, String tab,
                                      String subsection, String officialChannelId, List<Artist> artists) {
        Set<Artist> named = match(title, description, artists);
        if (!named.isEmpty()) return named;
        if (!unnamedGroupActivity(title, description, channelId, tab, subsection, officialChannelId)) return Set.of();
        return fullLineup(artists);
    }

    public static Set<Artist> match(String title, String description, List<Artist> artists) {
        Set<Artist> matched = new LinkedHashSet<>();
        if (artists == null || artists.isEmpty()) return matched;
        Set<String> tokens = chunks(title, description);
        for (String token : List.copyOf(tokens)) {
            String stem = PARTICLE.matcher(token).replaceFirst("");
            if (stem.length() >= 2) tokens.add(stem);
        }
        List<String> tagged = MediaHashtags.taggedTripleSMembers(title, description);
        for (Artist artist : artists) {
            if (artist == null) continue;
            if (taggedHit(artist, tagged) || nameHit(tokens, artist)) matched.add(artist);
        }
        return matched;
    }

    static boolean unnamedGroupActivity(String title, String description, String channelId, String tab,
                                        String subsection, String officialChannelId) {
        if (MediaHashtags.looksFanMade(title, description)) return false;
        if ("solo".equals(subsection) || chunks(title, description).contains("개인")) return false;
        if (MediaSubsection.isMemberChannel(channelId)) return false;
        boolean fancam = "fancam".equals(tab) || MediaShortsPolicy.fancamUpload(title, description);
        boolean groupFancam = "group".equals(subsection) || chunks(title, description).contains("단체");
        if (fancam && !groupFancam && !MediaShortsPolicy.hasBothGroupMarks(title, description)
                && !sameChannel(channelId, officialChannelId)) {
            return false;
        }
        if (sameChannel(channelId, officialChannelId) || BROADCAST_CHANNELS.contains(channelId)) return true;
        if (MediaShortsPolicy.hasBothGroupMarks(title, description)) return true;
        return GROUP_TABS.contains(tab) && MediaHashtags.mentionsTripleS(title, description);
    }

    static Set<Artist> fullLineup(List<Artist> artists) {
        if (artists == null) return Set.of();
        Artist[] slots = new Artist[24];
        for (Artist artist : artists) {
            if (artist == null) continue;
            int index = MemberPortraitOptions.memberIndex(artist.getName());
            if (index < 24 && slots[index] == null) slots[index] = artist;
        }
        Set<Artist> lineup = new LinkedHashSet<>();
        for (Artist artist : slots) {
            if (artist == null) return Set.of();
            lineup.add(artist);
        }
        return lineup;
    }

    private static boolean sameChannel(String channelId, String officialChannelId) {
        return channelId != null && officialChannelId != null && !officialChannelId.isBlank()
                && officialChannelId.equals(channelId);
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
