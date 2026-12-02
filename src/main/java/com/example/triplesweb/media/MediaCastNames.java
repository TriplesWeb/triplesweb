package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.util.MediaOrdering;
import com.example.triplesweb.util.MemberPortraitOptions;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiFunction;

/** 저장된 출연에 제목·설명·해시태그의 멤버, 케미, 유닛 구성원을 보탠다. */
public final class MediaCastNames {
    private MediaCastNames() {}

    public static String expand(MediaDto video, String extraDescription,
                                BiFunction<String, String, List<String>> groups) {
        if (video == null) return "";
        List<String> names = new ArrayList<>(splitNames(video.getArtistNames()));
        if (MemberPortraitOptions.coversFullLineup(names)) return String.join(",", names);
        LinkedHashSet<String> existing = new LinkedHashSet<>();
        for (String name : names) existing.add(MediaOrdering.memberKey(MemberPortraitOptions.memberName(name)));
        String description = joinText(video.getDescription(), extraDescription);
        addCast(names, existing, MediaHashtags.taggedTripleSMembers(video.getTitle(), description));
        if (groups != null) addCast(names, existing, groups.apply(video.getTitle(), description));
        return String.join(",", names);
    }

    private static void addCast(List<String> names, Set<String> existing, List<String> extra) {
        if (extra == null) return;
        for (String name : extra) {
            if (name == null || name.isBlank()) continue;
            if (existing.add(MediaOrdering.memberKey(MemberPortraitOptions.memberName(name)))) names.add(name.trim());
        }
    }

    private static String joinText(String first, String second) {
        String left = first == null ? "" : first;
        String right = second == null ? "" : second;
        if (left.isBlank()) return right;
        if (right.isBlank()) return left;
        return left + "\n" + right;
    }

    private static List<String> splitNames(String names) {
        if (names == null || names.isBlank()) return List.of();
        return java.util.Arrays.stream(names.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();
    }
}
