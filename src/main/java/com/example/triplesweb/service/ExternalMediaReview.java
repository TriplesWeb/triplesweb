package com.example.triplesweb.service;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelVideo;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaHashtags;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Service
@RequiredArgsConstructor
@Slf4j
@ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "true")
public class ExternalMediaReview {
    private static final int BATCH_SIZE = 50;
    private static final Duration UNAVAILABLE_RETRY = Duration.ofHours(6);
    private static final String EXTERNAL = MediaTab.EXTERNAL.getKey();
    private static final String SHORTS = MediaTab.SHORTS.getKey();

    private final JdbcTemplate jdbc;
    private final MediaRepository media;
    private final ArtistRepository artists;
    private final YoutubeDataApiClient youtube;
    private final PlatformTransactionManager transactionManager;
    private final MediaCatalogCache catalogCache;
    private final MediaShortsPolicy shortsPolicy;

    private record Candidate(long id, String youtubeId, String target, String tab, String title, String description,
                             String channelId) {}
    private static final class ReviewCounts {
        private int checked;
        private int kept;
        private int deleted;
        private int deferred;
    }

    @Scheduled(initialDelay = 10_000, fixedDelay = 60_000, scheduler = "mediaReviewScheduler")
    public void reviewBatch() {
        Instant now = Instant.now();
        var candidates = jdbc.query("""
                SELECT q.media_id, m.youtube_id, q.target_tab, m.tab, m.media_title, m.description, m.channel_id
                FROM media_external_review q LEFT JOIN media m ON m.id = q.media_id
                WHERE q.retry_at <= ? ORDER BY q.retry_at, q.media_id LIMIT ?
                """, (rs, n) -> new Candidate(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getString(6), rs.getString(7)),
                Timestamp.from(now), BATCH_SIZE);
        if (candidates.isEmpty()) return;

        Set<String> memberTags = MediaHashtags.externalMemberTags(artists.findAll());
        var idsToCheck = candidates.stream().filter(row -> row.target().equals(row.tab()))
                .filter(row -> !keepWithoutLookup(row.target(), row.title(), row.description(), row.channelId(), memberTags))
                .map(Candidate::youtubeId).toList();
        Map<String, ChannelVideo> originals = new HashMap<>();
        if (!idsToCheck.isEmpty()) {
            for (var video : youtube.fetchChannelVideos(idsToCheck)) {
                if (video != null && video.title() != null && !video.title().isBlank() && video.description() != null) {
                    originals.put(video.id(), video);
                }
            }
        }
        var shortsToCheck = candidates.stream().filter(row -> SHORTS.equals(row.target()) && SHORTS.equals(row.tab()))
                .map(row -> originals.get(row.youtubeId())).filter(Objects::nonNull).toList();
        var shortsDecisions = shortsPolicy.evaluate(shortsToCheck, Set.of(), memberTags, null);

        Map<String, ReviewCounts> totals = new HashMap<>();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (Candidate candidate : candidates) {
                ReviewCounts counts = totals.computeIfAbsent(candidate.target(), ignored -> new ReviewCounts());
                counts.checked++;
                var row = media.findReviewRowForUpdate(candidate.id()).orElse(null);
                if (row == null || !candidate.target().equals(row.getTab())) {
                    finish(candidate.id());
                    continue;
                }
                Boolean keep = keep(row, candidate, originals.get(row.getYoutubeId()),
                        shortsDecisions.get(row.getYoutubeId()), memberTags);
                if (keep == null) {
                    jdbc.update("UPDATE media_external_review SET retry_at = ? WHERE media_id = ?",
                            Timestamp.from(now.plus(UNAVAILABLE_RETRY)), candidate.id());
                    counts.deferred++;
                    continue;
                } else if (keep) {
                    counts.kept++;
                } else {
                    media.delete(row);
                    counts.deleted++;
                }
                finish(candidate.id());
            }
            if (totals.values().stream().anyMatch(counts -> counts.deleted > 0)) catalogCache.evictAfterCommit();
        });
        totals.forEach((tab, counts) -> log.info("미디어 {} 탭 확인 {}건, 유지 {}건, 삭제 {}건, 재확인 {}건",
                tab, counts.checked, counts.kept, counts.deleted, counts.deferred));
    }

    private boolean keepWithoutLookup(String tab, String title, String description, String channelId, Set<String> tags) {
        return SHORTS.equals(tab) ? shortsPolicy.officialChannel(channelId)
                : MediaHashtags.qualifiesExternal(title, description, tags);
    }

    private Boolean keep(Media row, Candidate candidate, ChannelVideo original, MediaShortsPolicy.Decision shortsDecision,
                         Set<String> tags) {
        if (keepWithoutLookup(row.getTab(), row.getMediaTitle(), row.getDescription(), row.getChannelId(), tags)) return true;
        if (original == null || !Objects.equals(row.getMediaTitle(), candidate.title())
                || !Objects.equals(row.getDescription(), candidate.description())
                || !Objects.equals(row.getChannelId(), candidate.channelId())) return null;
        if (EXTERNAL.equals(row.getTab())) return MediaHashtags.qualifiesExternal(row.getMediaTitle(), original.description(), tags);
        if (shortsDecision == null || shortsDecision.needsRetry()) return null;
        return shortsDecision == MediaShortsPolicy.Decision.ACCEPTED;
    }

    private void finish(long id) {
        jdbc.update("DELETE FROM media_external_review WHERE media_id = ?", id);
    }
}
