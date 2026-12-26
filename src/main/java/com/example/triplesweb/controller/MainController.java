package com.example.triplesweb.controller;

import com.example.triplesweb.dto.HomeAlbumHero;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.service.AlbumService;
import com.example.triplesweb.service.ArchiveService;
import com.example.triplesweb.service.SiteCalendarService;
import com.example.triplesweb.service.HomeVideoSection;
import com.example.triplesweb.util.ArchiveCardImages;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.ui.ExtendedModelMap;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.GetMapping;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RequiredArgsConstructor
@Controller
@Slf4j
public class MainController {

    private static final int HOME_ARCHIVE_LIMIT = 4;
    private static final int HOME_UPCOMING_LIMIT = 6;
    private static final DateTimeFormatter HOME_DAY =
            DateTimeFormatter.ofPattern("M.d (E)", Locale.KOREAN);
    private static final DateTimeFormatter HOME_RANGE_DAY =
            DateTimeFormatter.ofPattern("M.d", Locale.KOREAN);

    private final ArchiveService archiveService;
    private final AlbumService albumService;
    private final SiteCalendarService calendar;
    private final ObjectMapper objectMapper;
    private final HomeVideoSection homeVideoSection;
    private volatile Map<String, Object> homeSnapshot;

    private record RecentPhoto(String description, String previewUrl) {}

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(fixedDelayString = "${home.cache.refresh-ms:30000}", initialDelay = 30000)
    public void refreshHomeSnapshot() {
        try {
            Model fresh = new ExtendedModelMap();
            populateHome(fresh);
            homeSnapshot = java.util.Collections.unmodifiableMap(new LinkedHashMap<>(fresh.asMap()));
        } catch (RuntimeException ex) {
            log.warn("홈 데이터 갱신 실패: 기존 데이터를 유지합니다", ex);
        }
    }

    @GetMapping("/")
    public String mainPage(Model model) {
        Map<String, Object> snapshot = homeSnapshot;
        if (snapshot != null && calendar.today().toString().equals(snapshot.get("homeScheduleToday"))) {
            model.addAllAttributes(snapshot);
        } else {
            populateHome(model);
        }
        model.addAttribute("homeVideos", homeVideoSection.forVisit(calendar.today()));
        return "main";
    }

    private void populateHome(Model model) {

        LocalDate today = calendar.today();
        YearMonth month = YearMonth.from(today);
        LocalDate first = month.atDay(1);
        List<SiteCalendarService.Item> feed = calendar.feed(first, today.plusYears(1).plusDays(1));
        String schedulesJson = "[]";
        try {
            schedulesJson = objectMapper.writeValueAsString(feed)
                    .replace("<", "\\u003c").replace("&", "\\u0026");
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            log.warn("홈 일정 JSON 생성 실패 ({})", ex.getClass().getSimpleName());
        }

        HomeAlbumHero homeAlbumHero = albumService.findLatestHomeHero();
        model.addAttribute("homeAlbumHero", homeAlbumHero);
        model.addAttribute("albumHref", homeAlbumHero.getHref());
        model.addAttribute("recentPhotos", archiveService.pageByType(MediaType.IMAGE, 0, HOME_ARCHIVE_LIMIT, null)
                .getContent().stream()
                .filter(photo -> photo.getFile() != null && photo.getFile().getUrl() != null)
                .map(photo -> new RecentPhoto(photo.getDescription() == null ? "" : photo.getDescription(),
                        ArchiveCardImages.previewUrl(photo.getFile().getUrl())))
                .toList());
        model.addAttribute("recentVideos", archiveService.pageByType(MediaType.VIDEO, 0, HOME_ARCHIVE_LIMIT, null)
                .getContent());
        model.addAttribute("schedulesJson", schedulesJson);
        model.addAttribute("homeScheduleMonth", month.toString());
        model.addAttribute("homeScheduleMonthLabel", month.getYear() + "년 " + month.getMonthValue() + "월");
        model.addAttribute("homeScheduleToday", today.toString());
        var upcoming = feed.stream().filter(item -> !item.end().isBefore(today)).toList();
        model.addAttribute("upcomingSchedules", upcoming.stream().limit(HOME_UPCOMING_LIMIT)
                .map(item -> upcomingRow(item, today)).toList());
        model.addAttribute("hasUpcomingSchedules", !upcoming.isEmpty());
        if (upcoming.size() > HOME_UPCOMING_LIMIT) {
            model.addAttribute("moreUpcoming", upcoming.size() - HOME_UPCOMING_LIMIT);
        }
        model.addAttribute("isHomePage", true);
    }

    private static Map<String, String> upcomingRow(SiteCalendarService.Item item, LocalDate today) {
        long days = ChronoUnit.DAYS.between(today, item.start());
        String date = item.start().equals(item.end()) ? item.start().format(HOME_DAY)
                : item.start().format(HOME_RANGE_DAY) + "–" + item.end().format(HOME_RANGE_DAY);
        String prefix = switch (item.kind()) {
            case BIRTHDAY -> "🎂 ";
            case UNIT -> "★ ";
            case ANNIVERSARY -> "🎉 ";
            default -> "";
        };
        return Map.of("displayTitle", prefix + item.title(), "href", item.href(),
                "dateLabel", date, "color", item.color(), "categoryLabel", item.categoryLabel(),
                "dayBadge", days <= 0 ? "오늘" : "D-" + days);
    }
}
