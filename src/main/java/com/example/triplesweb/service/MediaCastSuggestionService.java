package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaCastDetector;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRepository;
import com.example.triplesweb.util.MediaOrdering;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.transaction.TransactionException;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/** 관리자가 검토하는 제안이다. 목록을 열거나 동기화할 때 저장하지 않는다. */
@Slf4j
@Service
@RequiredArgsConstructor
public class MediaCastSuggestionService {
    private final MediaRepository media;
    private final ArtistRepository artists;
    private final MediaGroupCast groupCast;
    private final MediaShortsPolicy shortsPolicy;
    private final PlatformTransactionManager transactionManager;
    private final NamedParameterJdbcTemplate jdbc;
    private final MediaCatalogCache cache;
    private final YoutubeDataApiClient youtube;
    private final MediaYoutubeCastService youtubeCast;

    public record Suggestion(List<String> names, List<String> reasons, String confidence) {}
    public record Selection(String youtubeId, List<String> names, List<String> before) {}
    public record Result(String youtubeId, boolean applied, String reason) {}
    private record Snapshot(String revision, long groupRevision, Map<String, Suggestion> suggestions) {}
    private Snapshot snapshot;

    @Transactional(readOnly = true)
    public synchronized Map<String, Suggestion> suggestions(String revision, Set<String> eligible) {
        long groupRevision = groupCast.revision();
        if (snapshot != null && Objects.equals(revision, snapshot.revision())
                && groupRevision == snapshot.groupRevision()) return snapshot.suggestions();
        var detector = groupCast.detector(artists.findAll());
        Map<String, Suggestion> result = media.findYoutubeCastCandidates().stream()
                .filter(row -> eligible.contains(row.getYoutubeId()))
                .collect(Collectors.toUnmodifiableMap(MediaRepository.YoutubeCastCandidate::getYoutubeId,
                        row -> detect(detector, row.getChannelId(), row.getPublishedOn(),
                                row.getMediaTitle(), row.getDescription(), "shorts".equals(row.getTab()))));
        snapshot = new Snapshot(revision, groupRevision, result);
        return result;
    }

    public Map<String, Suggestion> lookup(List<String> ids) {
        if (ids.isEmpty()) return Map.of();
        List<Media> candidates = media.findEmptyCastByIds(ids);
        if (candidates.isEmpty()) return Map.of();
        Map<String, String> snippets = youtube.castSnippets(candidates.stream().map(Media::getYoutubeId).toList());
        if (snippets.isEmpty()) return Map.of();
        var detector = groupCast.detector(artists.findAll());
        Map<String, Suggestion> found = new LinkedHashMap<>();
        for (Media row : candidates) {
            String extra = snippets.get(row.getYoutubeId());
            if (extra == null) continue;
            Suggestion inferred = detect(detector, row.getChannelId(), row.getPublishedOn(),
                    row.getMediaTitle(), extra, "shorts".equals(row.getTab()));
            if (!inferred.names().isEmpty()) found.put(row.getYoutubeId(), inferred);
        }
        return found;
    }

    public boolean lookupAvailable() {
        return youtube.hasApiKey();
    }

    public Suggestion preview(String id, String title, String description, String date, String tab, String channelId, boolean editing) {
        Media existing = editing && id != null && id.matches("[A-Za-z0-9_-]{11}")
                ? media.findByYoutubeIdIn(List.of(id)).stream().findFirst().orElse(null) : null;
        String channel = existing == null ? channelId : existing.getChannelId();
        if (existing != null && (description == null || description.isBlank())) {
            description = youtubeCast.description(existing.getYoutubeId());
        }
        return detect(groupCast.detector(artists.findAll()), channel, MediaOrdering.parseDate(date),
                title, description, "shorts".equals(tab));
    }

    private Suggestion detect(MediaCastDetector detector, String channelId, java.time.LocalDate publishedOn,
                              String title, String description, boolean shorts) {
        boolean official = channelId == null || channelId.isBlank() || shortsPolicy.officialChannel(channelId);
        var evidence = detector.detect(title, description, channelId, official, shorts, publishedOn);
        return new Suggestion(evidence.names(), evidence.reasons(), evidence.confidence());
    }

    /** 영상별 커밋으로 앞서 완료된 교체를 유지한다. */
    public List<Result> apply(List<Selection> selections) {
        Map<String, Long> artistIds = artists.findAll().stream()
                .collect(Collectors.toMap(a -> MediaOrdering.memberKey(a.getName()), Artist::getArtistId,
                        (first, second) -> first));
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        transaction.setIsolationLevel(TransactionDefinition.ISOLATION_READ_COMMITTED);
        List<Result> results = new ArrayList<>(selections.size());
        boolean applied = false;
        try {
            for (Selection selection : selections) {
                try {
                    Result result = transaction.execute(status -> replaceCast(selection, artistIds));
                    results.add(result);
                    applied |= result.applied();
                } catch (DataAccessException | TransactionException ex) {
                    log.warn("영상 멤버 교체 실패 ({}): {}", selection.youtubeId(), ex.getClass().getSimpleName());
                    results.add(new Result(selection.youtubeId(), false, "저장 실패"));
                }
            }
            return results;
        } finally {
            if (applied) cache.evictAfterCommit();
        }
    }

    private Result replaceCast(Selection selection, Map<String, Long> artistIds) {
        String id = selection.youtubeId();
        Map<String, String> args = Map.of("id", id);
        List<Long> locked = jdbc.queryForList("select id from media where youtube_id = :id for update", args, Long.class);
        if (locked.isEmpty()) return new Result(id, false, "영상을 찾을 수 없음");
        if (!jdbc.queryForList("select youtube_id from media_removal where youtube_id = lower(:id)",
                args, String.class).isEmpty()) return new Result(id, false, "삭제된 영상");
        Map<String, Long> parent = Map.of("mediaId", locked.get(0));
        Set<String> current = normalized(jdbc.queryForList("""
                select a.name from media_artist ma join artist a on a.artist_id = ma.artist_id
                where ma.media_id = :mediaId
                """, parent, String.class));
        if (selection.before() == null || !current.equals(normalized(selection.before()))) {
            return new Result(id, false, "다른 곳에서 먼저 수정됨");
        }
        if (selection.names() != null && selection.names().size() > 24) {
            return new Result(id, false, "최대 24명까지 적용할 수 있음");
        }
        Set<String> valid = normalized(selection.names());
        valid.retainAll(artistIds.keySet());
        if (selection.names() == null || !selection.names().isEmpty() && valid.isEmpty()) {
            return new Result(id, false, "유효한 멤버 없음");
        }
        if (valid.equals(current)) return new Result(id, false, "변경 없음");
        jdbc.update("delete from media_artist where media_id = :mediaId", parent);
        jdbc.getJdbcTemplate().batchUpdate("insert into media_artist (media_id, artist_id) values (?, ?)",
                valid.stream().map(artistIds::get).toList(), 24, (statement, artistId) -> {
                    statement.setLong(1, locked.get(0));
                    statement.setLong(2, artistId);
                });
        return new Result(id, true, "");
    }

    private static Set<String> normalized(List<String> names) {
        if (names == null) return new LinkedHashSet<>();
        return names.stream().filter(Objects::nonNull).map(MediaOrdering::memberKey)
                .filter(key -> !key.isEmpty()).collect(Collectors.toCollection(LinkedHashSet::new));
    }
}
