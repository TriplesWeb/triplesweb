package com.example.triplesweb.controller;

import com.example.triplesweb.SecurityConfig;
import com.example.triplesweb.config.ClockConfig;
import com.example.triplesweb.dto.CalendarDecorationDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Schedule;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.ScheduleRepository;
import com.example.triplesweb.service.ArtistSnapshotService;
import com.example.triplesweb.service.CalendarDecorationService;
import com.example.triplesweb.service.SiteCalendarService;
import com.example.triplesweb.service.SiteSearchService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({ScheduleFeedController.class, SearchController.class})
@Import({SecurityConfig.class, SiteCalendarService.class, ClockConfig.class})
class ScheduleSearchPublicApiTest {
    @Autowired MockMvc mvc;
    @MockitoBean ArtistRepository artists;
    @MockitoBean ArtistSnapshotService snapshot;
    @MockitoBean ScheduleRepository schedules;
    @MockitoBean CalendarDecorationService decorations;
    @MockitoBean SiteSearchService search;

    @Test void servesAllSourcesWithInclusiveItemEndsAndExclusiveQueryEnd() throws Exception {
        LocalDate start = LocalDate.of(2026, 12, 20);
        LocalDate end = LocalDate.of(2027, 1, 9);
        Schedule schedule = new Schedule("2026 tripleS [ANDLESS] 시카고", start, start.plusDays(3));
        schedule.setId(4L);
        when(schedules.findOverlapping(start, end, null)).thenReturn(List.of(schedule));
        when(snapshot.findAll()).thenReturn(List.of(
                artist(16L, "카에데", "2005-12-20"),
                artist(10L, "서다현", "2003-01-08")));
        when(decorations.findAll()).thenReturn(List.of(new CalendarDecorationDto(7L, "NXT 기념일",
                "UNIT", LocalDate.of(2023, 12, 20), "NXT", "", null, "#123456", true)));
        mvc.perform(get("/api/schedule/feed").param("start", start.toString()).param("end", end.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].kind", org.hamcrest.Matchers.contains("SCHEDULE", "UNIT", "BIRTHDAY", "BIRTHDAY")))
                .andExpect(jsonPath("$[0].end").value("2026-12-23"))
                .andExpect(jsonPath("$[0].shortTitle").value("[ANDLESS]"))
                .andExpect(jsonPath("$[0].href").value("/schedule/4"))
                .andExpect(jsonPath("$[1].shortTitle").value("NXT"))
                .andExpect(jsonPath("$[2].shortTitle").value("카에데"))
                .andExpect(jsonPath("$[3].shortTitle").value("다현"))
                .andExpect(jsonPath("$[3].href").value("/schedule?date=2027-01-08"));
    }

    @Test void keepsLeapDayWhenScheduleSourceFails() throws Exception {
        when(schedules.findOverlapping(any(), any(), isNull())).thenThrow(IllegalStateException.class);
        when(snapshot.findAll()).thenReturn(List.of(artist(25L, "시험", "2000-02-29")));
        mvc.perform(get("/api/schedule/feed").param("start", "2028-02-28").param("end", "2028-03-01"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].start").value("2028-02-29"));
    }

    @Test void rejectsInvalidReversedAndOversizedRanges() throws Exception {
        for (String end : List.of("bad", "2026-12-19", "2028-01-28")) {
            mvc.perform(get("/api/schedule/feed").param("start", "2026-12-20").param("end", end))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test void anonymousSuggestionsReturnPublicLinks() throws Exception {
        when(search.suggest("총공")).thenReturn(List.of(new SiteSearchService.Suggestion("총공", "바로가기", "/info/voting")));
        mvc.perform(get("/api/search/suggest").param("q", "총공"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].href").value("/info/voting"));
    }

    private static Artist artist(long id, String name, String birthday) {
        Artist artist = new Artist();
        artist.setArtistId(id);
        artist.setName(name);
        artist.setBirthDate(birthday);
        return artist;
    }
}
