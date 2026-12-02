package com.example.triplesweb.service;

import com.example.triplesweb.dto.ChemistryDto;
import com.example.triplesweb.dto.ChemistryGroupDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.entity.UnitMember;
import com.example.triplesweb.media.MediaGroupMentions;
import com.example.triplesweb.repository.UnitRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.List;

/**
 * 케미·유닛 이름을 구성 멤버로 바꿔 출연 표시에 보탠다. 저장된 출연 목록은 바꾸지 않는다.
 */
@Service
@RequiredArgsConstructor
public class MediaGroupCast {
    private static final long CACHE_MS = 300_000L;

    private final ChemistryService chemistryService;
    private final ChemistryGroupService chemistryGroupService;
    private final UnitRepository unitRepository;

    private volatile MediaGroupMentions.Prepared cached = MediaGroupMentions.Prepared.EMPTY;
    private volatile long cachedAt;

    public void invalidate() {
        cachedAt = 0L;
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

    public List<String> membersMentioned(String title, String description) {
        return MediaGroupMentions.membersIn(title, description, prepared());
    }

    private MediaGroupMentions.Prepared prepared() {
        long now = System.currentTimeMillis();
        if (now - cachedAt < CACHE_MS) return cached;
        synchronized (this) {
            if (System.currentTimeMillis() - cachedAt < CACHE_MS) return cached;
            MediaGroupMentions.Prepared loaded = MediaGroupMentions.prepare(load());
            cached = loaded;
            cachedAt = System.currentTimeMillis();
            return loaded;
        }
    }

    private List<MediaGroupMentions.Group> load() {
        List<MediaGroupMentions.Group> groups = new ArrayList<>();
        for (ChemistryDto chemistry : chemistryService.findAll()) {
            List<String> members = pairNames(chemistry.getMemberA(), chemistry.getMemberB());
            groups.add(new MediaGroupMentions.Group(chemistry.getLabel(), members));
            groups.add(new MediaGroupMentions.Group(chemistry.getLabelEn(), members));
        }
        for (ChemistryGroupDto group : chemistryGroupService.findAll()) {
            List<String> members = group.getMembers() == null ? List.of() : group.getMembers();
            groups.add(new MediaGroupMentions.Group(group.getLabel(), members));
            groups.add(new MediaGroupMentions.Group(group.getLabelEn(), members));
        }
        // 숨겨진 상위 유닛도 출연진 확장에 사용한다.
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
            groups.add(new MediaGroupMentions.Group(unit.getUnitName(), members));
            groups.add(new MediaGroupMentions.Group(unit.getSmallName(), members));
        }
        return List.copyOf(groups);
    }

    private static List<String> pairNames(String first, String second) {
        List<String> members = new ArrayList<>(2);
        if (first != null && !first.isBlank()) members.add(first.trim());
        if (second != null && !second.isBlank()) members.add(second.trim());
        return List.copyOf(members);
    }
}
