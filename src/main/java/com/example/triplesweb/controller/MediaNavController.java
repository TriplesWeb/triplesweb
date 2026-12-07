package com.example.triplesweb.controller;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.MediaNavService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequiredArgsConstructor
public class MediaNavController {
    private final MediaNavService nav;
    private final AboutAdminAuth aboutAdminAuth;
    private final ObjectMapper objectMapper;

    @GetMapping(value = "/api/media/official/nav", produces = "application/json")
    @ResponseBody
    public String nav(HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        return write(tree());
    }

    @PostMapping("/api/media/official/nav/tabs")
    @ResponseBody
    public String createTab(@RequestParam String label, HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.createTab(label));
        return write(tree());
    }

    @PostMapping("/api/media/official/nav/tabs/{key}")
    @ResponseBody
    public String renameTab(@PathVariable String key, @RequestParam String label,
                            HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.renameTab(key, label));
        return write(tree());
    }

    @PostMapping("/api/media/official/nav/tabs/{key}/delete")
    @ResponseBody
    public String deleteTab(@PathVariable String key, HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.deleteTab(key));
        return write(tree());
    }

    @PostMapping("/api/media/official/nav/tabs/{key}/subsections")
    @ResponseBody
    public String createSubsection(@PathVariable String key, @RequestParam String label,
                                   HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.createSubsection(key, label));
        return write(tree());
    }

    @PostMapping("/api/media/official/nav/tabs/{key}/subsections/{sub}")
    @ResponseBody
    public String renameSubsection(@PathVariable String key, @PathVariable String sub, @RequestParam String label,
                                   HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.renameSubsection(key, sub, label));
        return write(tree());
    }

    @PostMapping("/api/media/official/nav/tabs/{key}/subsections/{sub}/delete")
    @ResponseBody
    public String deleteSubsection(@PathVariable String key, @PathVariable String sub,
                                   HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.deleteSubsection(key, sub));
        return write(tree());
    }

    private List<Map<String, Object>> tree() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (MediaNavService.TabDef tab : nav.state().tabs()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("key", tab.key());
            row.put("label", tab.label());
            List<Map<String, String>> subs = new ArrayList<>();
            for (MediaNavService.SubDef sub : tab.subsections()) {
                subs.add(Map.of("key", sub.key(), "label", sub.label()));
            }
            row.put("subsections", subs);
            rows.add(row);
        }
        return rows;
    }

    private String write(Object body) {
        try {
            return objectMapper.writeValueAsString(body).replace("<", "\\u003c");
        } catch (JsonProcessingException ex) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "탭 목록을 만들지 못했습니다.");
        }
    }

    private static void act(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }
}
