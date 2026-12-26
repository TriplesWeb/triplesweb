package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.service.MediaNavService;
import com.example.triplesweb.util.MediaOrdering;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 공식 미디어 목록과 통합 검색이 같은 탭·속탭 이름과 색을 쓰도록 공통 계산을 맡는다.
 * DTO 표시 필드만 다루며 엔티티나 DB를 바꾸지 않는다.
 */
public final class MediaNavLabels {

    private MediaNavLabels() {}

    public record Resolved(
            String displayTab,
            String tabLabel,
            String tabColor,
            String subsectionLabel,
            String subsectionColor,
            String appliedSubsection
    ) {}

    public static void apply(List<MediaDto> videos, List<MediaNavService.TabDef> defs) {
        for (MediaDto video : videos) {
            Resolved resolved = resolve(video, defs);
            if (resolved.displayTab() != null) video.setDisplayTab(resolved.displayTab());
            video.setTabColor(resolved.tabColor());
            video.setSubsectionColor(resolved.subsectionColor());
            video.setDisplaySubsection(resolved.subsectionLabel());
            video.setAppliedSubsection(resolved.appliedSubsection());
        }
    }

    public static Resolved resolve(MediaDto video, List<MediaNavService.TabDef> defs) {
        MediaNavService.TabDef def = findDef(video.getTab(), defs);
        boolean builtin = false;
        for (MediaTab candidate : MediaTab.values()) {
            if (candidate.getKey().equals(video.getTab())) builtin = true;
        }
        String displayTab = null;
        if (!builtin) {
            displayTab = def == null ? "미분류" : def.label();
        } else if (def != null) {
            String original = defaultLabel(video.getTab());
            if (original != null && !original.equals(def.label())) displayTab = def.label();
        }
        String tabLabel = displayTab != null && !displayTab.isBlank()
                ? displayTab
                : (video.getDisplayTab() != null && !video.getDisplayTab().isBlank()
                ? video.getDisplayTab()
                : MediaTab.from(video.getTab() == null ? "mv" : video.getTab()).getKor());
        String tabColor = def == null ? null : def.color();

        List<String> chosen = chosenSubKeys(video, defs);
        if (!chosen.isEmpty() && def != null) {
            List<String> labels = new ArrayList<>();
            String subColor = null;
            for (String key : chosen) {
                for (MediaNavService.SubDef sub : def.subsections()) {
                    if (!sub.key().equals(key)) continue;
                    labels.add(sub.label());
                    if (subColor == null) subColor = sub.color();
                }
            }
            return new Resolved(displayTab, tabLabel, tabColor, String.join(" · ", labels),
                    subColor, String.join(",", chosen));
        }

        String key = resolvedSubKey(video, defs);
        String navLabel = null;
        String subColor = null;
        if (def != null && key != null && !key.isBlank()) {
            for (MediaNavService.SubDef sub : def.subsections()) {
                if (sub.key().equals(key)) {
                    navLabel = sub.label();
                    subColor = sub.color();
                }
            }
        }
        return new Resolved(displayTab, tabLabel, tabColor, navLabel == null ? "" : navLabel, subColor, key);
    }

    /** 관리자가 쉼표로 저장한 속탭 중 이 탭에 아직 있는 키. 없거나 전체면 빈 목록이다. */
    public static List<String> chosenSubKeys(MediaDto video, List<MediaNavService.TabDef> defs) {
        String stored = video.getSubsection();
        if (stored == null || stored.isBlank()) return List.of();
        MediaNavService.TabDef def = findDef(video.getTab(), defs);
        if (def == null) return List.of();
        List<String> keys = new ArrayList<>();
        for (String piece : stored.split(",")) {
            String key = piece.trim();
            if (key.isEmpty()) continue;
            for (MediaNavService.SubDef sub : def.subsections()) {
                if (sub.key().equals(key) && !keys.contains(key)) keys.add(key);
            }
        }
        return keys;
    }

    public static boolean matchesActiveSub(MediaDto video, Set<String> activeSubs, List<MediaNavService.TabDef> defs) {
        if (explicitlyWhole(video)) return false;
        List<String> chosen = chosenSubKeys(video, defs);
        if (!chosen.isEmpty()) {
            for (String key : chosen) {
                if (activeSubs.contains(key)) return true;
            }
            return false;
        }
        return activeSubs.contains(resolvedSubKey(video, defs));
    }

    /** 기준에 맞는 속탭이 있으면 그 키. 없으면 기타 속탭. 전체를 저장한 영상은 비운다. */
    public static String resolvedSubKey(MediaDto video, List<MediaNavService.TabDef> defs) {
        if (explicitlyWhole(video)) return "";
        MediaNavService.TabDef def = findDef(video.getTab(), defs);
        if (def == null || def.subsections().isEmpty()) return "";
        String key = subsectionKey(video);
        if (key != null && !key.isBlank()) {
            for (MediaNavService.SubDef sub : def.subsections()) {
                if (sub.key().equals(key)) return sub.key();
            }
        }
        String misc = miscSubKey(def);
        return misc == null ? "" : misc;
    }

    private static MediaNavService.TabDef findDef(String tab, List<MediaNavService.TabDef> defs) {
        if (defs == null || tab == null) return null;
        MediaNavService.TabDef def = null;
        for (MediaNavService.TabDef candidate : defs) {
            if (candidate.key().equals(tab)) def = candidate;
        }
        return def;
    }

    private static String defaultLabel(String key) {
        for (MediaNavService.TabDef def : MediaNavService.defaults()) {
            if (def.key().equals(key)) return def.label();
        }
        return null;
    }

    private static String miscSubKey(MediaNavService.TabDef def) {
        String labeled = null;
        for (MediaNavService.SubDef sub : def.subsections()) {
            if ("other".equals(sub.key())) return sub.key();
            if (labeled == null && sub.label() != null && "기타".equals(sub.label().trim())) labeled = sub.key();
        }
        return labeled;
    }

    private static boolean explicitlyWhole(MediaDto video) {
        String stored = video.getSubsection();
        return stored != null && stored.isEmpty();
    }

    private static String subsectionKey(MediaDto video) {
        String stored = video.getSubsection();
        if (stored != null && stored.isEmpty()) return "";
        if (stored != null && !stored.isBlank() && !"all".equalsIgnoreCase(stored)) return stored.trim();
        String key = MediaSubsection.automaticKey(
                video.getTab(), video.getTitle(), video.getChannelId(),
                MediaOrdering.parseDate(video.getPublishedOn()));
        return key == null ? "" : key;
    }
}
