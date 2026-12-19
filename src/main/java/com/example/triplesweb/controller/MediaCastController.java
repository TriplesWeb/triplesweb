package com.example.triplesweb.controller;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.MediaCastSuggestionService;
import com.example.triplesweb.service.MediaCastSuggestionService.Preview;
import com.example.triplesweb.service.MediaCastSuggestionService.Result;
import com.example.triplesweb.service.MediaCastSuggestionService.Selection;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@RestController
@RequestMapping("/api/media/official/cast-suggestions")
@RequiredArgsConstructor
public class MediaCastController {
    private final AboutAdminAuth auth;
    private final MediaCastSuggestionService suggestions;

    @GetMapping
    public ResponseEntity<Preview> preview(HttpServletRequest request, HttpSession session) {
        auth.requireAdmin(request, session);
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(suggestions.preview());
    }

    @PostMapping("/youtube")
    public Preview lookup(HttpServletRequest request, HttpSession session) {
        auth.requireAdmin(request, session);
        return suggestions.lookup();
    }

    @PostMapping
    public List<Result> apply(@RequestBody List<Selection> body, HttpServletRequest request, HttpSession session) {
        auth.requireAdmin(request, session);
        if (body.isEmpty() || body.size() > 200 || body.stream().anyMatch(item -> item == null
                || item.youtubeId() == null || item.youtubeId().isBlank() || item.youtubeId().length() > 32)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "적용할 영상을 확인해 주세요.");
        }
        return suggestions.apply(body);
    }
}
