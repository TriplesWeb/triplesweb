package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.TimeZone;

import static org.assertj.core.api.Assertions.assertThat;

class MediaSyncWindowTest {
    @Test
    void quietBoundsAreKstRegardlessOfServerDefaultZone() {
        TimeZone previous = TimeZone.getDefault();
        try {
            TimeZone.setDefault(TimeZone.getTimeZone("UTC"));
            assertThat(window("2026-12-19T15:00:59Z").isQuiet()).isFalse();
            assertThat(window("2026-12-19T15:01:00Z").isQuiet()).isTrue();
            assertThat(window("2026-12-19T22:59:59Z").isQuiet()).isTrue();
            assertThat(window("2026-12-19T23:00:00Z").isQuiet()).isFalse();

            TimeZone.setDefault(TimeZone.getTimeZone("America/Los_Angeles"));
            assertThat(window("2026-12-19T15:00:59Z").isQuiet()).isFalse();
            assertThat(window("2026-12-19T15:01:00Z").isQuiet()).isTrue();
            assertThat(window("2026-12-19T22:59:59Z").isQuiet()).isTrue();
            assertThat(window("2026-12-19T23:00:00Z").isQuiet()).isFalse();
        } finally {
            TimeZone.setDefault(previous);
        }
    }

    @Test
    void nextActiveStartIsEightAmKst() {
        MediaSyncWindow quiet = window("2026-12-19T16:00:00Z");
        assertThat(quiet.nextActiveStart()).isEqualTo(Instant.parse("2026-12-19T23:00:00Z"));
        MediaSyncWindow active = window("2026-12-20T03:00:00Z");
        assertThat(active.nextActiveStart()).isEqualTo(Instant.parse("2026-12-20T03:00:00Z"));
    }

    private static MediaSyncWindow window(String instant) {
        return new MediaSyncWindow(Clock.fixed(Instant.parse(instant), ZoneOffset.UTC));
    }
}
