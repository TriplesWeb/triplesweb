package com.example.triplesweb.controller;

import com.example.triplesweb.service.SiteCalendarService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class ScheduleFeedController {
    private final SiteCalendarService calendar;

    @GetMapping("/api/schedule/feed")
    public List<SiteCalendarService.Item> feed(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        try {
            var result = calendar.readFeed(start, end);
            if (result.failedSources() == 3) {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "일정을 불러오지 못했습니다.");
            }
            return result.items();
        } catch (IllegalArgumentException ex) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, ex.getMessage());
        }
    }
}
