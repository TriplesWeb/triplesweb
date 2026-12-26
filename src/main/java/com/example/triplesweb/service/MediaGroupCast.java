package com.example.triplesweb.service;

import com.example.triplesweb.dto.ChemistryDto;
import com.example.triplesweb.dto.ChemistryGroupDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.entity.UnitMember;
import com.example.triplesweb.media.MediaCastDetector;
import com.example.triplesweb.repository.UnitRepository;
import com.example.triplesweb.util.MediaOrdering;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 출연 판별기가 읽는 케미·유닛 명단을 캐시한다.
 */
@Service
@RequiredArgsConstructor
public class MediaGroupCast {
    private static final long CACHE_MS = 300_000L;

    private final ChemistryService chemistryService;
    private final ChemistryGroupService chemistryGroupService;
    private final UnitRepository unitRepository;

    private volatile List<MediaCastDetector.Group> cached = List.of();
    private volatile long cachedAt;
    private final AtomicLong revision = new AtomicLong();

    public void invalidate() {
        cachedAt = 0L;
        revision.incrementAndGet();
    }

    public long revision() {
        return revision.get();
    }

    public void invalidateAfterCommit() {
        invalidate();
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                invalidate();
            }
        });
    }

    public MediaCastDetector detector(List<Artist> roster) {
        return new MediaCastDetector(roster, groups());
    }

    private List<MediaCastDetector.Group> groups() {
        if (System.currentTimeMillis() - cachedAt < CACHE_MS) return cached;
        synchronized (this) {
            if (System.currentTimeMillis() - cachedAt < CACHE_MS) return cached;
            cached = load();
            cachedAt = System.currentTimeMillis();
            return cached;
        }
    }

    private List<MediaCastDetector.Group> load() {
        List<MediaCastDetector.Group> groups = new ArrayList<>();
        for (ChemistryDto chemistry : chemistryService.findAll()) {
            List<String> members = pairNames(chemistry.getMemberA(), chemistry.getMemberB());
            groups.add(new MediaCastDetector.Group(chemistry.getLabel(),
                    aliases(chemistry.getLabel(), chemistry.getLabelEn()), members, false, null));
        }
        for (ChemistryGroupDto group : chemistryGroupService.findAll()) {
            List<String> members = group.getMembers() == null ? List.of() : group.getMembers();
            groups.add(new MediaCastDetector.Group(group.getLabel(), aliases(group.getLabel(), group.getLabelEn()),
                    members, false, null));
        }
        for (Unit unit : unitRepository.findAllForUnitPage()) {
            List<String> members = new ArrayList<>();
            if (unit.getUnitMembers() != null) {
                for (UnitMember member : unit.getUnitMembers()) {
                    Artist artist = member.getArtist();
                    if (artist != null && artist.getName() != null && !artist.getName().isBlank()) {
                        members.add(artist.getName().trim());
                    }
                }
            }
            groups.add(new MediaCastDetector.Group(unit.getUnitName(), aliases(unit.getUnitName(), unit.getSmallName()),
                    members, true, MediaOrdering.parseDate(unit.getFormationDate())));
        }
        return List.copyOf(groups);
    }

    private static List<String> aliases(String... values) {
        return Arrays.stream(values).filter(Objects::nonNull).distinct().toList();
    }

    private static List<String> pairNames(String first, String second) {
        List<String> members = new ArrayList<>(2);
        if (first != null && !first.isBlank()) members.add(first.trim());
        if (second != null && !second.isBlank()) members.add(second.trim());
        return List.copyOf(members);
    }
}
