package com.example.triplesweb.infra;

import com.example.triplesweb.service.MediaSyncWindow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;

@Component
public class YoutubeQuotaBudget {
    private static final Logger log = LoggerFactory.getLogger(YoutubeQuotaBudget.class);
    private static final int EXPECTED_PLAYLIST_AND_REFRESH_UNITS = 960 + 1440;

    public enum Work { DISCOVERY, SEARCH, REFRESH, LIVE_VIEW }
    public enum State { OK, SEARCH_AND_VIEWS_PAUSED, QUOTA_PAUSED }

    private final MediaSyncWindow window;
    private final LocalDate startupDay;
    private final long startupUnits;
    private final long dailyBudget;
    private final long searchBudget;
    private final long liveViewBudget;
    private State loggedState = State.OK;
    private LocalDate loggedDay;
    private final EnumSet<Work> loggedLimits = EnumSet.noneOf(Work.class);

    public YoutubeQuotaBudget(Clock clock, MediaSyncWindow window,
                              @Value("${media.sync.quota-daily-budget:8500}") long dailyBudget,
                              @Value("${media.sync.search-daily-units:4000}") long searchBudget,
                              @Value("${media.sync.live-view-daily-units:1500}") long liveViewBudget) {
        this.window = window;
        this.dailyBudget = dailyBudget;
        this.searchBudget = searchBudget;
        this.liveViewBudget = liveViewBudget;
        Instant now = clock.instant();
        startupDay = now.atZone(YoutubeDataApiClient.PACIFIC).toLocalDate();
        Instant start = startupDay.atStartOfDay(YoutubeDataApiClient.PACIFIC).toInstant();
        Instant end = startupDay.plusDays(1).atStartOfDay(YoutubeDataApiClient.PACIFIC).toInstant();
        // Estimate half the fixed daily spend for the elapsed active fraction of this Pacific day.
        // This gives discovery headroom after a restart without treating memory counters as complete.
        long active = activeSeconds(start, end);
        startupUnits = active == 0 ? 0 : Math.round(
                activeSeconds(start, now) / (double) active
                        * (EXPECTED_PLAYLIST_AND_REFRESH_UNITS + searchBudget) / 2);
    }

    private long activeSeconds(Instant start, Instant end) {
        long seconds = 0;
        for (Instant minute = start; minute.isBefore(end); minute = minute.plusSeconds(60)) {
            if (!window.isQuiet(minute)) seconds += Math.min(60, Duration.between(minute, end).getSeconds());
        }
        return seconds;
    }

    long startupUnits(LocalDate day) {
        return startupDay.equals(day) ? startupUnits : 0;
    }

    public long dailyBudget() {
        return dailyBudget;
    }

    State state(LocalDate day, long used, boolean quotaPaused, boolean restored) {
        if (quotaPaused) return State.QUOTA_PAUSED;
        return used + (restored ? 0 : startupUnits(day)) >= dailyBudget ? State.SEARCH_AND_VIEWS_PAUSED : State.OK;
    }

    boolean allow(Work work, int cost, LocalDate day, Instant now, long used, long searchUsed, long liveUsed,
                  boolean quotaPaused, boolean restored) {
        State state = state(day, used, quotaPaused, restored);
        if (state != loggedState) {
            loggedState = state;
            if (state != State.QUOTA_PAUSED) log.info("YouTube quota governor state {}", state);
        }
        if (!day.equals(loggedDay)) {
            loggedDay = day;
            loggedLimits.clear();
        }
        if (state == State.QUOTA_PAUSED) return false;
        if (work == Work.DISCOVERY) return true;
        if (state != State.OK || used + (restored ? 0 : startupUnits(day)) + cost > dailyBudget) return false;
        if ((work == Work.REFRESH || work == Work.LIVE_VIEW) && window.isQuiet(now)) return false;
        boolean withinLimit = switch (work) {
            case SEARCH -> searchUsed + cost <= searchBudget;
            case LIVE_VIEW -> liveUsed + cost <= liveViewBudget;
            case REFRESH, DISCOVERY -> true;
        };
        if (!withinLimit && loggedLimits.add(work)) log.info("YouTube daily quota limit reached for {}", work);
        return withinLimit;
    }
}
