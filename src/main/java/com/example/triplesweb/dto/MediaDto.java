package com.example.triplesweb.dto;

import com.example.triplesweb.media.MediaShortsCategory;
import com.example.triplesweb.media.MediaSignalEra;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.util.MediaOrdering;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Getter @Setter @Builder @NoArgsConstructor @AllArgsConstructor
public class MediaDto {
    private Long id;
    @NotBlank private String tab;
    @NotBlank private String youtubeId;
    /** 유튜브 채널 ID. 외부 콘텐츠 속탭을 가릴 때 쓴다. */
    private String channelId;
    /** 관리자가 지정한 속탭 키. 비어 있으면 자동 분류. */
    private String subsection;
    /** 저장 시 비어 있으면 유튜브 메타데이터로 채운다. */
    @Size(max = 200) private String title;
    private Long views;
    private String viewCountFmt;
    private String duration;
    private String description;
    private String artistNames;
    /** 유튜브 공개일. yyyy-MM-dd */
    private String publishedOn;
    private transient java.time.LocalDate publishedDate;
    private transient boolean publishedDateReady;
    private transient Integer durationSeconds;
    private transient boolean durationReady;
    @Builder.Default private List<Map<String, Object>> memberBadges = new ArrayList<>();
    @Builder.Default private boolean addFirst = true;
    public boolean hasMembers() {
        return memberBadges != null && !memberBadges.isEmpty();
    }

    public String normalizedTab() { return MediaTab.from(tab == null ? "mv" : tab).getKey(); }

    /** 프로필 등 UI 표시용 탭 한글명 */
    public String getTabLabel() {
        return MediaTab.from(tab == null ? "mv" : tab).getKor();
    }

    public String getSignalEraLabel() {
        return MediaTab.SIGNAL.getKey().equals(tab) ? getSubsectionLabel() : "";
    }

    /** 카드와 재생창에서 상위 탭 이름 오른쪽에 붙는 속탭 이름. */
    public String getSubsectionLabel() {
        if (tab == null || tab.isBlank()) return "";
        if (MediaTab.SIGNAL.getKey().equals(tab)) {
            MediaSignalEra pinned = MediaSignalEra.fromKey(subsection);
            MediaSignalEra era = pinned != null ? pinned : MediaSignalEra.from(publishedOn, title);
            return era == null ? "" : era.getLabel();
        }
        if (MediaTab.SHORTS.getKey().equals(tab)) {
            MediaShortsCategory category = MediaShortsCategory.effective(title, channelId, subsection);
            return category == null ? "" : category.getLabel();
        }
        String key = MediaSubsection.effectiveKey(tab, title, channelId, subsection);
        if (key == null || key.isBlank()) return "";
        for (MediaSubsection.Choice choice : MediaSubsection.choices(tab)) {
            if (choice.key().equals(key)) return choice.label();
        }
        return "";
    }

    public boolean isLabeledSubsection() {
        return !getSubsectionLabel().isBlank();
    }

    /** 정렬에 쓰는 공개일. 같은 목록을 다시 정렬할 때 날짜를 또 파싱하지 않는다. */
    public java.time.LocalDate publishedDate() {
        if (!publishedDateReady) {
            publishedDate = MediaOrdering.parseDate(publishedOn);
            publishedDateReady = true;
        }
        return publishedDate;
    }

    /** 정렬에 쓰는 재생 길이(초). 모르는 값은 null. */
    public Integer durationSeconds() {
        if (!durationReady) {
            durationSeconds = MediaOrdering.durationSeconds(duration);
            durationReady = true;
        }
        return durationSeconds;
    }

    /** 화면 표시용 공개일. yyyy.MM.dd */
    public String getPublishedLabel() {
        if (publishedOn == null || publishedOn.isBlank()) return "";
        String value = publishedOn.trim();
        if (value.length() >= 10) return value.substring(0, 10).replace('-', '.');
        return value;
    }
}