package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.util.MediaOrdering;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
@Slf4j
public class HomeVideoSection {
    private static final String ANDLESS_ID = "uqJ6GDJSyfY";
    private static final Hero FALLBACK = new Hero(ANDLESS_ID, "LOVE & POP Pt.2 : Andless", null);
    private static final String MV_MARKER = "M/V|MV|Music\\s+Video|뮤직\\s*비디오|뮤비";
    private static final String MV_TRAILER = "(?:\\s*(?:\\([^()]*\\)|\\[[^\\[\\]]*\\]))*(?:\\s*\\|.*)?\\s*$";
    private static final Pattern MV_TITLE = Pattern.compile("(?iU)\\b(?:" + MV_MARKER + ")\\b" + MV_TRAILER);
    private static final Pattern EXCLUDED = Pattern.compile(
            "(?i)티저|teaser|reaction|리액션|behind|비하인드|making|메이킹|lyric|dance|performance|medley|commentary|visualizer|#shorts|같이\\s*봐|같이\\s*보");
    private static final Pattern GROUP_PREFIX = Pattern.compile("(?i)^tripleS\\s*\\(트리플에스\\)\\s*");
    private static final Pattern MV_SUFFIX = Pattern.compile("(?iU)\\s+(?:Official\\s+)?(?:" + MV_MARKER + ")\\b" + MV_TRAILER);
    private static final Pattern YOUTUBE_ID = Pattern.compile("[A-Za-z0-9_-]{11}");
    private static final Comparator<ReleasedVideo> NEWEST = Comparator
            .comparing(ReleasedVideo::date)
            .thenComparing(item -> item.video().getId(), Comparator.nullsFirst(Comparator.naturalOrder()))
            .reversed();

    private final MediaService media;
    private final MediaNavService navigation;
    private final MediaShortsPolicy shortsPolicy;

    private volatile Snapshot last;

    public static Content empty() {
        return new Content(FALLBACK, List.of(), List.of());
    }

    public Content forVisit(LocalDate today) {
        Snapshot observed = last;
        try {
            List<MediaDto> videos = observed == null ? media.listAll() : media.listAllWithoutWaiting();
            if (observed != null && observed.source() == videos && observed.date().equals(today)) {
                return observed.content();
            }
            if (!videos.isEmpty()) return contentFor(videos, today);
        } catch (RuntimeException ex) {
            log.warn("홈 공식 미디어를 읽지 못했습니다", ex);
        }
        Snapshot previous = last;
        return previous == null ? empty() : previous.content();
    }

    private synchronized Content contentFor(List<MediaDto> videos, LocalDate today) {
        Snapshot previous = last;
        if (previous != null && previous.source() == videos && previous.date().equals(today)) {
            return previous.content();
        }
        Content content = buildContent(videos, today);
        last = new Snapshot(videos, today, content);
        return content;
    }

    private Content buildContent(List<MediaDto> videos, LocalDate today) {
        List<ReleasedVideo> released = videos.stream()
                .filter(video -> !video.isSocial() && video.getYoutubeId() != null
                        && YOUTUBE_ID.matcher(video.getYoutubeId()).matches())
                .map(video -> new ReleasedVideo(video, dateOf(video.getPublishedOn())))
                .filter(item -> item.date() != null && !item.date().isAfter(today))
                .sorted(NEWEST).toList();
        Hero hero = released.stream().filter(item -> isOfficialMv(item.video()))
                .findFirst().map(HomeVideoSection::heroOf).orElse(FALLBACK);

        var nav = navigation.state();
        var tabs = (nav != null && nav.ready() ? nav.tabs() : MediaNavService.defaults()).stream()
                .filter(tab -> !MediaNavService.POOL.equals(tab.key())).toList();
        var labels = tabs.stream().collect(Collectors.toMap(
                MediaNavService.TabDef::key, MediaNavService.TabDef::label, (first, second) -> first));
        Set<String> populated = videos.stream().map(MediaDto::getTab).collect(Collectors.toSet());
        List<TabLink> links = tabs.stream().filter(tab -> populated.contains(tab.key())).limit(5)
                .map(tab -> new TabLink(tab.label(), "/media/official?tab=" + tab.key())).toList();
        String heroId = hero.id();
        List<Card> cards = released.stream()
                .filter(item -> item.video().getTab() != null && labels.containsKey(item.video().getTab())
                        && !MediaTab.SHORTS.getKey().equals(item.video().getTab())
                        && !heroId.equals(item.video().getYoutubeId()))
                .limit(8)
                .map(item -> new Card(item.video().getYoutubeId(), item.video().getTitle(),
                        item.video().getDuration(), labels.get(item.video().getTab()), item.date()))
                .toList();
        return new Content(hero, links, cards);
    }

    private boolean isOfficialMv(MediaDto video) {
        String title = video.getTitle();
        if (!MediaTab.MV.getKey().equals(video.getTab()) || !shortsPolicy.officialChannel(video.getChannelId())
                || title == null || !MV_TITLE.matcher(title).find() || EXCLUDED.matcher(title).find()) return false;
        Integer duration = MediaOrdering.durationSeconds(video.getDuration());
        return duration != null && duration >= 60;
    }

    private static LocalDate dateOf(String raw) {
        if (raw == null) return null;
        try {
            return LocalDate.parse(raw);
        } catch (DateTimeParseException ex) {
            return null;
        }
    }

    private static Hero heroOf(ReleasedVideo item) {
        String title = item.video().getTitle();
        String shortTitle = MV_SUFFIX.matcher(GROUP_PREFIX.matcher(title).replaceFirst("").strip()).replaceFirst("").strip();
        return new Hero(item.video().getYoutubeId(), shortTitle.isBlank() ? title : shortTitle, item.date());
    }

    private record Snapshot(List<MediaDto> source, LocalDate date, Content content) {}
    private record ReleasedVideo(MediaDto video, LocalDate date) {}
    public record Hero(String id, String title, LocalDate date) {}
    public record TabLink(String label, String href) {}
    public record Card(String id, String title, String duration, String tabLabel, LocalDate date) {}
    public record Content(Hero hero, List<TabLink> tabs, List<Card> cards) {
        public boolean hasCards() { return !cards.isEmpty(); }
    }
}
