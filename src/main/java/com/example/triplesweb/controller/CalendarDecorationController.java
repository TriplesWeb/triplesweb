package com.example.triplesweb.controller;

import com.example.triplesweb.dto.CalendarDecorationDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.CalendarDecorationService;
import com.example.triplesweb.util.MemberPortraitOptions;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@RestController
// TODO: 다음 PR에서 이전 API 주소 매핑을 제거한다.
@RequestMapping({"/api/schedule/decorations", "/api/calendar-decorations"})
@RequiredArgsConstructor
public class CalendarDecorationController {
    private static final Pattern BIRTH_DATE = Pattern.compile("(?:19|20)\\d{2}\\s*[./-]\\s*(\\d{1,2})\\s*[./-]\\s*(\\d{1,2})");
    private final CalendarDecorationService service;
    private final ArtistRepository artistRepository;
    private final AboutAdminAuth adminAuth;

    @GetMapping
    public List<CalendarDecorationDto> list() {
        return service.findAll();
    }

    /** 조회 기간에 해당하는 유닛·기념일만 반환한다. 매년 반복은 최초 날짜 이후의 같은 월·일이다. */
    @GetMapping("/events")
    public List<Map<String, Object>> decorationEvents(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        if (end.isBefore(start) || ChronoUnit.DAYS.between(start, end) > 400) {
            throw new IllegalArgumentException("기념일 조회 기간은 400일 이내여야 합니다.");
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (CalendarDecorationDto item : service.findAll()) {
            if (item.eventDate() == null) continue;
            int originYear = item.eventDate().getYear();
            int fromYear = Math.max(originYear, start.getYear());
            int toYear = item.repeatYearly() ? end.getYear() : originYear;
            for (int year = fromYear; year <= toYear; year++) {
                LocalDate occurrence = occurrence(year, item.eventDate());
                if (occurrence == null || occurrence.isBefore(item.eventDate())
                        || occurrence.isBefore(start) || occurrence.isAfter(end)) {
                    continue;
                }
                Map<String, Object> event = new LinkedHashMap<>();
                event.put("id", "decoration-" + item.id() + "-" + year);
                event.put("title", item.title());
                event.put("start", occurrence.toString());
                event.put("kind", item.kind() == null ? "" : item.kind());
                event.put("unitName", item.unitName() == null ? "" : item.unitName());
                event.put("description", item.description() == null ? "" : item.description());
                if (item.imageUrl() != null && !item.imageUrl().isBlank()) event.put("imageUrl", item.imageUrl());
                event.put("color", item.color() == null || item.color().isBlank() ? "#00f5d4" : item.color());
                event.put("repeatYearly", item.repeatYearly());
                event.put("categoryLabel", "UNIT".equals(item.kind()) ? "유닛" : "기념일");
                result.add(event);
            }
        }
        return result;
    }

    /** Artist.birthDate에서 월/일을 추출해 조회 범위에 맞는 매년 반복 생일을 반환한다. */
    @GetMapping("/birthdays")
    public List<Map<String, Object>> birthdays(
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate start,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate end) {
        if (end.isBefore(start) || ChronoUnit.DAYS.between(start, end) > 400) {
            throw new IllegalArgumentException("생일 조회 기간은 400일 이내여야 합니다.");
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Artist artist : artistRepository.findAll()) {
            if (artist.getBirthDate() == null || artist.getName() == null || artist.getName().isBlank()) continue;
            Matcher matcher = BIRTH_DATE.matcher(artist.getBirthDate());
            if (!matcher.find()) continue;
            int month = Integer.parseInt(matcher.group(1));
            int day = Integer.parseInt(matcher.group(2));
            for (int year = start.getYear(); year <= end.getYear(); year++) {
                try {
                    LocalDate birthday = LocalDate.of(year, month, day);
                    if (birthday.isBefore(start) || birthday.isAfter(end)) continue;
                    Map<String, Object> birthdayEvent = new LinkedHashMap<>();
                    birthdayEvent.put("id", "birthday-" + artist.getArtistId() + "-" + year);
                    birthdayEvent.put("title", artist.getName() + " 생일");
                    birthdayEvent.put("start", birthday.toString());
                    birthdayEvent.put("color", artist.getColor() == null ? "#00f5d4" : artist.getColor());
                    birthdayEvent.put("categoryLabel", "생일");
                    birthdayEvent.put("kind", "BIRTHDAY");
                    birthdayEvent.put("artistName", artist.getName());
                    birthdayEvent.put("description", artist.getName() + "의 생일입니다.");
                    int biteImageNumber = MemberPortraitOptions.biteImageNumber(artist.getEngName());
                    if (biteImageNumber > 0) {
                        birthdayEvent.put("imageUrl", "/images/artist/bite/" + biteImageNumber + ".png");
                    }
                    result.add(birthdayEvent);
                } catch (DateTimeException ignored) {
                    // 윤년이 아닌 해의 2월 29일은 표시하지 않는다.
                }
            }
        }
        result.sort(Comparator
                .comparing((Map<String, Object> row) -> String.valueOf(row.get("start")))
                .thenComparingInt(CalendarDecorationController::biteSort)
                .thenComparing(row -> String.valueOf(row.get("title"))));
        return result;
    }

    private static int biteSort(Map<String, Object> row) {
        String imageUrl = String.valueOf(row.getOrDefault("imageUrl", ""));
        int slash = imageUrl.lastIndexOf('/');
        int dot = imageUrl.lastIndexOf('.');
        if (slash < 0 || dot <= slash) return Integer.MAX_VALUE;
        try {
            return Integer.parseInt(imageUrl.substring(slash + 1, dot));
        } catch (NumberFormatException ignored) {
            return Integer.MAX_VALUE;
        }
    }

    private static LocalDate occurrence(int year, LocalDate origin) {
        try {
            return LocalDate.of(year, origin.getMonthValue(), origin.getDayOfMonth());
        } catch (DateTimeException ignored) {
            return null;
        }
    }

    @PostMapping
    public CalendarDecorationDto create(
            @RequestParam String title,
            @RequestParam String kind,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate eventDate,
            @RequestParam(required = false) String unitName,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String color,
            @RequestParam(defaultValue = "false") boolean repeatYearly,
            @RequestParam(required = false) MultipartFile image,
            HttpServletRequest request, HttpSession session) {
        adminAuth.requireAdmin(request, session);
        return service.create(title, kind, eventDate, unitName, description, color, repeatYearly, image);
    }

    @PostMapping("/{id}")
    public CalendarDecorationDto update(
            @PathVariable long id,
            @RequestParam String title,
            @RequestParam String kind,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate eventDate,
            @RequestParam(required = false) String unitName,
            @RequestParam(required = false) String description,
            @RequestParam(required = false) String color,
            @RequestParam(defaultValue = "false") boolean repeatYearly,
            @RequestParam(required = false) MultipartFile image,
            @RequestParam(defaultValue = "false") boolean clearImage,
            HttpServletRequest request, HttpSession session) {
        adminAuth.requireAdmin(request, session);
        return service.update(id, title, kind, eventDate, unitName, description, color, repeatYearly, image, clearImage);
    }

    @DeleteMapping("/{id}")
    public void delete(@PathVariable long id, HttpServletRequest request, HttpSession session) {
        adminAuth.requireAdmin(request, session);
        service.delete(id);
    }

    @ExceptionHandler(IllegalArgumentException.class)
    public ResponseEntity<Map<String, String>> invalidInput(IllegalArgumentException error) {
        return ResponseEntity.badRequest().body(Map.of("message", error.getMessage()));
    }
}
