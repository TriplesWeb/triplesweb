package com.example.triplesweb.controller;

import com.example.triplesweb.dto.CalendarDecorationDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.CalendarDecorationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDate;
import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(CalendarDecorationController.class)
@org.springframework.context.annotation.Import({com.example.triplesweb.service.SiteCalendarService.class, com.example.triplesweb.config.ClockConfig.class})
@AutoConfigureMockMvc(addFilters = false)
class CalendarDecorationControllerTest {
    @MockitoBean com.example.triplesweb.repository.ScheduleRepository schedules;
    @MockitoBean com.example.triplesweb.service.ArtistSnapshotService artistSnapshot;
    @Autowired MockMvc mvc;
    @MockitoBean CalendarDecorationService decorations;
    @MockitoBean ArtistRepository artists;
    @MockitoBean AboutAdminAuth adminAuth;

    @Test
    void repeatsMemberBirthdayInsideTheRequestedRange() throws Exception {
        Artist artist = new Artist();
        artist.setArtistId(7L);
        artist.setName("윤서연");
        artist.setBirthDate("2002.08.06");
        artist.setColor("#22aeff");
        when(artists.findAll()).thenReturn(List.of(artist));

        mvc.perform(get("/api/schedule/decorations/birthdays")
                        .param("start", "2026-08-01")
                        .param("end", "2026-08-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("윤서연 생일"))
                .andExpect(jsonPath("$[0].start").value("2026-08-06"))
                .andExpect(jsonPath("$[0].kind").value("BIRTHDAY"))
                .andExpect(jsonPath("$[0].color").value("#22aeff"))
                .andExpect(jsonPath("$[0].description").doesNotExist());
    }

    @Test
    void skipsFebruary29InANonLeapYear() throws Exception {
        Artist artist = new Artist();
        artist.setArtistId(8L);
        artist.setName("김나경");
        artist.setBirthDate("2000-02-29");
        when(artists.findAll()).thenReturn(List.of(artist));

        mvc.perform(get("/api/schedule/decorations/birthdays")
                        .param("start", "2026-02-01")
                        .param("end", "2026-02-28"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void rejectsABirthdayRangeLongerThan400Days() throws Exception {
        mvc.perform(get("/api/schedule/decorations/birthdays")
                        .param("start", "2026-01-01")
                        .param("end", "2027-03-01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("생일 조회 기간은 400일 이내여야 합니다."));
    }

    @Test
    void attachesBiteImageFromTheEnglishMemberOrder() throws Exception {
        Artist artist = birthdayArtist(2L, "정혜린", "hyerin", "2007.04.12", "#9200ff");
        when(artists.findAll()).thenReturn(List.of(artist));

        mvc.perform(get("/api/schedule/decorations/birthdays")
                        .param("start", "2026-04-01")
                        .param("end", "2026-04-30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("정혜린 생일"))
                .andExpect(jsonPath("$[0].imageUrl").value("/images/artist/bite/2.png"))
                .andExpect(jsonPath("$[0].color").value("#9200ff"));
    }

    @Test
    void omitsBiteImageWhenTheEnglishNameIsNotAMember() throws Exception {
        when(artists.findAll()).thenReturn(List.of(birthdayArtist(99L, "손님", "guest", "2001-01-01", "#00f5d4")));

        mvc.perform(get("/api/schedule/decorations/birthdays")
                        .param("start", "2026-01-01")
                        .param("end", "2026-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].title").value("손님 생일"))
                .andExpect(jsonPath("$[0].imageUrl").doesNotExist());
    }

    @Test
    void returnsSharedBirthdaysInMemberOrderOnAllThreeDates() throws Exception {
        when(artists.findAll()).thenReturn(List.of(
                birthdayArtist(14L, "박소현", "sohyun", "2002-10-13", "#00f5d4"),
                birthdayArtist(12L, "곽연지", "yeonji", "2008-01-08", "#00f5d4"),
                birthdayArtist(17L, "린", "lynn", "2006-04-12", "#00f5d4"),
                birthdayArtist(10L, "서다현", "dahyun", "2003-01-08", "#00f5d4"),
                birthdayArtist(2L, "정혜린", "hyerin", "2007-04-12", "#00f5d4"),
                birthdayArtist(7L, "김나경", "nakyoung", "2002-10-13", "#00f5d4")));

        mvc.perform(get("/api/schedule/decorations/birthdays")
                        .param("start", "2026-01-01")
                        .param("end", "2026-10-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].start").value("2026-01-08"))
                .andExpect(jsonPath("$[0].title").value("서다현 생일"))
                .andExpect(jsonPath("$[0].imageUrl").value("/images/artist/bite/10.png"))
                .andExpect(jsonPath("$[1].title").value("곽연지 생일"))
                .andExpect(jsonPath("$[1].imageUrl").value("/images/artist/bite/12.png"))
                .andExpect(jsonPath("$[2].start").value("2026-04-12"))
                .andExpect(jsonPath("$[2].title").value("정혜린 생일"))
                .andExpect(jsonPath("$[2].imageUrl").value("/images/artist/bite/2.png"))
                .andExpect(jsonPath("$[3].title").value("린 생일"))
                .andExpect(jsonPath("$[3].imageUrl").value("/images/artist/bite/17.png"))
                .andExpect(jsonPath("$[4].start").value("2026-10-13"))
                .andExpect(jsonPath("$[4].title").value("김나경 생일"))
                .andExpect(jsonPath("$[4].imageUrl").value("/images/artist/bite/7.png"))
                .andExpect(jsonPath("$[5].title").value("박소현 생일"))
                .andExpect(jsonPath("$[5].imageUrl").value("/images/artist/bite/14.png"));
    }

    @Test
    void repeatsAUnitAnniversaryOnlyAfterItsFirstDate() throws Exception {
        when(decorations.findAll()).thenReturn(List.of(new CalendarDecorationDto(
                12L, "AAA 기념일", "UNIT", LocalDate.of(2022, 10, 28),
                "ACID ANGEL OF ASIA", "AAA 기념일", null, "#00f5d4", true)));

        mvc.perform(get("/api/schedule/decorations/events")
                        .param("start", "2021-10-01")
                        .param("end", "2021-10-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());

        mvc.perform(get("/api/schedule/decorations/events")
                        .param("start", "2026-10-01")
                        .param("end", "2026-10-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value("decoration-12-2026"))
                .andExpect(jsonPath("$[0].start").value("2026-10-28"))
                .andExpect(jsonPath("$[0].repeatYearly").value(true))
                .andExpect(jsonPath("$[0].imageUrl").doesNotExist());
    }

    @Test
    void keepsAOneTimeDecorationInItsOriginalYear() throws Exception {
        when(decorations.findAll()).thenReturn(List.of(new CalendarDecorationDto(
                4L, "일회성", "ANNIVERSARY", LocalDate.of(2024, 3, 2),
                null, "", null, "#00f5d4", false)));

        mvc.perform(get("/api/schedule/decorations/events")
                        .param("start", "2026-03-01")
                        .param("end", "2026-03-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    @Test
    void skipsFebruary29DecorationInANonLeapYear() throws Exception {
        when(decorations.findAll()).thenReturn(List.of(new CalendarDecorationDto(
                13L, "윤일 기념일", "ANNIVERSARY", LocalDate.of(2024, 2, 29),
                null, "", null, "#00f5d4", true)));

        mvc.perform(get("/api/schedule/decorations/events")
                        .param("start", "2025-02-01")
                        .param("end", "2025-02-28"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }

    private Artist birthdayArtist(long id, String name, String engName, String birthDate, String color) {
        Artist artist = new Artist();
        artist.setArtistId(id);
        artist.setName(name);
        artist.setEngName(engName);
        artist.setBirthDate(birthDate);
        artist.setColor(color);
        return artist;
    }
}
