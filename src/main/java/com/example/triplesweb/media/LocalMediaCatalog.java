package com.example.triplesweb.media;

import com.example.triplesweb.config.ProjectRoot;
import com.example.triplesweb.dto.MediaDto;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * Applies local catalog additions and corrections to the normal database results.
 * The hashtag list is on the classpath so an IntelliJ run finds it without the process
 * working directory being the project root. Production does not use the local profile,
 * so that list stays out of the shared database catalog.
 */
@Slf4j
@Component
public class LocalMediaCatalog {
    static final String BUNDLED = "/media/local-hashtag-videos.json";

    private final Map<String, Video> videos;

    @Autowired
    public LocalMediaCatalog(ObjectMapper mapper,
                             @Value("${media.local-catalog.path:${MEDIA_LOCAL_CATALOG_PATH:}}") String path,
                             @Value("${media.local-catalog.extra:${MEDIA_LOCAL_CATALOG_EXTRA:}}") String extra,
                             Environment environment) {
        this(mapper, path, extra, localProfile(environment));
    }

    LocalMediaCatalog(ObjectMapper mapper, String path, String extra) {
        this(mapper, path, extra, false);
    }

    LocalMediaCatalog(ObjectMapper mapper, String path, String extra, boolean bundled) {
        Map<String, Video> loaded = new LinkedHashMap<>();
        if (bundled) loaded.putAll(readResource(mapper, BUNDLED));
        loaded.putAll(read(mapper, extra));
        read(mapper, path).forEach(loaded::put);
        videos = loaded;
    }

    /** 활성 프로파일이 있으면 그것만 본다. 테스트의 default=local 이 운영 목록을 끼워 넣지 않게 한다. */
    static boolean localProfile(Environment environment) {
        if (environment == null) return false;
        String[] active = environment.getActiveProfiles();
        if (active.length > 0) return Arrays.asList(active).contains("local");
        return Arrays.asList(environment.getDefaultProfiles()).contains("local");
    }

    public boolean hasTab(String tab) {
        return videos.values().stream().anyMatch(video -> !video.hidden() && tab.equals(video.tab()));
    }

    public boolean affectsTab(String tab) {
        return hasTab(tab) || videos.values().stream().anyMatch(video -> video.hidden() || video.changesTab());
    }

    public boolean isHidden(String youtubeId) {
        Video local = videos.get(key(youtubeId));
        return local != null && local.hidden();
    }

    public MediaDto applyTabOverride(MediaDto stored) {
        Video local = videos.get(key(stored.getYoutubeId()));
        if (local != null && local.changesTab()) {
            if (!MediaTab.SHORTS.getKey().equals(stored.getTab())) stored.setTab(local.tab());
            if (local.isCuratedFancam()) {
                String names = Stream.of(stored.getArtistNames(), local.artistNames())
                        .filter(value -> value != null && !value.isBlank())
                        .flatMap(value -> Stream.of(value.split(",")))
                        .map(String::strip)
                        .filter(value -> !value.isEmpty())
                        .distinct()
                        .collect(Collectors.joining(", "));
                stored.setArtistNames(names);
            }
        }
        return stored;
    }

    public Optional<MediaDto> findOne(String youtubeId) {
        return Optional.ofNullable(videos.get(key(youtubeId))).filter(video -> !video.hidden()).map(Video::toDto);
    }

    public List<MediaDto> appendMissing(List<MediaDto> stored) {
        if (videos.isEmpty()) return stored;
        var merged = new LinkedHashMap<String, MediaDto>();
        for (MediaDto video : stored) {
            if (video.isSocial() || !isHidden(video.getYoutubeId())) merged.putIfAbsent(key(video.getMediaKey()), video);
        }
        videos.forEach((id, video) -> {
            if (!video.hidden() && !merged.containsKey(id)) merged.put(id, video.toDto());
        });
        return List.copyOf(merged.values());
    }

    private static Map<String, Video> read(ObjectMapper mapper, String path) {
        Path file = ProjectRoot.locate(path, ProjectRoot.searchStarts());
        if (file == null) return Map.of();
        try (InputStream in = Files.newInputStream(file)) {
            return parse(mapper, in, file.toString());
        } catch (IOException ex) {
            log.warn("Could not read local media catalog {}: {}", file, ex.getMessage());
            return Map.of();
        }
    }

    private static Map<String, Video> readResource(ObjectMapper mapper, String resource) {
        try (InputStream in = LocalMediaCatalog.class.getResourceAsStream(resource)) {
            if (in == null) {
                log.warn("Bundled local media catalog is missing: {}", resource);
                return Map.of();
            }
            return parse(mapper, in, "classpath:" + resource);
        } catch (IOException ex) {
            log.warn("Could not read local media catalog {}: {}", resource, ex.getMessage());
            return Map.of();
        }
    }

    private static Map<String, Video> parse(ObjectMapper mapper, InputStream in, String source) throws IOException {
        List<Video> entries = mapper.readValue(in, new TypeReference<>() {});
        if (entries == null) return Map.of();
        var result = new LinkedHashMap<String, Video>();
        for (Video entry : entries) {
            if (entry != null && entry.youtubeId() != null && entry.youtubeId().matches("[A-Za-z0-9_-]{11}")
                    && (entry.hidden() || (entry.tab() != null && entry.title() != null && !entry.title().isBlank()))) {
                result.putIfAbsent(key(entry.youtubeId()), entry);
            }
        }
        log.info("Loaded {} local media videos from {}", result.size(), source);
        return result;
    }

    private static String key(String youtubeId) {
        return youtubeId == null ? "" : youtubeId.toLowerCase(Locale.ROOT);
    }

    private record Video(String youtubeId, String tab, String title, String duration, long views,
                         String description, String artistNames, String publishedOn, String channelId, boolean hidden, boolean overrideTab) {
        private boolean changesTab() {
            return !hidden && (overrideTab || MediaTab.MUSIC.getKey().equals(tab));
        }

        private boolean isCuratedFancam() {
            return overrideTab && MediaTab.FANCAM.getKey().equals(tab);
        }

        private MediaDto toDto() {
            return MediaDto.builder().youtubeId(youtubeId).channelId(channelId)
                    .tab(MediaTabClassifier.correctMvTab(tab, title)).title(title).duration(duration)
                    .views(views).viewCountFmt(NumberFormat.getInstance().format(views))
                    .description(description).artistNames(artistNames)
                    .publishedOn(publishedOn).build();
        }
    }
}
