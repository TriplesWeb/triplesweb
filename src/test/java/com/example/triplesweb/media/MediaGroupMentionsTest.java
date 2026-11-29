package com.example.triplesweb.media;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MediaGroupMentionsTest {
    private static final List<MediaGroupMentions.Group> GROUPS = List.of(
            new MediaGroupMentions.Group("대구즈", List.of("코토네", "곽연지")),
            new MediaGroupMentions.Group("서연", List.of("윤서연")),
            new MediaGroupMentions.Group("EVOLution", List.of("마유", "김수민", "곽연지")),
            new MediaGroupMentions.Group("tripleS", List.of("윤서연")),
            new MediaGroupMentions.Group("대\n구즈", List.of("코토네"))
    );

    @Test
    void addsMembersWhenAChemistryOrUnitNameAppears() {
        assertThat(MediaGroupMentions.membersIn("대구즈의 막창 먹방 | SIGNAL 261014", "", GROUPS))
                .containsExactly("코토네", "곽연지");
        assertThat(MediaGroupMentions.membersIn("무대", "#대구즈 #tripleS", GROUPS))
                .containsExactly("코토네", "곽연지");
        assertThat(MediaGroupMentions.membersIn("tripleS EVOLution Invincible", "설명", GROUPS))
                .containsExactly("마유", "김수민", "곽연지");
    }

    @Test
    void doesNotMatchAShorterNameInsideAnotherNameOrTheGroupName() {
        assertThat(MediaGroupMentions.membersIn("윤서연 직캠", "", GROUPS)).isEmpty();
        assertThat(MediaGroupMentions.membersIn("tripleS SIGNAL", "트리플에스", GROUPS)).isEmpty();
        assertThat(MediaGroupMentions.membersIn("대구즈들만의 이야기", "", GROUPS)).isEmpty();
    }
}
