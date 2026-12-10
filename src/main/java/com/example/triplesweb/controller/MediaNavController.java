package com.example.triplesweb.controller;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.MediaNavService;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Controller
@RequiredArgsConstructor
public class MediaNavController {
    public record Fields(String label, String color) {}
    private final MediaNavService nav;
    private final AboutAdminAuth aboutAdminAuth;
    private final ObjectMapper objectMapper;

    @GetMapping(value = "/api/media/official/nav", produces = "application/json")
    @ResponseBody
    public String nav(HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        return write(tree());
    }

    @PostMapping(value = "/api/media/official/nav/tabs", params = "label")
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

    @PostMapping(value = "/api/media/official/nav/tabs/{key}/subsections", params = "label")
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

    @GetMapping("/api/media/official/nav/tabs")
    @ResponseBody
    public List<MediaNavService.TabDef> tabs(HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        return nav.state().tabs();
    }

    @GetMapping("/api/media/official/nav/tabs/{key}/subsections")
    @ResponseBody
    public List<MediaNavService.SubDef> subsections(@PathVariable String key, HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        return findTab(key).subsections();
    }

    @PostMapping(value = "/api/media/official/nav/tabs", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public MediaNavService.TabDef addTab(@RequestBody Fields fields, HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        return validated(() -> nav.createTab(fields.label(), fields.color()));
    }

    @PostMapping(value = "/api/media/official/nav/tabs/{key}/subsections", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseBody
    public MediaNavService.SubDef addSubsection(@PathVariable String key, @RequestBody Fields fields,
                                               HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        return validated(() -> nav.createSubsection(key, fields.label(), fields.color()));
    }

    @PutMapping("/api/media/official/nav/tabs/{key}")
    @ResponseBody
    public MediaNavService.TabDef updateTab(@PathVariable String key, @RequestBody Fields fields,
                                           HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.updateTab(key, fields.label(), fields.color()));
        return findTab(key);
    }

    @PutMapping("/api/media/official/nav/tabs/{key}/subsections/{sub}")
    @ResponseBody
    public MediaNavService.SubDef updateSubsection(@PathVariable String key, @PathVariable String sub,
                                                   @RequestBody Fields fields, HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.updateSubsection(key, sub, fields.label(), fields.color()));
        return findTab(key).subsections().stream().filter(row -> sub.equals(row.key())).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "속탭을 찾을 수 없습니다."));
    }

    @PostMapping("/api/media/official/nav/tabs/{key}/move")
    @ResponseBody
    public List<MediaNavService.TabDef> moveTab(@PathVariable String key, @RequestParam int direction,
                                               HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.moveTab(key, direction));
        return nav.state().tabs();
    }

    @PostMapping("/api/media/official/nav/tabs/{key}/subsections/{sub}/move")
    @ResponseBody
    public List<MediaNavService.SubDef> moveSubsection(@PathVariable String key, @PathVariable String sub,
                                                      @RequestParam int direction, HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.moveSubsection(key, sub, direction));
        return findTab(key).subsections();
    }

    @DeleteMapping("/api/media/official/nav/tabs/{key}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeTab(@PathVariable String key, HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.deleteTab(key));
    }

    @DeleteMapping("/api/media/official/nav/tabs/{key}/subsections/{sub}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeSubsection(@PathVariable String key, @PathVariable String sub,
                                 HttpServletRequest request, HttpSession session) {
        aboutAdminAuth.requireAdmin(request, session);
        act(() -> nav.deleteSubsection(key, sub));
    }

    private MediaNavService.TabDef findTab(String key) {
        return nav.state().tabs().stream().filter(tab -> key.equals(tab.key())).findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "탭을 찾을 수 없습니다."));
    }

    private List<Map<String, Object>> tree() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (MediaNavService.TabDef tab : nav.state().tabs()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("key", tab.key());
            row.put("label", tab.label());
            row.put("color", tab.color());
            List<Map<String, String>> subs = new ArrayList<>();
            for (MediaNavService.SubDef sub : tab.subsections()) {
                subs.add(Map.of("key", sub.key(), "label", sub.label(), "color", sub.color()));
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
        validated(() -> {
            action.run();
            return null;
        });
    }

    private static <T> T validated(java.util.function.Supplier<T> action) {
        try {
            return action.get();
        } catch (IllegalArgumentException | IllegalStateException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }
}
