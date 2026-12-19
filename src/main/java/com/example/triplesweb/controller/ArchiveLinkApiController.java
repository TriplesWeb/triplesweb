package com.example.triplesweb.controller;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.ArchiveLinkService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;

@RestController
@RequestMapping("/api/media/archive/{id}/links")
@RequiredArgsConstructor
public class ArchiveLinkApiController {
    private final ArchiveLinkService links;
    private final AboutAdminAuth auth;

    @GetMapping
    public ArchiveLinkService.Options options(@PathVariable long id, HttpServletRequest request, HttpSession session) {
        auth.requireAdmin(request, session);
        return links.options(id);
    }

    @PutMapping("/{targetId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void link(@PathVariable long id, @PathVariable long targetId,
                     @RequestParam(defaultValue = "false") boolean confirmSameDayMember,
                     HttpServletRequest request, HttpSession session) {
        auth.requireAdmin(request, session);
        links.link(id, targetId, confirmSameDayMember);
    }

    @DeleteMapping("/{targetId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@PathVariable long id, @PathVariable long targetId, HttpServletRequest request, HttpSession session) {
        auth.requireAdmin(request, session);
        links.unlink(id, targetId);
    }

    @ExceptionHandler(ResponseStatusException.class)
    ResponseEntity<Map<String, String>> requestError(ResponseStatusException error) {
        String message = error.getReason();
        return message == null ? ResponseEntity.status(error.getStatusCode()).build()
                : ResponseEntity.status(error.getStatusCode()).body(Map.of("message", message));
    }
}
