package com.example.triplesweb.service;

import com.example.triplesweb.dto.CalendarDecorationDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Schedule;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.ScheduleRepository;
import com.example.triplesweb.util.MemberPortraitOptions;
import com.example.triplesweb.util.SchedulePresentation;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
@Slf4j
public class SiteCalendarService {
    private static final Pattern BIRTH_DATE = Pattern.compile("(?:19|20)\\d{2}\\s*[./-]\\s*(\\d{1,2})\\s*[./-]\\s*(\\d{1,2})");
    private static final Pattern BRACKET = Pattern.compile("\\[([^\\]]+)\\]");
    private static final Pattern COLOR = Pattern.compile("#(?:[0-9a-fA-F]{3}|[0-9a-fA-F]{6})");
    private final CalendarDecorationService service;
    private final ArtistRepository artistRepository;
    private final ArtistSnapshotService artistSnapshot;
    private final ScheduleRepository schedules;
    private final Clock clock;

    public enum Kind { SCHEDULE, UNIT, ANNIVERSARY, BIRTHDAY }

    public record Item(String id, Kind kind, LocalDate start, LocalDate end, String title,
                       String shortTitle, String color, String categoryLabel, String href,
                       String description, String artistNames, String unitName, boolean repeatYearly) {}

    public LocalDate today() {
        return LocalDate.now(clock.withZone(DateTimeFormatService.KST));
    }

    /** 조회 끝은 제외하고, 각 항목의 종료일은 포함한다. */
    public List<Item> feed(LocalDate start, LocalDate end) {
        return readFeed(start, end).items();
    }

    public record FeedResult(List<Item> items, int failedSources) {}

    /** 관리자가 등록한 일정 전체. 검색은 기간 제한 없이 이 목록을 쓴다. */
    public List<Item> registeredSchedules() {
        List<Item> result = new ArrayList<>();
        var artists = artistSnapshot.findAll();
        for (var schedule : schedules.findAllWithArtists()) {
            result.add(scheduleItem(schedule, artists));
        }
        result.sort(Comparator.comparing(Item::start).thenComparing(Item::title).thenComparing(Item::id));
        return List.copyOf(result);
    }

    public FeedResult readFeed(LocalDate start, LocalDate end) {
        if (!start.isBefore(end) || ChronoUnit.DAYS.between(start, end) > 400) {
            throw new IllegalArgumentException("일정 조회 범위는 1~400일이어야 합니다.");
        }
        List<Item> result = new ArrayList<>();
        int failedSources = 0;
        try {
            var artists = artistSnapshot.findAll();
            for (var schedule : schedules.findOverlapping(start, end, null)) {
                result.add(scheduleItem(schedule, artists));
            }
        } catch (RuntimeException ex) {
            failedSources++;
            log.warn("공용 일정 피드의 등록 일정 조회 실패 ({})", ex.getClass().getSimpleName());
        }
        if (!append(result, () -> decorationEvents(start, end.minusDays(1)), false)) failedSources++;
        if (!append(result, () -> birthdayEvents(start, end.minusDays(1), artistSnapshot.findAll()), true)) failedSources++;
        result.sort(Comparator.comparing(Item::start)
                .thenComparingInt(item -> switch (item.kind()) {
                    case SCHEDULE -> 0;
                    case UNIT, ANNIVERSARY -> 1;
                    case BIRTHDAY -> 2;
                }).thenComparing(Item::title).thenComparing(Item::id));
        return new FeedResult(List.copyOf(result), failedSources);
    }

    private Item scheduleItem(Schedule schedule, List<Artist> artists) {
        var form = SchedulePresentation.form(schedule, artists);
        String title = form.getDisplayTitle();
        return new Item(form.getId(), Kind.SCHEDULE, form.getStart(),
                form.getRawEnd() == null ? form.getStart() : form.getRawEnd(), title,
                shortTitle(Kind.SCHEDULE, form.getTitle(), ""), color(form.getColor()),
                form.getCategoryLabel(), "/schedule/" + form.getId(), form.getDescription(),
                form.getArtistNames(), "", false);
    }

    private boolean append(List<Item> result, Supplier<List<Map<String, Object>>> source,
                        boolean birthday) {
        try {
            for (Map<String, Object> row : source.get()) {
                LocalDate day = LocalDate.parse((String) row.get("start"));
                Kind kind = birthday ? Kind.BIRTHDAY : "UNIT".equals(row.get("kind")) ? Kind.UNIT : Kind.ANNIVERSARY;
                String title = (String) row.get("title");
                String name = (String) row.getOrDefault("artistName", "");
                result.add(new Item((String) row.get("id"), kind, day, day, title, shortTitle(kind, title, name),
                        color((String) row.get("color")), (String) row.get("categoryLabel"), "/schedule?date=" + day,
                        (String) row.getOrDefault("description", ""), name, (String) row.getOrDefault("unitName", ""),
                        birthday || Boolean.TRUE.equals(row.get("repeatYearly"))));
            }
            return true;
        } catch (RuntimeException ex) {
            log.warn("공용 일정 피드의 {} 조회 실패 ({})", birthday ? "생일" : "기념일", ex.getClass().getSimpleName());
            return false;
        }
    }

    static String shortTitle(Kind kind, String title, String name) {
        return switch (kind) {
            case BIRTHDAY -> MemberPortraitOptions.shortMemberName(name);
            case UNIT, ANNIVERSARY -> title.replaceFirst(" 기념일$", "");
            case SCHEDULE -> {
                Matcher bracket = BRACKET.matcher(title);
                yield bracket.find() ? bracket.group().trim() : title;
            }
        };
    }

    private static String color(String value) {
        return value != null && COLOR.matcher(value).matches() ? value : "#00f5d4";
    }

    /** 조회 기간에 해당하는 유닛·기념일만 반환한다. 매년 반복은 최초 날짜 이후의 같은 월·일이다. */
    public List<Map<String, Object>> decorationEvents(
            LocalDate start,
            LocalDate end) {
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
    public List<Map<String, Object>> birthdays(
            LocalDate start,
            LocalDate end) {
        validateBirthdayRange(start, end);
        return birthdayEvents(start, end, artistRepository.findAll());
    }

    private static void validateBirthdayRange(LocalDate start, LocalDate end) {
        if (end.isBefore(start) || ChronoUnit.DAYS.between(start, end) > 400) {
            throw new IllegalArgumentException("생일 조회 기간은 400일 이내여야 합니다.");
        }
    }

    private List<Map<String, Object>> birthdayEvents(LocalDate start, LocalDate end, List<Artist> artists) {
        List<Map<String, Object>> result = new ArrayList<>();
        for (Artist artist : artists) {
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
                .thenComparingInt(SiteCalendarService::biteSort)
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

}
