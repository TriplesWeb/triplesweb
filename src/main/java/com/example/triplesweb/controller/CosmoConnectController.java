package com.example.triplesweb.controller;

import com.example.triplesweb.service.AboutAdminAuth;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@Controller
public class CosmoConnectController {
    private final AboutAdminAuth admin;

    public CosmoConnectController(AboutAdminAuth admin) {
        this.admin = admin;
    }

    @GetMapping("/cosmo/gravity/connect")
    public String page() { return "redirect:/cosmo/gravity"; }

    // TODO: 다음 PR에서 이전 API 주소 매핑을 제거한다.
    @GetMapping({"/api/cosmo/gravity/connect/status", "/api/gravity/connect/status"})
    @ResponseBody
    public Map<String, Object> status(HttpServletRequest request, HttpSession session) {
        return admin.status(request, session);
    }

    @PostMapping({"/api/cosmo/gravity/connect/admin-login", "/api/gravity/connect/admin-login"})
    @ResponseBody
    public Map<String, Object> adminLogin(@RequestBody Map<String, String> body,
            @RequestHeader(name = "X-Gravity-Connect", defaultValue = "") String sameOrigin,
            HttpServletRequest request, HttpSession session) {
        requireSameOriginHeader(sameOrigin);
        return admin.login(body, request, session);
    }

    @PostMapping({"/api/cosmo/gravity/connect/admin-logout", "/api/gravity/connect/admin-logout"})
    @ResponseBody
    public Map<String, Object> adminLogout(
            @RequestHeader(name = "X-Gravity-Connect", defaultValue = "") String sameOrigin,
            HttpServletRequest request, HttpSession session) {
        requireSameOriginHeader(sameOrigin);
        return admin.logout(request, session);
    }

    private static void requireSameOriginHeader(String value) {
        // JSON plus a custom header requires CORS preflight from a different origin.
        if (!"1".equals(value)) throw new ResponseStatusException(HttpStatus.FORBIDDEN);
    }

    @ExceptionHandler(IllegalStateException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> error(IllegalStateException error) {
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE).body(Map.of("message", error.getMessage()));
    }

    @ExceptionHandler(ResponseStatusException.class)
    @ResponseBody
    public ResponseEntity<Map<String, String>> requestError(ResponseStatusException error) {
        String message = error.getReason();
        if (message == null) message = "요청을 처리할 수 없습니다.";
        return ResponseEntity.status(error.getStatusCode()).body(Map.of("message", message));
    }

}
