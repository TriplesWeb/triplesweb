package com.example.triplesweb.controller;

import com.example.triplesweb.service.GravityService;
import com.example.triplesweb.service.GravityStatistics;
import com.example.triplesweb.service.GravityStatistics.Entry;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static com.example.triplesweb.util.GravityDisplay.number;
import static com.example.triplesweb.util.GravityDisplay.percentStyle;

@Controller
public class GravityController {
    private final GravityService service;

    public GravityController(GravityService service) {
        this.service = service;
    }

    @GetMapping("/cosmo/gravity")
    public String gravity(@RequestParam(defaultValue = "tripleS") String artistId,
                          @RequestParam(defaultValue = "") String view,
                          @RequestParam(defaultValue = "") String year, Model model) {
        var source = service.fetchGravityList(artistId);
        var entries = source.stream().map(GravityStatistics::entry).toList();
        var dates = entries.stream().map(Entry::start).filter(java.util.Objects::nonNull).toList();
        var years = dates.stream().map(date -> date.getYear()).distinct().sorted(Comparator.reverseOrder()).toList();
        var selectedYear = years.stream().filter(value -> value.toString().equals(year)).findFirst().orElse(null);
        boolean stats = "stats".equals(view);
        model.addAttribute("statsView", stats);
        dates.stream().max(Comparator.naturalOrder()).ifPresent(date -> model.addAttribute("latestDate", date.toLocalDate()));
        if (stats) {
            model.addAttribute("statsYears", years.stream().map(value -> Map.of(
                    "value", value, "selected", value.equals(selectedYear))).toList());
            model.addAttribute("allYears", selectedYear == null);
            statistics(model, GravityStatistics.summarize(entries, selectedYear), selectedYear != null);
        } else {
            model.addAttribute("gravityCount", number(entries.size()));
            model.addAttribute("pollCount", number(entries.stream().mapToLong(entry -> entry.polls().size()).sum()));
            model.addAttribute("gravityComoTotal", number(entries.stream().mapToLong(Entry::como).sum()));
            list(model, source, years);
        }
        return "cosmo/gravity";
    }

    private static void list(Model model, List<Map<String, Object>> source, List<Integer> years) {
        var newest = Comparator.<Map<String, Object>, String>comparing(card -> (String) card.get("start"))
                .thenComparingLong(card -> ((Number) card.get("id")).longValue()).reversed();
        var cards = source.stream().map(GravityStatistics::view).sorted(newest).toList();
        var active = cards.stream().filter(card -> Boolean.TRUE.equals(card.get("activeStatus"))).toList();
        model.addAttribute("gravityList", cards);
        model.addAttribute("gravityActive", active);
        model.addAttribute("hasActive", !active.isEmpty());
        model.addAttribute("typeOptions", List.of(
                option(cards, "type", GravityStatistics.GRAND, "그랜드 그래비티"),
                option(cards, "type", GravityStatistics.EVENT, "이벤트 그래비티")));
        model.addAttribute("yearOptions", years.stream().map(year ->
                option(cards, "year", year.toString(), year + "년")).toList());
        model.addAttribute("statusOptions", List.of(
                option(cards, "statusLabel", "진행 중", "진행 중"), option(cards, "statusLabel", "예정", "예정"),
                option(cards, "statusLabel", "종료", "종료")));
    }

    private static Map<String, String> option(List<Map<String, Object>> cards, String key, String value, String label) {
        long count = cards.stream().filter(card -> value.equals(card.get(key))).count();
        return Map.of("value", value, "label", label + " (" + number(count) + ")");
    }

    private static void statistics(Model model, GravityStatistics.Summary stats, boolean monthly) {
        model.addAttribute("summaryCount", number(stats.count()));
        model.addAttribute("summaryTotal", number(stats.total()));
        model.addAttribute("summaryAverage", number(stats.average()));
        long top = stats.highest().isEmpty() ? 0 : stats.highest().get(0).como();
        var highest = stats.highest().stream().map(entry -> Map.of("id", entry.id(),
                "title", entry.title(), "value", number(entry.como()), "width", percentStyle(entry.como(), top))).toList();
        model.addAttribute("highest", highest);
        if (!highest.isEmpty()) model.addAttribute("peak", highest.get(0));
        long max = stats.periods().stream().mapToLong(GravityStatistics.Period::total).max().orElse(0);
        var scale = GravityStatistics.scale(max);
        model.addAttribute("periodTicks", scale.labels());
        model.addAttribute("periods", stats.periods().stream().map(period -> Map.of(
                "label", period.key() + (monthly ? "월" : "년"),
                "total", number(period.total()), "grand", number(period.grand()), "event", number(period.event()),
                "height", percentStyle(period.total(), scale.top()), "grandShare", percentStyle(period.grand(), period.total()),
                "hasGrand", period.grand() > 0, "hasEvent", period.event() > 0)).toList());
        model.addAttribute("periodTitle", monthly ? "월별 사용 COMO" : "연도별 사용 COMO");
        model.addAttribute("monthly", monthly);
        model.addAttribute("members", candidates(stats.members()));
        model.addAttribute("concepts", candidates(stats.concepts()));
        model.addAttribute("hasMembers", !stats.members().isEmpty());
        model.addAttribute("hasConcepts", !stats.concepts().isEmpty());
        model.addAttribute("hasHighest", !highest.isEmpty());
        model.addAttribute("hasClosest", !stats.closest().isEmpty());
        model.addAttribute("closest", stats.closest().stream().map(vote -> Map.of(
                "id", vote.entry().id(), "title", vote.entry().title(), "first", vote.first().name(),
                "second", vote.second().name(), "difference", number(vote.difference()),
                "points", String.format(Locale.ROOT, "%.3f", vote.points()))).toList());
    }

    private static List<Map<String, Object>> candidates(List<GravityStatistics.Candidate> candidates) {
        long max = candidates.isEmpty() ? 0 : candidates.get(0).como();
        return candidates.stream().<Map<String, Object>>map(candidate -> Map.of(
                "name", candidate.name(), "koreanName", candidate.koreanName(), "como", candidate.como(),
                "value", number(candidate.como()), "appearances", candidate.appearances(), "wins", candidate.wins(),
                "width", percentStyle(candidate.como(), max), "member", !candidate.koreanName().isEmpty())).toList();
    }
}
