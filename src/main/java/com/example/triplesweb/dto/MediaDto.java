package com.example.triplesweb.dto;

import com.example.triplesweb.media.MediaShortsCategory;
import com.example.triplesweb.media.MediaProvider;
import com.example.triplesweb.media.MediaSignalEra;
import com.example.triplesweb.media.MediaSubsection;
import com.example.triplesweb.media.MediaTab;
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
    @Builder.Default private MediaProvider provider = MediaProvider.YOUTUBE;
    private String providerPostId;
    private String sourceUrl;
    /** 유튜브 채널 ID. 외부 콘텐츠 속탭을 가릴 때 쓴다. */
    private String channelId;
    /** 관리자가 지정한 속탭 키. 비어 있으면 자동 분류. */
    private String subsection;
    private boolean adminClassified;
    /** 저장 시 비어 있으면 유튜브 메타데이터로 채운다. */
    @Size(max = 200) private String title;
    private Long views;
    private String viewCountFmt;
    private String duration;
    private String description;
    private String artistNames;
    /** 유튜브 공개일. yyyy-MM-dd */
    private String publishedOn;
    @Builder.Default private List<Map<String, Object>> memberBadges = new ArrayList<>();
    @Builder.Default private boolean addFirst = true;
    /** 관리자가 이름을 바꿨거나 기본 탭이 아닐 때 카드에 보이는 탭 이름. */
    private String displayTab;
    private String tabColor;
    /** 관리자가 이름을 바꾼 속탭. 비어 있으면 기본 분류 이름을 쓴다. */
    private String displaySubsection;
    private String subsectionColor;
    /** 화면에 적용한 속탭 키. 저장값이 없으면 분류 규칙으로 정한다. */
    private String appliedSubsection;
    /** 목록 카드용 제목. 멤버 이름은 밑줄 없는 span 링크. */
    private String linkedTitle;
    /** 상세 제목. 멤버 이름은 a 링크. */
    private String linkedHeading;
    /** 상세 설명. 멤버 이름은 a 링크. */
    private String linkedDescription;
    /** 이 영상이 앨범 뮤직비디오나 트랙과 같을 때의 앨범. */
    private Long albumId;
    private String albumName;

    public boolean isSocial() {
        return provider == MediaProvider.TIKTOK || provider == MediaProvider.INSTAGRAM;
    }

    public String getMediaKey() {
        return isSocial() ? "social:" + id : youtubeId;
    }

    public String getDetailUrl() {
        return "/media/official/" + (isSocial() ? "social/" + id : youtubeId);
    }

    public String getProviderLabel() {
        return (provider == null ? MediaProvider.YOUTUBE : provider).getLabel();
    }

    public boolean hasMembers() {
        return memberBadges != null && !memberBadges.isEmpty();
    }

    public String normalizedTab() { return MediaTab.from(tab == null ? "mv" : tab).getKey(); }

    /** 프로필 등 UI 표시용 탭 한글명 */
    public String getTabLabel() {
        if (displayTab != null && !displayTab.isBlank()) return displayTab;
        return MediaTab.from(tab == null ? "mv" : tab).getKor();
    }

    public String getSignalEraLabel() {
        return MediaTab.SIGNAL.getKey().equals(tab) ? getSubsectionLabel() : "";
    }

    /** 카드와 재생창에서 상위 탭 이름 오른쪽에 붙는 속탭 이름. */
    public String getSubsectionLabel() {
        if (displaySubsection != null) return displaySubsection;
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

    /** 화면 표시용 공개일. yyyy.MM.dd */
    public String getPublishedLabel() {
        if (publishedOn == null || publishedOn.isBlank()) return "";
        String value = publishedOn.trim();
        if (value.length() >= 10) return value.substring(0, 10).replace('-', '.');
        return value;
    }
}
