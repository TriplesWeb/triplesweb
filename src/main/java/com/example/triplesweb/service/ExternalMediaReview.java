package com.example.triplesweb.service;

import com.example.triplesweb.infra.YoutubeDataApiClient;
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

    private final JdbcTemplate jdbc;
    private final MediaRepository media;
    private final ArtistRepository artists;
    private final YoutubeDataApiClient youtube;
    private final PlatformTransactionManager transactionManager;
    private final MediaCatalogCache catalogCache;

    private record Candidate(long id, String youtubeId, String tab, String title, String description) {}
    private record ReviewCounts(int kept, int deleted, int deferred) {}

    @Scheduled(initialDelay = 10_000, fixedDelay = 60_000, scheduler = "mediaReviewScheduler")
    public void reviewBatch() {
        Instant now = Instant.now();
        var candidates = jdbc.query("""
                SELECT q.media_id, m.youtube_id, m.tab, m.media_title, m.description
                FROM media_external_review q LEFT JOIN media m ON m.id = q.media_id
                WHERE q.retry_at <= ? ORDER BY q.retry_at, q.media_id LIMIT ?
                """, (rs, n) -> new Candidate(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)),
                Timestamp.from(now), BATCH_SIZE);
        if (candidates.isEmpty()) return;

        Set<String> memberTags = MediaHashtags.externalMemberTags(artists.findAll());
        var idsToCheck = candidates.stream().filter(row -> EXTERNAL.equals(row.tab()))
                .filter(row -> !MediaHashtags.qualifiesExternal(row.title(), row.description(), memberTags))
                .map(Candidate::youtubeId).toList();
        Map<String, String> descriptions = new HashMap<>();
        if (!idsToCheck.isEmpty()) {
            for (var video : youtube.fetchChannelVideos(idsToCheck)) {
                if (video != null && video.title() != null && !video.title().isBlank() && video.description() != null) {
                    descriptions.put(video.id(), video.description());
                }
            }
        }

        ReviewCounts counts = new TransactionTemplate(transactionManager).execute(status -> {
            int kept = 0;
            int deleted = 0;
            int deferred = 0;
            for (Candidate candidate : candidates) {
                var row = media.findReviewRowForUpdate(candidate.id()).orElse(null);
                if (row == null || !EXTERNAL.equals(row.getTab())) {
                    finish(candidate.id());
                    continue;
                }
                if (MediaHashtags.qualifiesExternal(row.getMediaTitle(), row.getDescription(), memberTags)) {
                    kept++;
                } else if (!Objects.equals(row.getMediaTitle(), candidate.title())
                        || !Objects.equals(row.getDescription(), candidate.description())
                        || !descriptions.containsKey(row.getYoutubeId())) {
                    jdbc.update("UPDATE media_external_review SET retry_at = ? WHERE media_id = ?",
                            Timestamp.from(now.plus(UNAVAILABLE_RETRY)), candidate.id());
                    deferred++;
                    continue;
                } else if (MediaHashtags.qualifiesExternal(row.getMediaTitle(), descriptions.get(row.getYoutubeId()), memberTags)) {
                    kept++;
                } else {
                    media.delete(row);
                    deleted++;
                }
                finish(candidate.id());
            }
            if (deleted > 0) catalogCache.evictAfterCommit();
            return new ReviewCounts(kept, deleted, deferred);
        });
        log.info("외부 미디어 확인 {}건, 유지 {}건, 삭제 {}건, 재확인 {}건",
                candidates.size(), counts.kept(), counts.deleted(), counts.deferred());
    }

    private void finish(long id) {
        jdbc.update("DELETE FROM media_external_review WHERE media_id = ?", id);
    }
}
