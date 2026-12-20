package com.example.triplesweb.service;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;

/** KST 조용한 시간대. 서버 기본 시간대와 관계없이 Asia/Seoul로 판정한다. */
@Component
public class MediaSyncWindow {
    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter HM = DateTimeFormatter.ofPattern("HH:mm");

    private final Clock clock;

    @Value("${media.sync.quiet-enabled:true}")
    private boolean quietEnabled = true;

    @Value("${media.sync.quiet-start:00:01}")
    private String quietStart = "00:01";

    @Value("${media.sync.quiet-end:08:00}")
    private String quietEnd = "08:00";

    @Autowired
    public MediaSyncWindow(Clock clock) {
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public boolean isQuiet() {
        return isQuiet(clock.instant());
    }

    public boolean isQuiet(Instant instant) {
        if (!quietEnabled || instant == null) return false;
        LocalTime time = instant.atZone(SEOUL).toLocalTime();
        LocalTime start = parse(quietStart, LocalTime.of(0, 1));
        LocalTime end = parse(quietEnd, LocalTime.of(8, 0));
        if (start.equals(end)) return false;
        if (start.isBefore(end)) return !time.isBefore(start) && time.isBefore(end);
        return !time.isBefore(start) || time.isBefore(end);
    }

    public Instant nextActiveStart() {
        return nextActiveStart(clock.instant());
    }

    public Instant nextActiveStart(Instant instant) {
        Instant now = instant == null ? clock.instant() : instant;
        if (!isQuiet(now)) return now;
        LocalTime end = parse(quietEnd, LocalTime.of(8, 0));
        ZonedDateTime seoul = now.atZone(SEOUL);
        ZonedDateTime candidate = seoul.toLocalDate().atTime(end).atZone(SEOUL);
        if (!candidate.toInstant().isAfter(now)) candidate = candidate.plusDays(1);
        return candidate.toInstant();
    }

    public String quietStart() {
        return quietStart;
    }

    public String quietEnd() {
        return quietEnd;
    }

    public boolean quietEnabled() {
        return quietEnabled;
    }

    private static LocalTime parse(String raw, LocalTime fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return LocalTime.parse(raw.trim(), HM);
        } catch (DateTimeParseException ignored) {
            return fallback;
        }
    }
}
