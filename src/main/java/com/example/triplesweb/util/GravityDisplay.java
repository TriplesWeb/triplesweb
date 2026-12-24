package com.example.triplesweb.util;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** 한국 시간 표시용 모델. API 원본 날짜와 식별자는 변경하지 않는다. */
public final class GravityDisplay {
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter SORT_TIME = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ss.SSSSSSSSS");
    private static final Pattern SEARCH_SPACES = Pattern.compile("[\\p{IsWhite_Space}\\uFEFF\\p{Cc}]+");
    private static final Pattern WORD_TOKENS = Pattern.compile("[\\p{L}\\p{N}]+");
    private static final Map<String, String> KOREAN_NAMES = TripleSMembers.NAME_EN_BY_KO.entrySet().stream()
            .collect(java.util.stream.Collectors.toUnmodifiableMap(entry -> normalize(entry.getValue()), Map.Entry::getKey));
    private record DateValue(LocalDate date, LocalTime time) {}

    private GravityDisplay() {}

    public static Map<String, Object> gravity(Map<String, Object> source) {
        Map<String, Object> view = new LinkedHashMap<>(source);
        Object rawStatus = source.get("statusLabel");
        String status = rawStatus instanceof String s && !s.isBlank() ? s : "상태 미정";
        view.put("statusLabel", status);
        view.put("statusClass", switch (status) {
            case "진행 중" -> "ongoing";
            case "예정" -> "upcoming";
            case "종료" -> "ended";
            default -> "unknown";
        });
        view.put("periodLabel", range(source.get("entireStartDate"), source.get("entireEndDate")));
        return view;
    }

    public static LocalDateTime start(Object raw) {
        DateValue value = parse(raw);
        return value == null ? null : value.date().atTime(value.time() == null ? LocalTime.MIDNIGHT : value.time());
    }

    public static String sortTime(LocalDateTime value) {
        return value == null ? "" : SORT_TIME.format(value);
    }

    public static String normalize(String value) {
        if (value == null || value.isEmpty()) return "";
        String normalized = Normalizer.normalize(value, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
        return SEARCH_SPACES.matcher(normalized).replaceAll(" ").strip();
    }

    public static String koreanName(String name) {
        return KOREAN_NAMES.getOrDefault(normalize(name), "");
    }

    /** 단어 단위로 정확히 일치하는 영문 멤버 이름만 한글 이름으로 추출한다. */
    public static List<String> koreanNamesIn(String text) {
        String normalized = normalize(text);
        if (normalized.isEmpty()) return List.of();
        Set<String> found = new LinkedHashSet<>();
        Matcher matcher = WORD_TOKENS.matcher(normalized);
        while (matcher.find()) {
            String ko = KOREAN_NAMES.get(matcher.group());
            if (ko != null) found.add(ko);
        }
        return List.copyOf(found);
    }

    public static String englishName(String koreanName) {
        return koreanName == null ? null : TripleSMembers.NAME_EN_BY_KO.get(koreanName);
    }

    public static String number(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    public static String percent(long value, long total) {
        return String.format(Locale.ROOT, "%.1f", ratio(value, total));
    }

    public static String percentStyle(long value, long total) {
        double clamped = Math.max(0.0, Math.min(100.0, ratio(value, total)));
        return String.format(Locale.ROOT, "%.2f", clamped);
    }

    public static double ratio(long value, long total) {
        return total > 0 ? 100.0 * value / total : 0;
    }

    public static String formatTick(long value) {
        if (value <= 0) return "0";
        if (value >= 10_000) {
            if (value % 10_000 == 0) return number(value / 10_000) + "만";
            if (value % 1_000 == 0) {
                return number(value / 10_000) + "." + ((value % 10_000) / 1_000) + "만";
            }
        }
        return number(value);
    }

    public static Map<String, Object> poll(Map<String, Object> source) {
        Map<String, Object> view = new LinkedHashMap<>(source);
        view.put("periodLabel", range(source.get("startDate"), source.get("endDate")));
        DateValue reveal = parse(source.get("revealDate"));
        view.put("revealLabel", reveal == null ? "일정 미정" : full(reveal));
        return view;
    }

    public static String range(Object startValue, Object endValue) {
        DateValue start = parse(startValue), end = parse(endValue);
        if (start == null && end == null) return "일정 미정";
        if (start == null) return "시작 미정 ~ " + full(end);
        if (end == null) return full(start) + " ~ 종료 미정";
        if (start.date().equals(end.date())) {
            if (start.time() == null && end.time() == null) return start.date().toString();
            if (start.time() != null && end.time() != null) return full(start) + " ~ " + TIME.format(end.time());
        }
        return full(start) + " ~ " + full(end);
    }

    private static String full(DateValue value) {
        return value.date() + (value.time() == null ? "" : " " + TIME.format(value.time()));
    }

    private static DateValue parse(Object raw) {
        if (raw == null || raw.toString().isBlank()) return null;
        String value = raw.toString().trim();
        try {
            var date = OffsetDateTime.parse(value).atZoneSameInstant(KST);
            return new DateValue(date.toLocalDate(), date.toLocalTime());
        } catch (DateTimeParseException ignored) { }
        try {
            // 오프셋 없는 API 시각은 한국 현지 시각으로 취급한다.
            var date = LocalDateTime.parse(value);
            return new DateValue(date.toLocalDate(), date.toLocalTime());
        } catch (DateTimeParseException ignored) { }
        try {
            return new DateValue(LocalDate.parse(value), null);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }
}
