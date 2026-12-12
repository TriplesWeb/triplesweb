package com.example.triplesweb.service;

import com.example.triplesweb.entity.MediaRemoval;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelAudience;
import com.example.triplesweb.infra.YoutubeDataApiClient.ChannelVideo;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaHashtags;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.media.LocalMediaCatalog;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.entity.MediaFancamChannel;
import com.example.triplesweb.repository.MediaFancamChannelRepository;
import com.example.triplesweb.repository.MediaRepository;
import com.example.triplesweb.repository.MediaRemovalRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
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
    private static final String SHORTS = MediaTab.SHORTS.getKey();

    private final JdbcTemplate jdbc;
    private final MediaRepository media;
    private final ArtistRepository artists;
    private final YoutubeDataApiClient youtube;
    private final PlatformTransactionManager transactionManager;
    private final MediaCatalogCache catalogCache;
    private final MediaShortsPolicy shortsPolicy;
    private final LocalMediaCatalog localCatalog;
    private final MediaRemovalRepository removals;
    private final MediaFancamChannelRepository fancamChannels;

    @Value("${media.sync.external-handles:1theKOriginals,SBSKPOP,SBSKPOP_ZOOM,MBCkpop,KBSKpop,Mnet,MnetM2,ALLTHEKPOP,thekpop}")
    private String externalHandles;

    private record Candidate(long id, String youtubeId, String tab, String title, String description,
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
                SELECT q.media_id, m.youtube_id, m.tab, m.media_title, m.description, m.channel_id
                FROM media_external_review q LEFT JOIN media m ON m.id = q.media_id
                WHERE q.retry_at <= ? ORDER BY q.retry_at, q.media_id LIMIT ?
                """, (rs, n) -> new Candidate(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), rs.getString(6)),
                Timestamp.from(now), BATCH_SIZE);
        if (candidates.isEmpty()) return;

        Set<String> memberTags = MediaHashtags.externalMemberTags(artists.findAll());
        var idsToCheck = candidates.stream().filter(row -> row.youtubeId() != null)
                .map(Candidate::youtubeId).toList();
        Map<String, ChannelVideo> originals = new HashMap<>();
        if (!idsToCheck.isEmpty()) {
            for (var video : youtube.fetchChannelVideos(idsToCheck)) {
                if (video != null) originals.put(video.id(), video);
            }
        }
        List<String> channels = candidates.stream()
                .map(row -> uploader(row, originals.get(row.youtubeId())))
                .filter(channel -> channel != null && !channel.isBlank()).distinct().toList();
        Map<String, ChannelAudience> audiences = channels.isEmpty() ? Map.of() : youtube.fetchChannelAudiences(channels);
        Set<String> allowed = allowedChannelIds();
        Set<String> fancam = rememberFancamChannels(originals.values());
        var shortsToCheck = candidates.stream().filter(row -> SHORTS.equals(row.tab()))
                .map(row -> originals.get(row.youtubeId())).filter(Objects::nonNull).toList();
        var shortsDecisions = shortsPolicy.evaluate(shortsToCheck, Set.of(), memberTags, audiences, allowed, fancam);

        Map<String, ReviewCounts> totals = new HashMap<>();
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            for (Candidate candidate : candidates) {
                var row = media.findReviewRowForUpdate(candidate.id()).orElse(null);
                if (row == null || row.isAdminClassified()) {
                    finish(candidate.id());
                    continue;
                }
                ReviewCounts counts = totals.computeIfAbsent(row.getTab(), ignored -> new ReviewCounts());
                counts.checked++;
                if (!Objects.equals(row.getTab(), candidate.tab()) || !Objects.equals(row.getYoutubeId(), candidate.youtubeId())
                        || !Objects.equals(row.getMediaTitle(), candidate.title())
                        || !Objects.equals(row.getDescription(), candidate.description())
                        || !Objects.equals(row.getChannelId(), candidate.channelId())) {
                    counts.deferred++;
                    continue;
                }
                var original = originals.get(candidate.youtubeId());
                String channel = uploader(candidate, original);
                var audience = channel == null ? null : audiences.get(channel);
                Boolean keep = keep(candidate, original, audience, shortsDecisions.get(candidate.youtubeId()),
                        memberTags, allowed, fancam);
                if (keep == null) {
                    jdbc.update("UPDATE media_external_review SET retry_at = ? WHERE media_id = ?",
                            Timestamp.from(now.plus(UNAVAILABLE_RETRY)), candidate.id());
                    counts.deferred++;
                    continue;
                } else if (keep) {
                    counts.kept++;
                } else {
                    if (localCatalog.findOne(row.getYoutubeId()).isPresent()) {
                        removals.save(new MediaRemoval(row.getYoutubeId().toLowerCase(Locale.ROOT)));
                    }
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

    private static String uploader(Candidate row, ChannelVideo original) {
        if (original != null && original.channelId() != null && !original.channelId().isBlank()) return original.channelId();
        return row.channelId();
    }

    private Boolean keep(Candidate row, ChannelVideo original, ChannelAudience audience,
                         MediaShortsPolicy.Decision shortsDecision, Set<String> tags,
                         Set<String> allowed, Set<String> fancam) {
        var decision = MediaShortsPolicy.audienceDecision(audience);
        if (decision.needsRetry()) return null;
        if (decision == MediaShortsPolicy.Decision.LOW_SUBSCRIBERS) return false;
        if (shortsPolicy.officialChannel(uploader(row, original))) return true;
        if (SHORTS.equals(row.tab())) {
            if (shortsDecision == null || shortsDecision.needsRetry()) return null;
            return shortsDecision == MediaShortsPolicy.Decision.ACCEPTED;
        }
        if (original == null || original.description() == null) return null;
        var content = shortsPolicy.admit(original, false, Set.of(), tags, allowed, fancam);
        if (content.needsRetry()) return null;
        return content == MediaShortsPolicy.Decision.ACCEPTED;
    }

    private Set<String> allowedChannelIds() {
        LinkedHashSet<String> ids = new LinkedHashSet<>();
        if (externalHandles == null || externalHandles.isBlank()) return ids;
        for (String source : externalHandles.split(",")) {
            String handle = source.trim();
            if (handle.isEmpty()) continue;
            String id = youtube.resolveChannelId(handle);
            if (id != null && !id.isBlank()) ids.add(id.trim());
        }
        return ids;
    }

    private Set<String> rememberFancamChannels(Collection<ChannelVideo> videos) {
        Set<String> blocked = new LinkedHashSet<>();
        for (MediaFancamChannel known : fancamChannels.findAll()) {
            if (known.getChannelId() != null) blocked.add(known.getChannelId());
        }
        List<MediaFancamChannel> fresh = new ArrayList<>();
        if (videos != null) {
            for (ChannelVideo video : videos) {
                if (video == null || video.channelId() == null || video.channelId().isBlank()
                        || shortsPolicy.officialChannel(video.channelId())) continue;
                if (!MediaShortsPolicy.fancamUpload(video.title(), video.description())) continue;
                if (blocked.add(video.channelId())) fresh.add(new MediaFancamChannel(video.channelId()));
            }
        }
        if (!fresh.isEmpty()) fancamChannels.saveAll(fresh);
        return blocked;
    }

    private void finish(long id) {
        jdbc.update("DELETE FROM media_external_review WHERE media_id = ?", id);
    }
}
