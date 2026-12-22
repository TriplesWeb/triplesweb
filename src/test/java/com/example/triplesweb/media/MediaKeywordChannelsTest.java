package com.example.triplesweb.media;

import org.junit.jupiter.api.Test;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MediaKeywordChannelsTest {
    @Test
    void matchesSpacedAndDecomposedLabelsButIgnoresUnrelatedLabels() {
        var rule = new MediaKeywordChannels.Rule("나서지유 ABC", "channel", "@handle");
        assertThat(rule.matches(Normalizer.normalize("외부 > 나 서지유 a B c", Normalizer.Form.NFD))).isTrue();
        assertThat(rule.matches("외부 콘텐츠")).isFalse();
    }

    @Test
    void placementPrefersMatchingTopTabThenExternalSubsection() {
        var external = new MediaKeywordPlacement.Tab("external", "외부 콘텐츠",
                List.of(new MediaKeywordPlacement.Sub("naseojiyu", "나서지유")));
        var extra = new MediaKeywordPlacement.Tab("extra", "다른 탭",
                List.of(new MediaKeywordPlacement.Sub("other", "나서지유")));
        var top = new MediaKeywordPlacement.Tab("vlog", "나 서 지 유",
                List.of(new MediaKeywordPlacement.Sub("trip", "여행")));
        var upload = new MediaUploadPlacement.Upload("여행 브이로그", "", MediaSubsection.NASEOJIYU_CHANNEL,
                false, false, false, 0);
        assertThat(new MediaUploadPlacement(List.of(extra, external, top), List.of(), LocalDate.now()).place(upload))
                .isEqualTo(MediaKeywordPlacement.Destination.of("vlog", "trip"));
        assertThat(new MediaUploadPlacement(List.of(extra, external), List.of(), LocalDate.now()).place(upload))
                .isEqualTo(MediaKeywordPlacement.Destination.of("external", "naseojiyu"));
        assertThat(new MediaUploadPlacement(List.of(extra), List.of(), LocalDate.now()).place(upload))
                .isEqualTo(MediaKeywordPlacement.Destination.of("extra", "other"));
    }

    @Test
    void deletedOrRenamedKeywordDisablesCollectionAndDormantDestinationUsesManualPool() {
        var external = new MediaKeywordPlacement.Tab("external", "외부 콘텐츠",
                List.of(new MediaKeywordPlacement.Sub("old", "새 이름"), new MediaKeywordPlacement.Sub("other", "기타")));
        var keyword = new MediaKeywordPlacement.Tab("external", "외부 콘텐츠",
                List.of(new MediaKeywordPlacement.Sub("old", "나서지유")));
        var upload = new MediaUploadPlacement.Upload("별빛 인터뷰", "", MediaSubsection.NASEOJIYU_CHANNEL,
                false, false, false, 0);
        LocalDate today = LocalDate.of(2026, 12, 23);
        assertThat(MediaKeywordChannels.active(List.of(external))).isEmpty();
        assertThat(new MediaUploadPlacement(List.of(external), List.of(), today).place(upload))
                .isEqualTo(MediaKeywordPlacement.Destination.of("external", null));
        assertThat(new MediaUploadPlacement(List.of(keyword),
                List.<Object[]>of(new Object[]{"external", "old", today.minusYears(3)}), today).place(upload))
                .isEqualTo(MediaKeywordPlacement.Destination.manual());
    }
}
