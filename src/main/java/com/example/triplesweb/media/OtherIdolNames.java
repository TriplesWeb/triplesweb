package com.example.triplesweb.media;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 나무위키 걸그룹·보이그룹 목록의 그룹명. 트리플에스와 멤버 이름, 두 글자 미만 영문은 빼 둔다.
 * 롱폼 제목에 이 이름이 있으면 자동 수집하지 않는다.
 */
public final class OtherIdolNames {
    private static final Pattern NAMES = compile();

    private static final Pattern ASSOCIATED_MEMBER = Pattern.compile("[\\s_]+(?:[가-힣]{2,}|[a-z]+)(?![a-z0-9가-힣])");

    private OtherIdolNames() {}

    public static boolean inTitle(String title) {
        if (title == null || title.isBlank() || NAMES == null) return false;
        String folded = Normalizer.normalize(title, Normalizer.Form.NFC).toLowerCase(Locale.ROOT);
        return NAMES.matcher(folded).find();
    }

    static String withoutAssociatedMember(String title) {
        if (NAMES == null) return title;
        var matches = NAMES.matcher(title);
        StringBuilder result = new StringBuilder(title);
        while (matches.find()) {
            var associated = ASSOCIATED_MEMBER.matcher(title).region(matches.end(), title.length());
            if (associated.lookingAt()) result.replace(matches.start(), associated.end(),
                    " ".repeat(associated.end() - matches.start()));
        }
        return result.toString();
    }

    private static Pattern compile() {
        InputStream input = OtherIdolNames.class.getResourceAsStream("/media/other-idol-names.txt");
        if (input == null) throw new IllegalStateException("다른 아이돌 이름 목록이 없습니다.");
        List<String> names = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                String name = line.trim();
                if (name.isEmpty() || name.startsWith("#")) continue;
                names.add(name.toLowerCase(Locale.ROOT));
            }
        } catch (java.io.IOException ex) {
            throw new IllegalStateException("다른 아이돌 이름 목록을 읽지 못했습니다.", ex);
        }
        names.sort(Comparator.comparingInt(String::length).reversed());
        String latin = names.stream().filter(OtherIdolNames::latinName).map(Pattern::quote)
                .reduce((left, right) -> left + "|" + right).orElse("");
        String hangul = names.stream().filter(name -> !latinName(name)).map(Pattern::quote)
                .reduce((left, right) -> left + "|" + right).orElse("");
        StringBuilder pattern = new StringBuilder();
        if (!latin.isEmpty()) {
            pattern.append("(?<![a-z0-9])(?:").append(latin).append(")(?![a-z0-9])");
        }
        if (!hangul.isEmpty()) {
            if (pattern.length() > 0) pattern.append('|');
            pattern.append("(?<![\\p{L}\\p{N}])(?:").append(hangul).append(")(?![\\p{L}\\p{N}])");
        }
        if (pattern.length() == 0) return null;
        return Pattern.compile(pattern.toString());
    }

    /** 영문 이름은 뒤에 붙는 한국어 조사(IVE와)도 제목으로 본다. */
    private static boolean latinName(String name) {
        return name.codePoints().allMatch(code -> code < 128);
    }
}
