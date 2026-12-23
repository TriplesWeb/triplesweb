package com.example.triplesweb.controller;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.ObjektIncompleteService;
import com.example.triplesweb.util.TripleSMembers;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@Controller
@RequiredArgsConstructor
@RequestMapping("/cosmo/objekts/incomplete")
public class ObjektIncompleteController {
    private final AboutAdminAuth admin;
    private final ObjektIncompleteService incomplete;

    @GetMapping(produces = MediaType.TEXT_HTML_VALUE)
    public String page(@RequestParam(defaultValue = "all") String filter,
                       @RequestParam(defaultValue = "recent") String period,
                       @RequestParam(defaultValue = "0") int page,
                       HttpServletRequest request, HttpServletResponse response, Model model) {
        response.setHeader("X-Robots-Tag", "noindex, nofollow");
        response.setHeader("Cache-Control", "no-store");
        try {
            requireAdmin(request);
        } catch (ResponseStatusException ex) {
            return "redirect:/cosmo/objekts";
        }
        String selected = switch (filter) {
            case "back", "description" -> filter;
            default -> "all";
        };
        boolean allDates = "all".equals(period);
        var listing = incomplete.page(selected, allDates, page);
        model.addAttribute("listing", listing);
        model.addAttribute("empty", listing.groupCount() == 0);
        model.addAttribute("backOnly", "back".equals(selected));
        model.addAttribute("descriptionOnly", "description".equals(selected));
        model.addAttribute("allDates", allDates);
        model.addAttribute("hasPrevious", listing.page() > 0);
        model.addAttribute("hasNext", listing.page() + 1 < listing.pageCount());
        model.addAttribute("previousPage", listing.page() - 1);
        model.addAttribute("nextPage", listing.page() + 1);
        model.addAttribute("pageNumber", listing.page() + 1);
        model.addAttribute("filter", selected);
        model.addAttribute("period", allDates ? "all" : "recent");
        model.addAttribute("memberAliases", TripleSMembers.NAMES_KO.stream()
                .map(name -> Map.of("korean", name, "english", TripleSMembers.NAME_EN_BY_KO.get(name))).toList());
        return "cosmo/objekt_incomplete";
    }

    public record Selection(List<Long> keys) {}
    public record Description(List<Long> keys, String text) {}

    @PostMapping("/candidates")
    @ResponseBody
    public Map<Long, String> candidates(HttpServletRequest request) {
        requireAdmin(request);
        return incomplete.findCandidates();
    }

    @PostMapping("/apply")
    @ResponseBody
    public ObjektIncompleteService.Result apply(@RequestBody Selection body, HttpServletRequest request) {
        requireAdmin(request);
        return incomplete.applyCandidates(body.keys());
    }

    @PostMapping("/{anchor}/description")
    @ResponseBody
    public ObjektIncompleteService.Result description(@PathVariable long anchor, @RequestBody Description body,
                                                      HttpServletRequest request) {
        requireAdmin(request);
        return incomplete.fillDescription(anchor, body.keys(), body.text());
    }

    @PostMapping(value = "/{anchor}/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseBody
    public ObjektIncompleteService.Result upload(@PathVariable long anchor, @RequestParam List<Long> keys,
                                                 @RequestParam List<MultipartFile> files, HttpServletRequest request) {
        requireAdmin(request);
        return incomplete.upload(anchor, keys, files);
    }

    private void requireAdmin(HttpServletRequest request) {
        admin.requireAdmin(request, request.getSession(false));
    }
}
