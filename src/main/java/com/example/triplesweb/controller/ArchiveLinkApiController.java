package com.example.triplesweb.controller;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.ArchiveLinkService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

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
    public void link(@PathVariable long id, @PathVariable long targetId, HttpServletRequest request, HttpSession session) {
        auth.requireAdmin(request, session);
        links.link(id, targetId);
    }

    @DeleteMapping("/{targetId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void unlink(@PathVariable long id, @PathVariable long targetId, HttpServletRequest request, HttpSession session) {
        auth.requireAdmin(request, session);
        links.unlink(id, targetId);
    }
}
