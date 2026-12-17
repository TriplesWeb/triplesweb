package com.example.triplesweb.service;

import com.example.triplesweb.entity.Archive;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.repository.ArchiveRepository;
import com.example.triplesweb.util.ArchiveImages;
import com.example.triplesweb.util.XPostId;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArchiveLinkService {
    private final ArchiveRepository repository;
    private final ObjectMapper objectMapper;

    public record Candidate(long id, String description, String postId, boolean linked, boolean canLink) {}
    public record Options(String parentPostId, List<Candidate> cards) {}

    public Map<Long, Integer> mediaCounts(List<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        var pairs = repository.findMediaLinks(ids);
        if (pairs.isEmpty()) return Map.of();
        var targetIds = pairs.stream().map(ArchiveRepository.MediaLink::getTargetId).distinct().toList();
        Map<Long, Integer> targetCounts = new HashMap<>();
        for (Archive target : repository.findAllById(targetIds)) {
            int count = target.getType() == MediaType.IMAGE
                    ? ArchiveImages.resolve(target, objectMapper).size() : 1;
            targetCounts.put(target.getId(), count);
        }
        Map<Long, Integer> counts = new HashMap<>();
        for (var pair : pairs) {
            counts.merge(pair.getOriginId(), targetCounts.getOrDefault(pair.getTargetId(), 0), Integer::sum);
        }
        return counts;
    }

    public List<Archive> related(long id) {
        List<Long> ids = repository.findMediaLinks(List.of(id)).stream()
                .map(ArchiveRepository.MediaLink::getTargetId).toList();
        if (ids.isEmpty()) return List.of();
        return repository.findWithUnitIdsByIdIn(ids).stream()
                .sorted(Comparator.comparing(Archive::getId)).toList();
    }

    public Options options(long id) {
        Archive origin = repository.findById(id).orElseThrow(ArchiveLinkService::missing);
        String parent = XPostId.parentFromDescription(origin.getDescription());
        Map<Long, Candidate> candidates = new LinkedHashMap<>();
        for (Archive target : related(id)) {
            candidates.put(target.getId(), candidate(target, parent, true));
        }
        MediaType opposite = opposite(origin.getType());
        Set<String> members = members(origin);
        if (opposite != null && origin.getRegisteredOn() != null && !members.isEmpty()) {
            for (Archive target : repository.findByRegisteredOnAndFile_MediaTypeOrderByIdDesc(
                    origin.getRegisteredOn(), opposite)) {
                if (members.equals(members(target))) {
                    candidates.putIfAbsent(target.getId(), candidate(target, parent, false));
                }
            }
        }
        return new Options(parent, List.copyOf(candidates.values()));
    }

    @Transactional
    public void link(long id, long targetId) {
        long lower = Math.min(id, targetId);
        long higher = Math.max(id, targetId);
        Archive first = repository.findByIdForUpdate(lower).orElseThrow(ArchiveLinkService::missing);
        Archive second = repository.findByIdForUpdate(higher).orElseThrow(ArchiveLinkService::missing);
        String parent = XPostId.parentFromDescription(first.getDescription());
        if (opposite(first.getType()) != second.getType() || parent.isEmpty()
                || !parent.equals(XPostId.parentFromDescription(second.getDescription()))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "부모 X 게시글이 같은 사진과 영상만 연결할 수 있습니다.");
        }
        repository.insertMediaLink(lower, higher, parent);
    }

    @Transactional
    public void unlink(long id, long targetId) {
        repository.deleteMediaLink(Math.min(id, targetId), Math.max(id, targetId));
    }

    private static Candidate candidate(Archive target, String parent, boolean linked) {
        String postId = XPostId.parentFromDescription(target.getDescription());
        return new Candidate(target.getId(), target.getDescription(), postId, linked,
                !parent.isEmpty() && parent.equals(postId));
    }

    private static Set<String> members(Archive archive) {
        String names = archive.getArtistNames();
        if (names == null) return Set.of();
        return Arrays.stream(names.split(",")).map(String::strip).filter(name -> !name.isEmpty())
                .map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
    }

    private static MediaType opposite(MediaType type) {
        return switch (type) {
            case IMAGE -> MediaType.VIDEO;
            case VIDEO -> MediaType.IMAGE;
            default -> null;
        };
    }

    private static ResponseStatusException missing() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "아카이브 카드를 찾을 수 없습니다.");
    }
}
