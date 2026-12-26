package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.util.ImageUrls;
import com.example.triplesweb.util.SearchQuery;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.function.Supplier;
import java.util.regex.Pattern;

@Service
@Slf4j
public class SiteAlertsService {

    private final ObjektService objekts;
    private final ObjektLiveSettings live;
    private final AlbumService albums;
    private final EventService events;
    private final SiteCalendarService calendar;
    private final ArtistSnapshotService artists;
    private final UnitService units;
    private final Clock clock;

    @Autowired
    public SiteAlertsService(ObjektService objekts, ObjektLiveSettings live, AlbumService albums,
                             EventService events, SiteCalendarService calendar,
                             ArtistSnapshotService artists, UnitService units, Clock clock) {
        this.objekts = objekts;
        this.live = live;
        this.albums = albums;
        this.events = events;
        this.calendar = calendar;
        this.artists = artists;
        this.units = units;
        this.clock = clock;
    }

    SiteAlertsService(ObjektService objekts, ObjektLiveSettings live, AlbumService albums,
                      EventService events, SiteCalendarService calendar, Clock clock) {
        this(objekts, live, albums, events, calendar, null, null, clock);
    }

    private static final Pattern FAN = Pattern.compile("팬\\s*(?:미팅|콘)|fan[\\s-]*(?:meet(?:ing)?|con)", Pattern.CASE_INSENSITIVE);
    private static final Pattern CONCERT = Pattern.compile("콘서트|공연|투어|\\b(?:concert|performance|tour)\\b", Pattern.CASE_INSENSITIVE);
    private record Snapshot(LocalDate day, Instant expires, List<Item> items) {}
    public record Item(String id, String type, String title, String detail, String href, String imageUrl, String color) {}
    private volatile Snapshot snapshot;

    public Map<String, Object> alerts() {
        Instant now = clock.instant();
        LocalDate today = now.atZone(ObjektLiveSettings.ZONE).toLocalDate();
        Map<String, Object> body = new LinkedHashMap<>();
        List<Map<String, Object>> drops = releasedToday(dropAlerts(), today);
        body.put("catalogSig", objekts.catalogSignature());
        body.put("catalogCount", objekts.catalogCount());
        body.put("dropWindow", live.dropWindow() && !drops.isEmpty());
        body.put("objekts", drops);
        List<Item> items = new ArrayList<>();
        for (var drop : drops) {
            String title = value(drop.get("label"));
            String href = value(drop.get("href"));
            String key = href.isBlank() ? value(drop.get("collectionId")) : href;
            items.add(item(today, "OBJEKT", key, title, "새 오브젝트 출시",
                    href.isBlank() ? "/cosmo/objekts" : href, value(drop.get("imageUrl")), "#795ac8"));
        }
        items.addAll(dailyItems(today, now));
        body.put("today", today.toString());
        body.put("nextRefreshMs", Duration.between(now, today.plusDays(1)
                .atStartOfDay(ObjektLiveSettings.ZONE).toInstant()).toMillis());
        body.put("items", List.copyOf(items));
        return body;
    }

    private List<Item> dailyItems(LocalDate today, Instant now) {
        Snapshot cached = snapshot;
        if (valid(cached, today, now)) return cached.items();
        synchronized (this) {
            if (valid(snapshot, today, now)) return snapshot.items();
            List<Item> items = new ArrayList<>();
            items.addAll(read("앨범", () -> releaseItems(today)));
            items.addAll(read("공연", () -> eventItems(today)));
            List<Item> preferred = List.copyOf(items);
            Map<String, String> memberImages = artistImages();
            Map<String, String> unitImages = unitImages();
            items.addAll(read("일정", () -> calendar.feed(today, today.plusDays(1)).stream()
                    .filter(row -> !today.isBefore(row.start()) && !today.isAfter(row.end()))
                    .map(row -> calendarItem(today, row, memberImages, unitImages))
                    .filter(java.util.Objects::nonNull)
                    .filter(row -> preferred.stream().noneMatch(candidate -> duplicate(candidate, row)))
                    .toList()));
            snapshot = new Snapshot(today, now.plusSeconds(60), List.copyOf(items));
            return snapshot.items();
        }
    }

    private static boolean valid(Snapshot cached, LocalDate today, Instant now) {
        return cached != null && today.equals(cached.day()) && now.isBefore(cached.expires());
    }

    private List<Item> releaseItems(LocalDate today) {
        return albums.listAll().stream()
                .filter(album -> today.equals(parseDate(album.getReleaseDate())))
                .map(album -> item(today, "RELEASE", value(album.getAlbumId()), album.getAlbumName(),
                        "새 앨범 발매", "/about/albums/" + album.getAlbumId(), album.getDisplayAlbumImage(), "#a24870"))
                .toList();
    }

    private List<Item> eventItems(LocalDate today) {
        List<Item> items = new ArrayList<>();
        for (var section : events.listGroupedBySection()) {
            String type = eventType(value(section.getName()));
            if (type.isEmpty()) continue;
            for (var event : section.getEvents()) {
                for (var stop : event.getStopDates()) {
                    String[] dates = value(stop.date()).split("[~～]", -1);
                    LocalDate start = parseDate(dates[0]);
                    LocalDate end = dates.length == 1 ? start : parseDate(dates[dates.length - 1]);
                    if (start == null || end == null || today.isBefore(start) || today.isAfter(end)) continue;
                    String detail = stop.region() == null || stop.region().isBlank() ? stop.venue() : stop.region();
                    String stopKey = stop.id() == null ? stop.date() + ":" + value(stop.venue())
                            + ":" + value(stop.region()) : stop.id().toString();
                    items.add(item(today, type, event.getEventId() + ":" + stopKey, event.getEventName(), detail,
                            "/info/events/" + event.getEventId(), event.getDisplayEventImage(), "#275d9b"));
                }
            }
        }
        return items.stream().distinct().toList();
    }

    private Map<String, String> artistImages() {
        if (artists == null) return Map.of();
        try {
            Map<String, String> map = new HashMap<>();
            List<Artist> all = artists.findAll();
            if (all == null) return Map.of();
            for (Artist artist : all) {
                if (artist == null) continue;
                String image = artist.getDisplayProfileImage();
                if (image == null || image.isBlank() || ImageUrls.PLACEHOLDER.equals(image)) continue;
                String name = value(artist.getName()).strip();
                if (!name.isEmpty()) map.putIfAbsent(name, image);
            }
            return map;
        } catch (RuntimeException ex) {
            log.warn("오늘 알림 멤버 사진 조회 실패 ({})", ex.getClass().getSimpleName());
            return Map.of();
        }
    }

    private Map<String, String> unitImages() {
        if (units == null) return Map.of();
        try {
            Map<String, String> map = new HashMap<>();
            List<Unit> visible = units.listVisibleForArchive();
            if (visible == null) return Map.of();
            for (Unit unit : visible) {
                if (unit == null) continue;
                String image = unit.getDisplayUnitImage();
                if (image == null || image.isBlank() || ImageUrls.PLACEHOLDER.equals(image)) continue;
                putUnitImage(map, unit.getUnitName(), image);
                putUnitImage(map, unit.getSmallName(), image);
            }
            return map;
        } catch (RuntimeException ex) {
            log.warn("오늘 알림 유닛 사진 조회 실패 ({})", ex.getClass().getSimpleName());
            return Map.of();
        }
    }

    private static void putUnitImage(Map<String, String> map, String key, String image) {
        String normalized = SearchQuery.normalize(key);
        if (!normalized.isEmpty()) map.putIfAbsent(normalized, image);
    }

    private static Item calendarItem(LocalDate today, SiteCalendarService.Item row,
                                     Map<String, String> memberImages, Map<String, String> unitImages) {
        String type = switch (row.kind()) {
            case BIRTHDAY -> "BIRTHDAY";
            case ANNIVERSARY, UNIT -> "ANNIVERSARY";
            case SCHEDULE -> {
                String event = eventType(value(row.title()));
                if (!event.isEmpty()) yield event;
                yield switch (value(row.categoryLabel())) {
                    case "기념일" -> "ANNIVERSARY";
                    case "행사" -> "EVENT";
                    case "발매" -> "RELEASE";
                    default -> "";
                };
            }
        };
        if (type.isEmpty()) return null;
        String description = value(row.description()).replaceAll("<[^>]*>", " ").strip();
        String detail = description.isBlank() ? value(row.categoryLabel()) : description.substring(0, Math.min(100, description.length()));
        String imageUrl = switch (row.kind()) {
            case BIRTHDAY -> memberImages.getOrDefault(value(row.artistNames()).strip(), "");
            case UNIT -> {
                String byUnit = unitImages.getOrDefault(SearchQuery.normalize(row.unitName()), "");
                yield !byUnit.isEmpty() ? byUnit : unitImages.getOrDefault(SearchQuery.normalize(row.shortTitle()), "");
            }
            default -> "";
        };
        return item(today, type, "calendar:" + row.id(), row.title(), detail, row.href(), imageUrl, row.color());
    }

    private static String eventType(String text) {
        if (FAN.matcher(text).find()) return "FANMEETING";
        return CONCERT.matcher(text).find() ? "CONCERT" : "";
    }

    private static boolean duplicate(Item preferred, Item schedule) {
        if (!preferred.type().equals(schedule.type()) && !"EVENT".equals(schedule.type())) return false;
        String title = normalizedTitle(preferred.title());
        String other = normalizedTitle(schedule.title());
        String place = normalizedTitle(preferred.detail());
        if (title.isEmpty()) return false;
        if (title.equals(other)) return true;
        if ("RELEASE".equals(preferred.type())) return title.length() >= 4 && other.contains(title);
        return (!place.isEmpty() && (other.equals(title + place) || other.equals(title + "in" + place)))
                || (title.length() >= 8 && other.startsWith(title + "in"));
    }

    private static String normalizedTitle(String title) {
        return value(title).toLowerCase(Locale.ROOT).replaceAll("발매|출시|앨범|컴백|release|comeback", "")
                .replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static Item item(LocalDate day, String type, String key, String title, String detail,
                             String href, String imageUrl, String color) {
        return new Item(day + ":" + type + ":" + key, type, value(title), value(detail), value(href),
                ImageUrls.PLACEHOLDER.equals(imageUrl) ? "" : value(imageUrl), value(color));
    }

    private static String value(Object value) {
        return value == null ? "" : value.toString();
    }

    private static LocalDate parseDate(String date) {
        String value = value(date).strip().replace('.', '-');
        try {
            return value.length() == 8 ? LocalDate.parse(value, DateTimeFormatter.BASIC_ISO_DATE) : LocalDate.parse(value);
        } catch (DateTimeParseException ignored) {
            return null;
        }
    }

    private static List<Item> read(String source, Supplier<List<Item>> reader) {
        try {
            return reader.get();
        } catch (RuntimeException ex) {
            log.warn("오늘 알림 {} 조회 실패 ({})", source, ex.getClass().getSimpleName());
            return List.of();
        }
    }

    private List<Map<String, Object>> dropAlerts() {
        try {
            List<Map<String, Object>> drops = objekts.newestDrops();
            return drops == null ? List.of() : drops;
        } catch (RuntimeException ignored) {
            return List.of();
        }
    }

    /** 한국 날짜 기준으로 오늘 출시된 드롭만 최신 3개까지 남긴다. */
    static List<Map<String, Object>> releasedToday(List<Map<String, Object>> drops, LocalDate today) {
        if (drops == null || drops.isEmpty() || today == null) return List.of();
        List<Map<String, Object>> recent = new ArrayList<>();
        for (Map<String, Object> drop : drops) {
            LocalDate released = dropDate(drop == null ? null : drop.get("createdAt"));
            if (released == null || !released.equals(today)) continue;
            recent.add(drop);
            if (recent.size() == ObjektService.DROP_ALERT_LIMIT) break;
        }
        return recent;
    }

    static LocalDate dropDate(Object createdAt) {
        if (createdAt == null) return null;
        String text = createdAt.toString().trim();
        if (text.isEmpty() || "null".equalsIgnoreCase(text)) return null;
        try {
            if (text.length() >= 19 && (text.charAt(10) == 'T' || text.charAt(10) == ' ')) {
                return instant(text).atZone(ObjektLiveSettings.ZONE).toLocalDate();
            }
            if (text.length() >= 10) return LocalDate.parse(text.substring(0, 10));
        } catch (RuntimeException ignored) {
            return null;
        }
        return null;
    }

    private static Instant instant(String text) {
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException ignored) {
        }
        try {
            return OffsetDateTime.parse(text).toInstant();
        } catch (DateTimeParseException ignored) {
        }
        String local = text.length() > 19 && text.charAt(10) == ' ' ? text.replaceFirst(" ", "T") : text;
        if (local.length() > 19) local = local.substring(0, 19);
        return LocalDateTime.parse(local).atZone(ObjektLiveSettings.ZONE).toInstant();
    }
}
