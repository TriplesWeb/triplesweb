package com.example.triplesweb.controller;

import com.example.triplesweb.service.SiteSearchService;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;

@Controller
@RequiredArgsConstructor
public class SearchController {

    private final SiteSearchService search;

    @GetMapping("/api/search/suggest")
    @ResponseBody
    public List<SiteSearchService.Suggestion> suggest(@RequestParam(defaultValue = "") String q) {
        return search.suggest(q);
    }

    @GetMapping("/search")
    public String search(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String tab,
            @RequestParam(required = false) String partial,
            Model model,
            HttpServletResponse response
    ) {
        String query = keyword == null ? "" : keyword.substring(0, Math.min(keyword.length(), 160)).strip();
        if ("1".equals(partial)) {
            // 첫 응답에서 미룬 분류 한 개만 HTML 조각으로 돌려준다.
            SiteSearchService.Tab section = search.searchTab(query, tab);
            if (section == null) {
                response.setStatus(HttpServletResponse.SC_NOT_FOUND);
                return "search-section-fragment";
            }
            if (section.isFailed()) response.setStatus(HttpServletResponse.SC_SERVICE_UNAVAILABLE);
            response.setHeader("Cache-Control", "no-store");
            model.addAttribute("section", section);
            return "search-section-fragment";
        }
        model.addAttribute("keyword", query);
        model.addAttribute("hasKeyword", !query.isEmpty());
        if (query.isEmpty()) {
            model.addAttribute("errorMessage", "검색어를 입력해주세요.");
            SiteSearchService.Page empty = search.search("", tab);
            model.addAttribute("tabs", empty.getTabs());
            model.addAttribute("memberResults", empty.getMembers());
            model.addAttribute("hasMembers", false);
            model.addAttribute("hasAnyResults", false);
            model.addAttribute("activeTab", empty.getActiveTab());
            return "search";
        }
        SiteSearchService.Page page = search.searchInitial(query, tab);
        var shortcuts = SiteSearchService.shortcuts(query);
        model.addAttribute("shortcuts", shortcuts);
        model.addAttribute("hasShortcuts", !shortcuts.isEmpty());
        model.addAttribute("tabs", page.getTabs());
        model.addAttribute("memberResults", page.getMembers());
        model.addAttribute("unitResults", page.getUnits());
        model.addAttribute("hasUnits", page.isHasUnits());
        model.addAttribute("hasMultipleUnits", page.isHasMultipleUnits());
        model.addAttribute("allHref", "/search?keyword=" + java.net.URLEncoder.encode(query, java.nio.charset.StandardCharsets.UTF_8));
        model.addAttribute("allActive", "all".equals(page.getActiveTab()));
        String emptyLabels = page.getTabs().stream().filter(SiteSearchService.Tab::isEmpty)
                .map(SiteSearchService.Tab::getLabel).collect(java.util.stream.Collectors.joining(" · "));
        model.addAttribute("emptyLabels", emptyLabels.isEmpty() ? null : emptyLabels);
        model.addAttribute("hasMembers", page.isHasMembers());
        model.addAttribute("hasAnyResults", page.isHasAny());
        model.addAttribute("hasPending", page.isHasPending());
        model.addAttribute("activeTab", page.getActiveTab());
        model.addAttribute("activeEmpty", page.getTabs().stream()
                .anyMatch(item -> item.isActive() && item.isEmpty()));
        return "search";
    }
}
