package com.example.triplesweb.controller;

import com.example.triplesweb.service.GravityService;
import com.example.triplesweb.service.GravityStatistics;
import com.example.triplesweb.util.GravityDisplay;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.example.triplesweb.util.GravityDisplay.number;
import static com.example.triplesweb.util.GravityDisplay.percent;
import static com.example.triplesweb.util.GravityDisplay.percentStyle;

@Controller
public class CosmoGravityDetailController {
    private final GravityService service;

    public CosmoGravityDetailController(GravityService service) {
        this.service = service;
    }

    @GetMapping("/cosmo/gravity/{id:[0-9]+}")
    public String detail(@PathVariable long id, @RequestParam(name = "pollId", required = false) Long selectedPoll,
                         Model model) {
        var gravity = service.fetchGravityDetails(id);
        var gravityMap = service.toMap(gravity);
        var gravityEntry = GravityStatistics.entry(gravityMap);
        model.addAttribute("gravity", GravityStatistics.view(gravityMap));
        var polls = gravity.path("polls");
        var tabs = new ArrayList<Map<String, Object>>();
        long pollId = selectedPoll == null ? polls.path(0).path("id").asLong() : selectedPoll;
        boolean found = false;
        GravityStatistics.Poll activePoll = null;
        String activePollTitle = "";
        for (var poll : polls) {
            long current = poll.path("id").asLong();
            var source = service.toMap(poll);
            var tab = GravityDisplay.poll(source);
            tab.put("selected", pollId == current);
            tabs.add(tab);
            if (pollId == current) {
                found = true;
                model.addAttribute("selectedPoll", tab);
                activePoll = GravityStatistics.poll(source);
                activePollTitle = source.get("title") instanceof String value ? value : "";
            }
        }
        if (selectedPoll != null && !found) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        boolean multiplePolls = tabs.size() > 1;
        model.addAttribute("polls", tabs);
        model.addAttribute("multiplePolls", multiplePolls);
        if (activePoll != null) {
            results(model, activePoll, gravityEntry, activePollTitle, multiplePolls);
        }
        var ordered = service.fetchGravityList("tripleS").stream().map(GravityStatistics::entry)
                .sorted(GravityStatistics.CHRONOLOGICAL).toList();
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).id() != id) continue;
            if (i > 0) model.addAttribute("previous", neighbor(ordered.get(i - 1)));
            if (i + 1 < ordered.size()) model.addAttribute("next", neighbor(ordered.get(i + 1)));
            break;
        }
        return "cosmo/gravity-detail";
    }

    private static Map<String, Object> neighbor(GravityStatistics.Entry entry) {
        return Map.of("id", entry.id(), "title", entry.title());
    }

    private static void results(Model model, GravityStatistics.Poll poll, GravityStatistics.Entry gravity,
                                String pollTitle, boolean multiplePolls) {
        model.addAttribute("pollComo", number(poll.total()));
        model.addAttribute("showPollComo", multiplePolls || poll.total() != gravity.como());
        model.addAttribute("showPollTitle", !pollTitle.isBlank()
                && !GravityDisplay.normalize(pollTitle).equals(GravityDisplay.normalize(gravity.title())));
        var groups = GravityStatistics.groups(poll);
        model.addAttribute("hasResults", !groups.isEmpty());
        model.addAttribute("resultGroups", groups.entrySet().stream()
                .map(group -> ranking(group.getKey(), group.getValue(), poll.total())).toList());
    }

    private static Map<String, Object> ranking(String slot, List<GravityStatistics.Choice> choices, long officialTotal) {
        long total = choices.stream().mapToLong(GravityStatistics.Choice::como).sum();
        long first = choices.get(0).como();
        long gap = choices.size() > 1 ? first - choices.get(1).como() : 0;
        var rows = choices.stream().map(choice -> Map.of("rank", choice.rank(), "name", choice.name(),
                "koreanName", GravityDisplay.koreanName(choice.name()), "value", number(choice.como()),
                "share", percent(choice.como(), total), "width", percentStyle(choice.como(), total))).toList();
        return Map.of("slot", slot, "differsFromOfficial", total != officialTotal,
                "candidateCount", choices.size(), "firstShare", percent(first, total),
                "hasGap", choices.size() > 1 && total > 0, "gap", number(gap), "gapShare", percent(gap, total),
                "rows", rows);
    }
}
