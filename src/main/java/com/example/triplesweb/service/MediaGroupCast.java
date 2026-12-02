package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Chemistry;
import com.example.triplesweb.entity.ChemistryGroup;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.entity.UnitMember;
import com.example.triplesweb.media.MediaGroupMentions;
import com.example.triplesweb.repository.ChemistryGroupRepository;
import com.example.triplesweb.repository.ChemistryRepository;
import com.example.triplesweb.repository.UnitRepository;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * 케미·유닛 이름을 구성 멤버로 바꿔 출연 표시에 보탠다. 저장된 출연 목록은 바꾸지 않는다.
 */
@Service
@RequiredArgsConstructor
public class MediaGroupCast {
    private static final long CACHE_MS = 60_000L;
    private static final TypeReference<List<String>> NAMES = new TypeReference<>() {};

    private final ChemistryRepository chemistries;
    private final ChemistryGroupRepository chemistryGroups;
    private final UnitRepository units;
    private final ObjectMapper objectMapper;

    private volatile MediaGroupMentions.Prepared cached = MediaGroupMentions.Prepared.EMPTY;
    private volatile long cachedAt;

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
        for (Chemistry chemistry : chemistries.findAllWithArtists()) {
            List<String> members = names(chemistry.getArtistA(), chemistry.getArtistB());
            groups.add(new MediaGroupMentions.Group(chemistry.getLabel(), members));
            groups.add(new MediaGroupMentions.Group(chemistry.getLabelEn(), members));
        }
        for (ChemistryGroup group : chemistryGroups.findAll()) {
            List<String> members = readNames(group.getMembersJson());
            groups.add(new MediaGroupMentions.Group(group.getLabel(), members));
            groups.add(new MediaGroupMentions.Group(group.getLabelEn(), members));
        }
        for (Unit unit : units.findAllForUnitPage()) {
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

    private static List<String> names(Artist first, Artist second) {
        List<String> members = new ArrayList<>();
        if (first != null && first.getName() != null && !first.getName().isBlank()) members.add(first.getName().trim());
        if (second != null && second.getName() != null && !second.getName().isBlank()) members.add(second.getName().trim());
        return List.copyOf(members);
    }

    private List<String> readNames(String json) {
        if (json == null || json.isBlank()) return List.of();
        try {
            List<String> names = objectMapper.readValue(json, NAMES);
            return names == null ? List.of() : names;
        } catch (com.fasterxml.jackson.core.JacksonException ignored) {
            return List.of();
        }
    }
}
