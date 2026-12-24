package com.example.triplesweb.controller;

import com.example.triplesweb.config.MustacheConfig;
import com.example.triplesweb.service.GravityService;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest({GravityController.class, CosmoGravityDetailController.class, GravityApiController.class})
@AutoConfigureMockMvc(addFilters = false)
@Import(MustacheConfig.class)
class GravityControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean GravityService service;
    private GravityService archive;

    @BeforeEach void archive() throws Exception {
        archive = new GravityService(new ObjectMapper());
        var entries = archive.fetchGravityList("tripleS");
        entries.forEach(entry -> entry.put("statusLabel", "종료"));
        when(service.fetchGravityList("tripleS")).thenReturn(entries);
        when(service.fetchGravityDetails(anyLong())).thenAnswer(call -> archive.fetchGravityDetails(call.getArgument(0)));
        when(service.toMap(any())).thenAnswer(call -> archive.toMap((JsonNode) call.getArgument(0)));
    }

    @Test void commonFiltersPreview() throws Exception {
        var folder = Path.of("build/perf-pages");
        Files.createDirectories(folder);
        var list = mvc.perform(get("/cosmo/gravity")).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-objekt-dropdown"))).andReturn();
        Files.writeString(folder.resolve("gravity.html"), list.getResponse().getContentAsString());
        var stats = mvc.perform(get("/cosmo/gravity?view=stats")).andExpect(status().isOk()).andReturn();
        Files.writeString(folder.resolve("gravity-stats.html"), stats.getResponse().getContentAsString());
        var stats2025 = mvc.perform(get("/cosmo/gravity?view=stats&year=2025")).andExpect(status().isOk()).andReturn();
        Files.writeString(folder.resolve("gravity-stats-2025.html"), stats2025.getResponse().getContentAsString());
        var detail = mvc.perform(get("/cosmo/gravity/257")).andExpect(status().isOk()).andReturn();
        Files.writeString(folder.resolve("gravity-detail.html"), detail.getResponse().getContentAsString());
        var detailCombo = mvc.perform(get("/cosmo/gravity/10?pollId=69")).andExpect(status().isOk()).andReturn();
        Files.writeString(folder.resolve("gravity-detail-10-69.html"), detailCombo.getResponse().getContentAsString());
    }

    @Test void listRendersServerOptionsCutoffAndEscapesTitle() throws Exception {
        mvc.perform(get("/cosmo/gravity?view=unknown&year=invalid")).andExpect(status().isOk())
                .andExpect(content().string(containsString("2026-11-27까지 시작한 그래비티 기준")))
                .andExpect(content().string(containsString("ar-panel ar-toolbar")))
                .andExpect(content().string(containsString("objekt-filter-label")))
                .andExpect(content().string(containsString("data-search-clear")))
                .andExpect(content().string(containsString("한국 시간 기준")))
                .andExpect(content().string(not(containsString("(한국 시간)"))))
                .andExpect(content().string(containsString("ga-metrics--header")))
                .andExpect(content().string(containsString("그랜드 그래비티 (47)")))
                .andExpect(content().string(containsString("진행 중 (0)")))
                .andExpect(content().string(containsString("2025년 (54)")))
                .andExpect(content().string(containsString("52,184 COMO")))
                .andExpect(content().string(containsString("&lt;ANDLESS&gt;")))
                .andExpect(content().string(not(containsString("<ANDLESS>"))))
                .andExpect(content().string(not(containsString("진행 중·예정"))))
                .andExpect(content().string(containsString("/fonts/site-icons.ttf")))
                .andExpect(content().string(containsString("siteAdminLoginForm")));
    }

    @Test void listShowsActiveAreaAndKoreanTimeWhenApplicable() throws Exception {
        when(service.fetchGravityList("tripleS")).thenReturn(List.of(Map.of(
                "id", 21L, "title", "한국 시간 그래비티", "statusLabel", "진행 중", "type", "grand-gravity",
                "detailUrl", "/cosmo/gravity/21", "comoUsed", 10L,
                "entireStartDate", "2026-07-28T01:00:00.000Z", "entireEndDate", "2026-07-28T13:00:00.000Z")));
        mvc.perform(get("/cosmo/gravity")).andExpect(status().isOk())
                .andExpect(content().string(containsString("진행 중·예정")))
                .andExpect(content().string(containsString("2026-07-28 10:00 ~ 22:00")))
                .andExpect(content().string(containsString("한국 시간 기준")))
                .andExpect(content().string(not(containsString("(한국 시간)"))))
                .andExpect(content().string(containsString("href=\"/cosmo/gravity/21\"")));
    }

    @Test void statsRendersYearLinksTicksAndOmitsHeaderMetrics() throws Exception {
        mvc.perform(get("/cosmo/gravity?view=stats&year=2025")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("ga-metrics--header"))))
                .andExpect(content().string(containsString("aria-current=\"page\">2025</a>")))
                .andExpect(content().string(not(containsString("<select name=\"year\">"))))
                .andExpect(content().string(not(containsString(">보기</button>"))))
                .andExpect(content().string(containsString("월별 사용 COMO")))
                .andExpect(content().string(containsString("400만")))
                .andExpect(content().string(containsString("12월")))
                .andExpect(content().string(containsString("role=\"img\" tabindex=\"0\"")))
                .andExpect(content().string(not(containsString("class=\"ga-bar\" tabindex=\"0\""))))
                .andExpect(content().string(containsString("곡·콘셉트·커플 후보 TOP 10")))
                .andExpect(content().string(containsString("두 번 이상 나온 후보만")))
                .andExpect(content().string(containsString("7,127,609")))
                .andExpect(content().string(containsString("356,737 COMO")));
        mvc.perform(get("/cosmo/gravity?view=stats&year=unknown")).andExpect(status().isOk())
                .andExpect(content().string(containsString("aria-current=\"page\">전체</a>")))
                .andExpect(content().string(containsString("연도별 사용 COMO")))
                .andExpect(content().string(containsString("800만")))
                .andExpect(content().string(containsString("17,058,692")))
                .andExpect(content().string(containsString("634,674 COMO")));
    }

    @Test void detailRendersServerRankingsAndOmitsDuplicateSinglePollMeta() throws Exception {
        mvc.perform(get("/cosmo/gravity/257")).andExpect(status().isOk())
                .andExpect(content().string(containsString("&lt;ANDLESS&gt;")))
                .andExpect(content().string(containsString("Midnight Flower")))
                .andExpect(content().string(containsString("19,695 COMO · 37.7%")))
                .andExpect(content().string(containsString("ga-ranks--ranked")))
                .andExpect(content().string(containsString("ga-bar")))
                .andExpect(content().string(not(containsString("class=\"ga-bar\" tabindex=\"0\""))))
                .andExpect(content().string(not(containsString("<h2>"))))
                .andExpect(content().string(not(containsString("투표 총 사용"))))
                .andExpect(content().string(not(containsString("공개된 후보 COMO 합 기준"))))
                .andExpect(content().string(not(containsString("시간대별 소비량"))))
                .andExpect(content().string(not(containsString("그래비티 투표\""))));
        mvc.perform(get("/cosmo/gravity/41")).andExpect(status().isOk())
                .andExpect(content().string(containsString("<h2>2023 Best Entertainer Award Nominees</h2>")))
                .andExpect(content().string(not(containsString("투표 총 사용"))));
        mvc.perform(get("/cosmo/gravity/2")).andExpect(status().isOk())
                .andExpect(content().string(containsString("공개된 후보 COMO 합 기준")));
        mvc.perform(get("/cosmo/gravity/3?pollId=59")).andExpect(status().isOk())
                .andExpect(content().string(containsString("공개된 후보 COMO 합 기준")));
        mvc.perform(get("/cosmo/gravity/234")).andExpect(status().isOk())
                .andExpect(content().string(containsString("공식 결과가 아직 공개되지 않았습니다.")))
                .andExpect(content().string(not(containsString("공개된 후보 COMO 합 기준"))));
        verify(service, never()).fetchPollDetails(anyLong());
    }

    @Test void detailComparesCombinationPollSlotsIndividuallyAgainstOfficialTotal() throws Exception {
        mvc.perform(get("/cosmo/gravity/10?pollId=69")).andExpect(status().isOk())
                .andExpect(content().string(containsString("aria-current=\"page\">Day 1")))
                .andExpect(content().string(containsString("<h2>Day 1</h2>")))
                .andExpect(content().string(containsString("투표 총 사용 26,602 COMO")))
                .andExpect(content().string(containsString("<h3>EVOLution</h3>")))
                .andExpect(content().string(containsString("<h3>LOVElution</h3>")))
                .andExpect(content().string(not(containsString("공개된 후보 COMO 합 기준"))));

        String day2 = mvc.perform(get("/cosmo/gravity/10?pollId=70")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(day2.split("공개된 후보 COMO 합 기준", -1)).hasSize(3);

        var partial = new ObjectMapper().readTree("""
                {
                  "id": 999,
                  "title": "부분 일치 조합 테스트",
                  "type": "grand-gravity",
                  "statusLabel": "종료",
                  "comoUsed": 100,
                  "entireStartDate": "2026-01-01T00:00:00Z",
                  "entireEndDate": "2026-01-02T00:00:00Z",
                  "polls": [{
                    "id": 9991,
                    "title": "Day 1",
                    "type": "combination-poll",
                    "result": {
                      "totalComoUsed": 100,
                      "voteResults": [
                        {"rank": 1, "votedSlots": [
                          {"slotName": "A", "slotChoiceName": "SeoYeon", "comoUsed": 60},
                          {"slotName": "B", "slotChoiceName": "JiWoo", "comoUsed": 50}
                        ]},
                        {"rank": 2, "votedSlots": [
                          {"slotName": "A", "slotChoiceName": "HyeRin", "comoUsed": 40},
                          {"slotName": "B", "slotChoiceName": "YuBin", "comoUsed": 30}
                        ]}
                      ]
                    }
                  }]
                }
                """);
        doReturn(partial).when(service).fetchGravityDetails(999L);
        String partialHtml = mvc.perform(get("/cosmo/gravity/999")).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(partialHtml.split("공개된 후보 COMO 합 기준", -1)).hasSize(2);
        assertThat(partialHtml.indexOf("<h3>A</h3>")).isLessThan(partialHtml.indexOf("<h3>B</h3>"));
        assertThat(partialHtml.indexOf("<h3>B</h3>")).isLessThan(partialHtml.indexOf("공개된 후보 COMO 합 기준"));
    }

    @Test void legacyAggregationEndpointDoesNotContactThirdParty() throws Exception {
        mvc.perform(get("/api/cosmo/gravity/polls/75/aggregated")).andExpect(status().isGone());
        verifyNoInteractions(service);
    }

    @Test void detailRejectsPollBelongingToDifferentGravity() throws Exception {
        mvc.perform(get("/cosmo/gravity/257?pollId=69")).andExpect(status().isNotFound());
    }
}
