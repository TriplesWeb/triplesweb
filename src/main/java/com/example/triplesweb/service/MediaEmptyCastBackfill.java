package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaStoredCast;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * 이 버전이 처음 기동할 때, 이미 올라와 있고 출연이 비어 있는 영상만 멤버에 연결한다.
 * 이후 자동 업로드는 이 채우기에 넣지 않는다.
 */
@Slf4j
@Service
public class MediaEmptyCastBackfill {
    static final int BATCH = 50;
    private static final String ADMIN_MARK = "\u200b";

    private final JdbcTemplate jdbc;
    private final MediaRepository mediaRepository;
    private final ArtistRepository artistRepository;
    private final YoutubeDataApiClient youtube;
    private final MediaCatalogCache catalogCache;
    private final TransactionTemplate transactions;
    private final String officialChannelId;

    public MediaEmptyCastBackfill(
            JdbcTemplate jdbc,
            MediaRepository mediaRepository,
            ArtistRepository artistRepository,
            YoutubeDataApiClient youtube,
            MediaCatalogCache catalogCache,
            PlatformTransactionManager transactionManager,
            @Value("${youtube.channel.id:UCJnL-TBcsYrF2SLs7tmiC8Q}") String officialChannelId
    ) {
        this.jdbc = jdbc;
        this.mediaRepository = mediaRepository;
        this.artistRepository = artistRepository;
        this.youtube = youtube;
        this.catalogCache = catalogCache;
        this.transactions = new TransactionTemplate(transactionManager);
        this.officialChannelId = officialChannelId;
    }

    public int fillOnce() {
        if (flag("finished")) return 0;
        if (!flag("frozen")) freeze();
        List<String> ids = jdbc.queryForList(
                "select youtube_id from media_cast_backfill_target order by youtube_id", String.class);
        List<Artist> artists = artistRepository.findAll();
        int filled = 0;
        for (int offset = 0; offset < ids.size(); offset += BATCH) {
            List<String> batch = ids.subList(offset, Math.min(offset + BATCH, ids.size()));
            filled += fillBatch(batch, artists);
        }
        if (filled > 0) catalogCache.evictAfterCommit();
        jdbc.update("update media_cast_backfill_state set finished = true where id = 1");
        log.info("이미 올라온 영상 중 빈 출연 {}건을 멤버에 연결했습니다.", filled);
        return filled;
    }

    private void freeze() {
        jdbc.update("""
                insert ignore into media_cast_backfill_target (youtube_id)
                select youtube_id from media m
                where m.admin_classified = false
                  and m.youtube_id is not null
                  and m.youtube_id <> ''
                  and not exists (select 1 from media_artist a where a.media_id = m.id)
                """);
        jdbc.update("update media_cast_backfill_state set frozen = true where id = 1");
    }

    private int fillBatch(List<String> ids, List<Artist> artists) {
        List<Media> preview = mediaRepository.findCastBackfillRows(ids);
        Map<String, String> live = liveDescriptions(preview);
        Integer saved = transactions.execute(status -> {
            int changed = 0;
            for (Media media : mediaRepository.findCastBackfillRows(ids)) {
                if (!openCast(media)) continue;
                Set<Artist> matched = MediaStoredCast.assign(
                        media.getMediaTitle(), description(media, live), media.getChannelId(),
                        media.getTab(), media.getSubsection(), officialChannelId, artists);
                if (matched.isEmpty()) continue;
                Set<Artist> current = media.getArtists();
                if (current == null) {
                    media.setArtists(new LinkedHashSet<>(matched));
                } else {
                    current.addAll(matched);
                }
                changed++;
            }
            return changed;
        });
        return saved == null ? 0 : saved;
    }

    private Map<String, String> liveDescriptions(List<Media> rows) {
        List<String> missing = new ArrayList<>();
        for (Media media : rows) {
            if (!openCast(media) || !storedDescription(media).isBlank()) continue;
            if (media.getYoutubeId() != null && !media.getYoutubeId().isBlank()) missing.add(media.getYoutubeId());
        }
        if (missing.isEmpty() || youtube == null || !youtube.hasApiKey()) return Map.of();
        Map<String, String> live = new LinkedHashMap<>();
        for (YoutubeDataApiClient.ChannelVideo video : youtube.fetchChannelVideos(missing)) {
            if (video == null || video.id() == null) continue;
            live.put(video.id().toLowerCase(Locale.ROOT), video.description() == null ? "" : video.description());
        }
        return live;
    }

    private static boolean openCast(Media media) {
        return media != null && !media.isAdminClassified()
                && (media.getArtists() == null || media.getArtists().isEmpty());
    }

    private static String description(Media media, Map<String, String> live) {
        String stored = storedDescription(media);
        if (!stored.isBlank()) return stored;
        if (media.getYoutubeId() == null) return "";
        return live.getOrDefault(media.getYoutubeId().toLowerCase(Locale.ROOT), "");
    }

    private static String storedDescription(Media media) {
        String raw = media.getDescription();
        if (raw == null) return "";
        return raw.startsWith(ADMIN_MARK) ? raw.substring(ADMIN_MARK.length()) : raw;
    }

    private boolean flag(String column) {
        Object value = jdbc.queryForObject(
                "select " + column + " from media_cast_backfill_state where id = 1", Object.class);
        if (value instanceof Boolean flag) return flag;
        if (value instanceof Number number) return number.intValue() != 0;
        return false;
    }
}
