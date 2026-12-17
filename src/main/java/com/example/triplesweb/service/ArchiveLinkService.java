package com.example.triplesweb.service;

import com.example.triplesweb.entity.Archive;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.repository.ArchiveRepository;
import com.example.triplesweb.util.ArchiveImages;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class ArchiveLinkService {
    private final ArchiveRepository repository;
    private final ObjectMapper objectMapper;

    public record Candidate(long id, String description, String postId, boolean linked, boolean canLink,
                            boolean requiresConfirmation) {}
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
        var evidence = ArchiveLinkEvidence.from(origin);
        Map<Long, Candidate> candidates = new LinkedHashMap<>();
        for (Archive target : related(id)) {
            candidates.put(target.getId(), candidate(target, evidence, true));
        }
        MediaType opposite = opposite(origin.getType());
        if (opposite != null && evidence.date() != null) {
            for (Archive target : repository.findByRegisteredOnAndFile_MediaTypeOrderByIdDesc(
                    origin.getRegisteredOn(), opposite)) {
                if (evidence.sameDateAndMembers(ArchiveLinkEvidence.from(target))) {
                    candidates.putIfAbsent(target.getId(), candidate(target, evidence, false));
                }
            }
        }
        return new Options(evidence.parent(), List.copyOf(candidates.values()));
    }

    @Transactional
    public void link(long id, long targetId, boolean confirmSameDayMember) {
        long lower = Math.min(id, targetId);
        long higher = Math.max(id, targetId);
        Archive first = repository.findByIdForUpdate(lower).orElseThrow(ArchiveLinkService::missing);
        Archive second = repository.findByIdForUpdate(higher).orElseThrow(ArchiveLinkService::missing);
        if (opposite(first.getType()) != second.getType()) {
            throw badRequest("사진 카드와 영상 카드만 서로 연결할 수 있습니다.");
        }
        var evidence = ArchiveLinkEvidence.from(first);
        var other = ArchiveLinkEvidence.from(second);
        boolean missingParent = evidence.eitherParentMissing(other);
        if (!missingParent && !evidence.parent().equals(other.parent())) {
            throw badRequest("부모 X 게시글이 서로 다릅니다.");
        }
        if (!evidence.sameDateAndMembers(other) || (missingParent && evidence.members().isEmpty())) {
            throw badRequest("저장된 날짜와 출연 멤버가 같은 카드만 연결할 수 있습니다.");
        }
        if (missingParent && !confirmSameDayMember) {
            throw badRequest("부모 X 링크가 없는 카드입니다. 날짜와 출연 멤버를 확인한 후 명시적으로 연결해 주세요.");
        }
        repository.insertMediaLink(lower, higher, missingParent ? "" : evidence.parent());
    }

    @Transactional
    public void unlink(long id, long targetId) {
        repository.deleteMediaLink(Math.min(id, targetId), Math.max(id, targetId));
    }

    private static Candidate candidate(Archive target, ArchiveLinkEvidence evidence, boolean linked) {
        var other = ArchiveLinkEvidence.from(target);
        boolean missingParent = evidence.eitherParentMissing(other);
        boolean requiresConfirmation = missingParent && !evidence.members().isEmpty() && evidence.sameDateAndMembers(other);
        boolean canLink = requiresConfirmation || (!missingParent && evidence.sameDateAndMembers(other)
                && evidence.parent().equals(other.parent()));
        return new Candidate(target.getId(), target.getDescription(), other.parent(), linked, canLink, requiresConfirmation);
    }

    private static ResponseStatusException badRequest(String message) {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, message);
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
