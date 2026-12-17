package com.example.triplesweb.service;

import com.example.triplesweb.entity.Archive;
import com.example.triplesweb.util.XPostId;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

record ArchiveLinkEvidence(LocalDate date, Set<String> members, String parent) {
    static ArchiveLinkEvidence from(Archive archive) {
        return from(archive.getRegisteredOn(), archive.getArtistNames(), archive.getDescription());
    }

    static ArchiveLinkEvidence from(LocalDate date, String names, String description) {
        Set<String> members = names == null ? Set.of() : Arrays.stream(names.split(","))
                .map(String::strip).filter(name -> !name.isEmpty())
                .map(name -> name.toLowerCase(Locale.ROOT)).collect(Collectors.toSet());
        return new ArchiveLinkEvidence(date, members, XPostId.parentFromDescription(description));
    }

    boolean sameDateAndMembers(ArchiveLinkEvidence other) {
        return date != null && date.equals(other.date) && members.equals(other.members);
    }

    boolean eitherParentMissing(ArchiveLinkEvidence other) {
        return parent.isEmpty() || other.parent.isEmpty();
    }

    boolean retainsLinkTo(ArchiveLinkEvidence other, String storedPostId) {
        if (!sameDateAndMembers(other)) return false;
        // 빈 ID는 관리자가 날짜와 출연 멤버를 직접 확인한 연결이다.
        if (storedPostId.isEmpty()) {
            return !members.isEmpty() && (eitherParentMissing(other) || parent.equals(other.parent));
        }
        return storedPostId.equals(parent) && storedPostId.equals(other.parent);
    }
}
