package com.example.triplesweb.util;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

public record SearchQuery(String phrase, List<String> tokens, String raw, boolean reduced) {
    private static final Pattern SEPARATOR = Pattern.compile("[^\\p{L}\\p{N}%_\\\\]+");
    private static final Pattern MEMBER_NUMBER = Pattern.compile("s[0-9]{1,2}");
    private static final Pattern LETTER_OR_DIGIT = Pattern.compile("[\\p{L}\\p{N}]");
    private static final AtomicLong NORMALIZE_COUNT = new AtomicLong();
    private static final IndexedField EMPTY = new IndexedField("", "", "", "", new String[0], new String[0]);

    /** 미리 정규화한 검색 필드. 비교할 때 NFKC·정규식을 다시 돌리지 않는다. */
    public record IndexedField(String compact, String normalized, String compactNoSpace,
                               String normalizedNoSpace, String[] compactWords, String[] normalizedWords) {}

    public static SearchQuery of(String rawInput) {
        String clipped = rawInput == null ? "" : rawInput.substring(0, Math.min(rawInput.length(), 160));
        String raw = compact(clipped);
        String text = normalize(clipped);
        List<String> tokens = Arrays.stream(text.split(" ")).filter(token -> !token.isEmpty())
                .limit(8).map(token -> token.substring(0, Math.min(token.length(), 64))).toList();
        boolean reduced = !raw.isEmpty() && (tokens.isEmpty() || !lettersAndDigits(raw).equals(String.join("", tokens)));
        String phrase = tokens.isEmpty() ? raw : String.join(" ", tokens);
        return new SearchQuery(phrase, tokens, raw, reduced);
    }

    public static String compact(String value) {
        NORMALIZE_COUNT.incrementAndGet();
        if (value == null) return "";
        return Normalizer.normalize(value, Normalizer.Form.NFKC)
                .toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").strip();
    }

    public static String normalize(String value) {
        if (value == null) return "";
        return SEPARATOR.matcher(compact(value)).replaceAll(" ").strip();
    }

    public static IndexedField index(String value) {
        if (value == null || value.isEmpty()) return EMPTY;
        String compacted = compact(value);
        String normalized = SEPARATOR.matcher(compacted).replaceAll(" ").strip();
        return new IndexedField(compacted, normalized, compacted.replace(" ", ""),
                normalized.replace(" ", ""), words(compacted), words(normalized));
    }

    public static IndexedField[] indexAll(String... fields) {
        if (fields == null || fields.length == 0) return new IndexedField[0];
        IndexedField[] indexed = new IndexedField[fields.length];
        for (int i = 0; i < fields.length; i++) indexed[i] = index(fields[i]);
        return indexed;
    }

    public static long normalizeCount() {
        return NORMALIZE_COUNT.get();
    }

    public static void resetNormalizeCount() {
        NORMALIZE_COUNT.set(0);
    }

    public boolean usableTokens() {
        return tokens.stream().anyMatch(token -> LETTER_OR_DIGIT.matcher(token).find());
    }

    public boolean phraseIn(String value) {
        return phraseIn(index(value));
    }

    public boolean phraseIn(IndexedField field) {
        if (raw.isEmpty() || field == null) return false;
        if (reduced && field.compact().contains(raw)) return true;
        if (tokens.isEmpty()) return field.compact().contains(raw);
        return tokens.size() == 1 && MEMBER_NUMBER.matcher(phrase).matches()
                ? containsWord(field.normalizedWords(), phrase) : field.normalized().contains(phrase);
    }

    public boolean matches(String... fields) {
        return matches(indexAll(fields));
    }

    public boolean matches(IndexedField... fields) {
        if (raw.isEmpty()) return false;
        if (usableTokens()) {
            for (IndexedField field : fields) if (phraseIn(field)) return true;
            if (tokens.stream().allMatch(token -> tokenIn(token, fields))) return true;
            if (tokens.stream().noneMatch(token -> MEMBER_NUMBER.matcher(token).matches())
                    && containsNoSpace(fields, phrase.replace(" ", ""))) {
                return true;
            }
        }
        if (tokens.isEmpty() || reduced) {
            String needle = raw;
            for (IndexedField field : fields) {
                if (field != null && field.compact().contains(needle)) return true;
            }
        }
        return false;
    }

    public boolean exact(String... fields) {
        return exact(indexAll(fields));
    }

    public boolean exact(IndexedField... fields) {
        if (raw.isEmpty()) return false;
        String rawNoSpace = raw.replace(" ", "");
        for (IndexedField field : fields) {
            if (field == null || field.compact().isBlank()) continue;
            if (field.compact().equals(raw) || field.compactNoSpace().equals(rawNoSpace)
                    || (!phrase.isEmpty() && field.normalized().equals(phrase))) return true;
        }
        return false;
    }

    public boolean prefix(String... fields) {
        return prefix(indexAll(fields));
    }

    public boolean prefix(IndexedField... fields) {
        if (raw.isEmpty()) return false;
        String rawNoSpace = raw.replace(" ", "");
        for (IndexedField field : fields) {
            if (field == null || field.compact().isBlank()) continue;
            if (field.compact().startsWith(raw) || field.compactNoSpace().startsWith(rawNoSpace)
                    || (!phrase.isEmpty() && field.normalized().startsWith(phrase))) return true;
            for (String word : field.compactWords()) {
                if (word.startsWith(raw)) return true;
            }
            for (String word : field.normalizedWords()) {
                if (!phrase.isEmpty() && word.startsWith(phrase)) return true;
            }
        }
        return false;
    }

    public int rank(String... fields) {
        return rank(indexAll(fields));
    }

    public int rank(IndexedField... fields) {
        if (exact(fields)) return 0;
        if (prefix(fields)) return 1;
        return matches(fields) ? 2 : 3;
    }

    public static boolean tokenIn(String token, String field) {
        return tokenIn(token, index(field));
    }

    public static boolean tokenIn(String token, IndexedField field) {
        if (field == null) return false;
        return MEMBER_NUMBER.matcher(token).matches()
                ? containsWord(field.normalizedWords(), token)
                : field.normalized().contains(token) || field.normalizedNoSpace().contains(token);
    }

    public static String likePattern(String literal) {
        return "%" + literal.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }

    private boolean tokenIn(String token, IndexedField[] fields) {
        for (IndexedField field : fields) if (tokenIn(token, field)) return true;
        return false;
    }

    private static boolean containsNoSpace(IndexedField[] fields, String phraseNoSpace) {
        for (IndexedField field : fields) {
            if (field != null && field.normalizedNoSpace().contains(phraseNoSpace)) return true;
        }
        return false;
    }

    private static boolean containsWord(String[] words, String token) {
        for (String word : words) if (word.equals(token)) return true;
        return false;
    }

    private static String[] words(String value) {
        return value.isEmpty() ? new String[0] : value.split(" ");
    }

    private static String lettersAndDigits(String value) {
        StringBuilder kept = new StringBuilder();
        value.codePoints().filter(Character::isLetterOrDigit).forEach(kept::appendCodePoint);
        return kept.toString();
    }
}
