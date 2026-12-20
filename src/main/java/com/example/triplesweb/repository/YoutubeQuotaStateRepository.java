package com.example.triplesweb.repository;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

@Repository
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class YoutubeQuotaStateRepository {
    public record Counts(long search, long videos, long channels, long playlistItems, long other,
                         long liveViews, int slices) {
        public static final Counts ZERO = new Counts(0, 0, 0, 0, 0, 0, 0);

        public Counts plus(Counts counts) {
            return new Counts(search + counts.search, videos + counts.videos, channels + counts.channels,
                    playlistItems + counts.playlistItems, other + counts.other,
                    liveViews + counts.liveViews, slices + counts.slices);
        }

        public Counts minus(Counts counts) {
            return plus(new Counts(-counts.search, -counts.videos, -counts.channels, -counts.playlistItems,
                    -counts.other, -counts.liveViews, -counts.slices));
        }

        public long units() {
            return search + videos + channels + playlistItems + other;
        }
    }

    public record Row(LocalDate day, Counts counts, Instant lastSlice, Instant pausedUntil, Instant updatedAt) {}

    private final JdbcTemplate jdbc;

    public YoutubeQuotaStateRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Row> loadSince(LocalDate cutoff) {
        return load("quota_day >= ?", cutoff);
    }

    public Row find(LocalDate day) {
        return load("quota_day = ?", day).stream().findFirst().orElse(null);
    }

    private List<Row> load(String condition, LocalDate day) {
        return jdbc.query("SELECT * FROM youtube_quota_state WHERE " + condition, (rs, index) ->
                new Row(rs.getObject("quota_day", LocalDate.class),
                        new Counts(rs.getLong("search_list_units"), rs.getLong("videos_list_units"),
                                rs.getLong("channels_list_units"), rs.getLong("playlist_items_list_units"),
                                rs.getLong("other_units"), rs.getLong("live_view_units"), rs.getInt("search_slices_done")),
                        instant(rs.getObject("last_slice_at", LocalDateTime.class)),
                        instant(rs.getObject("paused_until", LocalDateTime.class)),
                        instant(rs.getObject("updated_at", LocalDateTime.class))), day);
    }

    public void add(Row delta) {
        int rows = update(delta);
        if (rows != 0) return;
        try {
            insert(delta);
        } catch (DuplicateKeyException raced) {
            update(delta);
        }
    }

    private int update(Row delta) {
        Counts counts = delta.counts();
        LocalDateTime slot = utc(delta.lastSlice());
        LocalDateTime pause = utc(delta.pausedUntil());
        LocalDateTime now = utc(delta.updatedAt());
        return jdbc.update("""
                UPDATE youtube_quota_state SET
                    search_list_units = search_list_units + ?, videos_list_units = videos_list_units + ?,
                    channels_list_units = channels_list_units + ?, playlist_items_list_units = playlist_items_list_units + ?,
                    other_units = other_units + ?, live_view_units = live_view_units + ?,
                    search_slices_done = search_slices_done + ?,
                    last_slice_at = CASE WHEN last_slice_at IS NULL OR last_slice_at < ? THEN ? ELSE last_slice_at END,
                    paused_until = CASE WHEN paused_until IS NULL OR paused_until < ? THEN ? ELSE paused_until END,
                    updated_at = GREATEST(updated_at, ?)
                WHERE quota_day = ?
                """, counts.search(), counts.videos(), counts.channels(), counts.playlistItems(), counts.other(),
                counts.liveViews(), counts.slices(), slot, slot, pause, pause, now, delta.day());
    }

    public boolean claimSlice(LocalDate day, Instant slot, Instant now) {
        if (updateSlice(day, slot, now)) return true;
        try {
            insert(new Row(day, Counts.ZERO, slot, null, now));
            return true;
        } catch (DuplicateKeyException existing) {
            return updateSlice(day, slot, now);
        }
    }

    private boolean updateSlice(LocalDate day, Instant slot, Instant now) {
        return jdbc.update("""
                UPDATE youtube_quota_state SET last_slice_at = ?, updated_at = GREATEST(updated_at, ?)
                WHERE quota_day = ? AND (last_slice_at IS NULL OR last_slice_at < ?)
                """, utc(slot), utc(now), day, utc(slot)) != 0;
    }

    private void insert(Row row) {
        Counts counts = row.counts();
        jdbc.update("""
                INSERT INTO youtube_quota_state (quota_day, search_list_units, videos_list_units, channels_list_units,
                    playlist_items_list_units, other_units, live_view_units, search_slices_done,
                    last_slice_at, paused_until, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, row.day(), counts.search(), counts.videos(), counts.channels(), counts.playlistItems(),
                counts.other(), counts.liveViews(), counts.slices(), utc(row.lastSlice()), utc(row.pausedUntil()),
                utc(row.updatedAt()));
    }

    public void deleteBefore(LocalDate cutoff) {
        jdbc.update("DELETE FROM youtube_quota_state WHERE quota_day < ?", cutoff);
    }

    private static LocalDateTime utc(Instant instant) {
        return instant == null ? null : LocalDateTime.ofInstant(instant, ZoneOffset.UTC);
    }

    private static Instant instant(LocalDateTime utc) {
        return utc == null ? null : utc.toInstant(ZoneOffset.UTC);
    }
}
