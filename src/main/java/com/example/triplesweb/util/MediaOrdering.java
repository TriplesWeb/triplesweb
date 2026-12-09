package com.example.triplesweb.util;

import com.example.triplesweb.dto.MediaDto;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.function.Function;
import java.util.List;
import java.util.Locale;

/** 공식 미디어 목록의 날짜·길이·조회수 정렬. */
public final class MediaOrdering {
    private MediaOrdering() {}

    public static void sort(List<MediaDto> videos, String sort) {
        Comparator<MediaDto> newestId = Comparator.comparing(MediaOrdering::id, Comparator.reverseOrder());
        Comparator<MediaDto> oldestId = Comparator.comparing(MediaOrdering::id);
        switch (sort == null ? "latest" : sort) {
            case "oldest" -> sortBy(videos, MediaOrdering::published, Comparator.naturalOrder(), oldestId);
            case "views" -> videos.sort(Comparator
                    .comparingLong(MediaOrdering::views).reversed()
                    .thenComparing(newestId));
            case "viewsAsc" -> videos.sort(Comparator
                    .comparingLong(MediaOrdering::views)
                    .thenComparing(oldestId));
            case "short" -> sortBy(videos, MediaOrdering::seconds, Comparator.naturalOrder(), oldestId);
            case "long" -> sortBy(videos, MediaOrdering::seconds, Comparator.reverseOrder(), newestId);
            case "registered" -> videos.sort(newestId);
            default -> sortBy(videos, MediaOrdering::published, Comparator.reverseOrder(), newestId);
        }
    }

    private static <T> void sortBy(List<MediaDto> videos, Function<MediaDto, T> key,
                                   Comparator<T> order, Comparator<MediaDto> tieBreaker) {
        List<SortItem<T>> items = new ArrayList<>(videos.size());
        for (MediaDto video : videos) {
            items.add(new SortItem<>(video, key.apply(video)));
        }
        items.sort(Comparator.comparing(SortItem<T>::key, Comparator.nullsLast(order))
                .thenComparing(SortItem::video, tieBreaker));
        var target = videos.listIterator();
        for (SortItem<T> item : items) {
            target.next();
            target.set(item.video());
        }
    }

    private record SortItem<T>(MediaDto video, T key) {}

    public static boolean isShort(String duration) {
        Integer seconds = durationSeconds(duration);
        return seconds != null && seconds > 0 && seconds <= 60;
    }

    /**
     * 목록 조회가 돌려주는 공개일. Hibernate가 {@link LocalDate}로 넘기면 그대로 쓰고,
     * JDBC 날짜로 넘기면 그 날짜를 유지한다. 모르는 값은 null.
     */
    public static LocalDate localDate(Object value) {
        if (value instanceof LocalDate date) return date;
        if (value instanceof java.sql.Date date) return date.toLocalDate();
        if (value instanceof java.sql.Timestamp date) return date.toLocalDateTime().toLocalDate();
        if (value instanceof LocalDateTime date) return date.toLocalDate();
        if (value instanceof java.util.Date date) {
            return date.toInstant().atZone(ZoneId.systemDefault()).toLocalDate();
        }
        if (value instanceof CharSequence text) return parseDate(text.toString());
        return null;
    }

    public static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim();
        if (value.length() >= 10 && (value.charAt(4) == '.' || value.charAt(4) == '/')) {
            value = value.substring(0, 10).replace('.', '-').replace('/', '-');
        }
        try {
            return LocalDate.parse(value.length() >= 10 ? value.substring(0, 10) : value);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    public static Integer durationSeconds(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String[] parts = raw.trim().split(":");
        try {
            if (parts.length == 2) return Integer.parseInt(parts[0]) * 60 + Integer.parseInt(parts[1]);
            if (parts.length == 3) {
                return Integer.parseInt(parts[0]) * 3600
                        + Integer.parseInt(parts[1]) * 60
                        + Integer.parseInt(parts[2]);
            }
        } catch (NumberFormatException ex) {
            return null;
        }
        return null;
    }

    public static String memberKey(String name) {
        if (name == null) return "";
        return name.trim().toLowerCase(Locale.ROOT).replace(" ", "");
    }

    private static LocalDate published(MediaDto video) {
        return video == null ? null : parseDate(video.getPublishedOn());
    }

    private static long views(MediaDto video) {
        return video == null || video.getViews() == null ? 0L : video.getViews();
    }

    private static Integer seconds(MediaDto video) {
        return video == null ? null : durationSeconds(video.getDuration());
    }

    private static long id(MediaDto video) {
        return video == null || video.getId() == null ? 0L : video.getId();
    }
}
