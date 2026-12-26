package com.example.triplesweb.service;

import com.example.triplesweb.service.GravityStatistics.Candidate;
import com.example.triplesweb.service.GravityStatistics.Choice;
import com.example.triplesweb.service.GravityStatistics.Entry;
import com.example.triplesweb.service.GravityStatistics.Period;
import com.example.triplesweb.service.GravityStatistics.Poll;
import com.example.triplesweb.util.GravityDisplay;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static com.example.triplesweb.service.GravityStatistics.EVENT;
import static com.example.triplesweb.service.GravityStatistics.GRAND;
import static com.example.triplesweb.service.GravityStatistics.summarize;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class GravityStatisticsTest {
    @Test void archiveMatchesReferenceTotalsAndRankings() throws Exception {
        var archive = new GravityService(new ObjectMapper()).fetchGravityList("tripleS").stream()
                .map(GravityStatistics::entry).toList();
        var all = summarize(archive, null);
        assertThat(all.count()).isEqualTo(132);
        assertThat(all.total()).isEqualTo(17_058_692);
        assertThat(archive.stream().mapToInt(entry -> entry.polls().size()).sum()).isEqualTo(138);
        assertThat(all.periods()).extracting(Period::key, Period::count, Period::total, Period::grand)
                .containsExactly(tuple(2022, 2L, 68_098L, 10_758L), tuple(2023, 11L, 611_627L, 271_680L),
                        tuple(2024, 24L, 3_259_472L, 1_884_335L), tuple(2025, 54L, 7_127_609L, 3_984_954L),
                        tuple(2026, 41L, 5_991_886L, 1_250_945L));
        assertThat(archive.stream().filter(entry -> GRAND.equals(entry.type())).count()).isEqualTo(47);
        assertThat(archive.stream().filter(entry -> EVENT.equals(entry.type())).count()).isEqualTo(85);
        assertThat(all.periods().stream().mapToLong(Period::grand).sum()).isEqualTo(7_402_672L);
        assertThat(all.periods().stream().mapToLong(Period::event).sum()).isEqualTo(9_656_020L);
        assertThat(all.members()).hasSize(24);
        assertThat(all.members().subList(0, 5)).extracting(Candidate::name, Candidate::como, Candidate::appearances, Candidate::wins)
                .containsExactly(tuple("ChaeYeon", 634_674L, 39L, 2L), tuple("SeoAh", 628_274L, 41L, 2L),
                        tuple("SeoYeon", 600_208L, 21L, 6L), tuple("JiYeon", 552_410L, 25L, 3L), tuple("Mayu", 521_423L, 27L, 1L));
        assertThat(all.concepts().subList(0, 5)).extracting(Candidate::name, Candidate::como, Candidate::appearances, Candidate::wins)
                .containsExactly(tuple("Fly Up", 496_387L, 4L, 2L), tuple("Q&A", 229_627L, 4L, 1L),
                        tuple("Stranger Things", 185_488L, 3L, 3L), tuple("Diablo", 185_236L, 4L, 3L), tuple("24", 179_861L, 5L, 3L));
        assertThat(all.closest()).extracting(vote -> Math.round(vote.points() * 1000), GravityStatistics.CloseVote::difference,
                        vote -> vote.entry().id())
                .containsExactly(tuple(334L, 125L, 41L), tuple(544L, 1_158L, 101L), tuple(579L, 918L, 83L),
                        tuple(591L, 834L, 188L), tuple(702L, 2_273L, 60L));

        var year = summarize(archive, 2025);
        assertThat(year.periods()).hasSize(12);
        assertThat(year.members().subList(0, 3)).extracting(Candidate::name, Candidate::como, Candidate::appearances, Candidate::wins)
                .containsExactly(tuple("Lynn", 356_737L, 25L, 2L), tuple("NaKyoung", 327_295L, 13L, 2L),
                        tuple("DaHyun", 302_108L, 10L, 3L));
    }

    @Test void yearAndMonthFollowKoreanTimeAndAverageUsesPositiveTotals() {
        var before = GravityStatistics.entry(Map.of("id", 1, "type", GRAND, "comoUsed", 60,
                "entireStartDate", "2025-12-31T14:59:59Z"));
        var after = GravityStatistics.entry(Map.of("id", 2, "type", EVENT, "comoUsed", 0,
                "entireStartDate", "2025-12-31T15:00:00Z"));
        var january = GravityStatistics.entry(Map.of("id", 3, "type", EVENT, "comoUsed", 101,
                "entireStartDate", "2026-01-01T12:00:00Z"));
        var year = summarize(List.of(before, after, january), 2026);
        assertThat(year.count()).isEqualTo(2);
        assertThat(year.average()).isEqualTo(101);
        assertThat(year.periods().get(0)).isEqualTo(new Period(1, 2, 0, 101));
        assertThat(year.periods().get(1)).isEqualTo(new Period(2, 0, 0, 0));
        assertThat(after.start()).isEqualTo(LocalDateTime.of(2026, 1, 1, 0, 0));
    }

    @Test void combinationCountsSlotsAndMatchesMemberNamesIgnoringCase() {
        var combination = new Poll(true, 100, List.of(new Choice("Xinyu", "A", 30, 1),
                new Choice("XinYu", "B", 20, 2), new Choice("SeoYeon", "B", 50, 1)));
        var couple = new Poll(false, 200, List.of(new Choice("JiWoo ♥️ YuBin", "", 200, 1)));
        var numbers = new Poll(false, 150, List.of(new Choice("AAA:S7 KRE:S1", "", 150, 1)));
        var report = summarize(List.of(entry(combination, couple, numbers)), null);

        assertThat(GravityDisplay.koreanName("Xinyu")).isEqualTo("신위");
        assertThat(report.members()).containsExactly(new Candidate("SeoYeon", "윤서연", 50, 1, 1),
                new Candidate("XinYu", "신위", 50, 1, 1));
        assertThat(GravityStatistics.groups(combination)).containsOnlyKeys("A", "B");
        assertThat(report.closest()).isEmpty();
    }

    @Test void closestUsesPublishedCandidateSumAndSkipsEmptyOrSingleChoices() {
        var valid = new Poll(false, 57_340, List.of(new Choice("첫 후보", "", 60, 1), new Choice("다음 후보", "", 40, 2)));
        var zero = new Poll(false, 100, List.of(new Choice("첫 후보", "", 0, 1), new Choice("다음 후보", "", 0, 2)));
        var one = new Poll(false, 100, List.of(new Choice("첫 후보", "", 60, 1)));
        var report = summarize(List.of(entry(valid, zero, one)), null);
        assertThat(report.closest()).singleElement().satisfies(vote -> {
            assertThat(vote.points()).isEqualTo(20);
            assertThat(vote.difference()).isEqualTo(20);
        });
    }

    @Test void scaleCalculatesCleanTicksContainingMaximum() {
        assertThat(GravityStatistics.scale(0)).satisfies(scale -> {
            assertThat(scale.top()).isZero();
            assertThat(scale.labels()).containsExactly("0");
        });
        assertThat(GravityStatistics.scale(7_127_609)).satisfies(scale -> {
            assertThat(scale.top()).isEqualTo(8_000_000);
            assertThat(scale.labels()).containsExactly("800만", "600만", "400만", "200만", "0");
            assertThat(7_127_609L).isLessThanOrEqualTo(scale.top());
        });
        assertThat(GravityStatistics.scale(3_434_251)).satisfies(scale -> {
            assertThat(scale.top()).isEqualTo(4_000_000);
            assertThat(scale.labels()).containsExactly("400만", "300만", "200만", "100만", "0");
        });
        assertThat(GravityStatistics.scale(1_415_766)).satisfies(scale -> {
            assertThat(scale.top()).isEqualTo(1_500_000);
            assertThat(scale.labels()).containsExactly("150만", "100만", "50만", "0");
        });
        assertThat(GravityStatistics.scale(968_420)).satisfies(scale -> {
            assertThat(scale.top()).isEqualTo(1_000_000);
            assertThat(scale.labels()).containsExactly("100만", "75만", "50만", "25만", "0");
        });
        assertThat(GravityStatistics.scale(57_340)).satisfies(scale -> {
            assertThat(scale.top()).isEqualTo(60_000);
            assertThat(scale.labels()).containsExactly("6만", "4만", "2만", "0");
        });
        assertThat(GravityStatistics.scale(8_000_000)).satisfies(scale -> {
            assertThat(scale.top()).isEqualTo(8_000_000);
            assertThat(scale.labels()).containsExactly("800만", "600만", "400만", "200만", "0");
        });
        assertThat(GravityStatistics.scale(101)).satisfies(scale -> {
            assertThat(scale.top()).isEqualTo(150);
            assertThat(scale.labels()).containsExactly("150", "100", "50", "0");
        });
        assertThat(GravityStatistics.scale(1)).satisfies(scale -> {
            assertThat(scale.top()).isEqualTo(1);
            assertThat(scale.labels()).containsExactly("1", "0");
        });
    }

    @Test void coupleSearchMatchesWholeMemberWordsWithoutSubstringFalsePositives() throws Exception {
        assertThat(GravityDisplay.koreanNamesIn("JiWoo ♥️ YuBin")).containsExactly("이지우", "공유빈");
        assertThat(GravityDisplay.koreanNamesIn("\bSooMin, YeonJi")).containsExactly("김수민", "곽연지");
        assertThat(GravityDisplay.koreanNamesIn("Brooklyn Mayumi SeoYeonism")).isEmpty();
        assertThat(GravityDisplay.koreanName("JiWoo ♥️ YuBin")).isEmpty();

        var views = new GravityService(new ObjectMapper()).fetchGravityList("tripleS").stream()
                .map(GravityStatistics::view).toList();
        long byEnglish = views.stream().filter(card -> ((String) card.get("searchText")).contains("seoyeon")).count();
        long byKorean = views.stream().filter(card -> ((String) card.get("searchText")).contains("서연")).count();
        assertThat(byEnglish).isEqualTo(23);
        assertThat(byKorean).isEqualTo(23);
    }

    @Test void handlesNullFieldsTiesAndLocaleIndependentFormatting() {
        var previous = java.util.Locale.getDefault();
        java.util.Locale.setDefault(java.util.Locale.FRANCE);
        try {
            assertThat(GravityDisplay.percent(1, 3)).isEqualTo("33.3");
            assertThat(GravityDisplay.percentStyle(1, 3)).isEqualTo("33.33");
            assertThat(GravityDisplay.percentStyle(1, 1_000_000)).isEqualTo("0.00");
            assertThat(GravityDisplay.normalize(null)).isEmpty();
            assertThat(GravityDisplay.englishName(null)).isNull();
        } finally {
            java.util.Locale.setDefault(previous);
        }

        var nullable = new java.util.HashMap<String, Object>();
        nullable.put("id", null);
        nullable.put("title", null);
        nullable.put("statusLabel", null);
        nullable.put("comoUsed", null);
        var view = GravityStatistics.view(nullable);
        assertThat(view.get("statusLabel")).isEqualTo("상태 미정");
        assertThat(view.get("statusClass")).isEqualTo("unknown");
        assertThat(view.get("comoUsed")).isEqualTo(0L);

        var tied = new Poll(false, 100, List.of(
                new Choice("후보 B", "", 50, 1),
                new Choice("후보 A", "", 50, 1)));
        var report = summarize(List.of(entry(tied)), null);
        assertThat(report.closest()).singleElement().satisfies(vote -> {
            assertThat(vote.first().name()).isEqualTo("후보 A");
            assertThat(vote.second().name()).isEqualTo("후보 B");
            assertThat(vote.difference()).isZero();
            assertThat(vote.points()).isZero();
        });
    }

    private static Entry entry(Poll... polls) {
        return new Entry(1, "그래비티", GRAND, LocalDateTime.of(2026, 1, 1, 0, 0), 100, List.of(polls));
    }
}
