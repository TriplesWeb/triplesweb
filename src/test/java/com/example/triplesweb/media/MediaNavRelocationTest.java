package com.example.triplesweb.media;

import com.example.triplesweb.media.MediaNavRelocation.Destination;
import com.example.triplesweb.media.MediaNavRelocation.Label;
import com.example.triplesweb.media.MediaNavRelocation.Tab;
import org.junit.jupiter.api.Test;

import java.text.Normalizer;
import java.util.List;

import static com.example.triplesweb.media.MediaNavRelocation.score;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class MediaNavRelocationTest {
    @Test
    void scoresNormalizedEqualitySynonymsContainmentAndBigramMultisets() {
        assertThat(score(Normalizer.normalize("직캠", Normalizer.Form.NFD), "직 캠!")).isEqualTo(1);
        assertThat(score("뮤비", "MV")).isEqualTo(0.9);
        assertThat(score("쇼츠", "쇼츠 릴스")).isCloseTo(0.75, within(1e-10));
        assertThat(score("abcd", "abcz")).isCloseTo(2.0 / 3, within(1e-10));
        assertThat(score("aaaa", "aabb")).isCloseTo(1.0 / 3, within(1e-10));
        assertThat(score("A", "a")).isEqualTo(1);
        assertThat(score("A", "ab")).isZero();
        assertThat(score(null, "직캠")).isZero();
        assertThat(score("직캠", null)).isZero();
        assertThat(score("   ", "직캠")).isZero();
    }

    @Test
    void blankLegacyLabelsDoNotThrowAndAreNotTreatedAsSimilarTabs() {
        var deleted = tab("deleted", "직캠", 0, sub("one", "개인", 0));
        var blank = tab("blank", null, 1, sub("empty", "  ", 0));
        var other = tab("other", "기타 영상", 2);
        var plan = new MediaNavRelocation(List.of(deleted, blank, other)).deleteTab("deleted");
        assertThat(plan.apply("one")).isEqualTo(new Destination("other", ""));
        assertThat(plan.apply(null)).isEqualTo(new Destination("other", ""));
    }

    @Test
    void resolvesTiesByNumberThenOrderThenKeyRegardlessOfInputOrder() {
        var deleted = tab("deleted", "시즌3", 0);
        var further = tab("further", "시즌9", 0);
        var later = tab("later", "시즌4", 2);
        var z = tab("z", "시즌2", 1);
        var a = tab("a", "시즌4!", 1);
        var expected = new Destination("a", "");
        assertThat(new MediaNavRelocation(List.of(deleted, z, a, later, further))
                .deleteTab("deleted").apply(null)).isEqualTo(expected);
        assertThat(new MediaNavRelocation(List.of(further, a, later, z, deleted))
                .deleteTab("deleted").apply(null)).isEqualTo(expected);
    }

    @Test
    void topLevelDeletionUsesTheFourFallbacksAndMapsStoredSubsections() {
        var deleted = tab("deleted", "직캠", 0, sub("one", "개인", 0), sub("two", "단체", 1),
                sub("three", "솔로", 2));
        var similar = tab("similar", "팬캠", 6, sub("solo", "개인 직캠", 0), sub("other", "기타", 1));
        var other = tab("other", "기타 영상", 1);
        var content = tab("content", "트리플에스 콘텐츠", 2, sub("other", "기타 콘텐츠", 0));
        var pool = tab("pool", "직캠", 0);
        var all = tab("all", "직캠", 0);

        var plan = new MediaNavRelocation(List.of(deleted, similar, other, content)).deleteTab("deleted");
        assertThat(plan.apply("two, one, three")).isEqualTo(new Destination("similar", "other,solo"));
        assertThat(plan.apply(null)).isEqualTo(new Destination("similar", ""));
        assertThat(plan.apply("")).isEqualTo(new Destination("similar", ""));
        assertThat(new MediaNavRelocation(List.of(deleted, other, content)).deleteTab("deleted").apply("one"))
                .isEqualTo(new Destination("other", ""));
        assertThat(new MediaNavRelocation(List.of(deleted, content)).deleteTab("deleted").apply(null))
                .isEqualTo(new Destination("content", "other"));
        assertThat(new MediaNavRelocation(List.of(deleted, pool, all)).deleteTab("deleted").apply("one"))
                .isEqualTo(new Destination("pool", null));
        assertThat(new MediaNavRelocation(List.of(deleted, tab("content", "트리플에스 콘텐츠", 2)))
                .deleteTab("deleted").apply(null)).isEqualTo(new Destination("pool", null));
    }

    @Test
    void subsectionDeletionUsesTheFiveFallbacksAndOnlyRemovesTheDeletedKeyFromLists() {
        var deleted = sub("deleted", "음악방송", 0);
        var similar = sub("sibling", "음방", 3);
        var other = sub("other", "기타 영상", 2);
        var first = sub("first", "무대", 1);
        var all = sub("all", "음악방송", 0);
        var nearby = tab("nearby", "음방", 4, sub("other", "기타", 0));
        var unrelated = tab("unrelated", "클립", 5, sub("bait", "음악방송", 0));

        var plan = new MediaNavRelocation(List.of(tab("parent", "공식", 0, deleted, similar, other, first), nearby))
                .deleteSubsection("parent", "deleted");
        assertThat(plan.apply("deleted")).isEqualTo(new Destination("parent", "sibling"));
        assertThat(plan.apply("other, deleted, first")).isEqualTo(new Destination("parent", "other,first"));
        assertThat(plan.apply("first,other")).isNull();
        assertThat(plan.apply(null)).isNull();
        assertThat(new MediaNavRelocation(List.of(tab("parent", "공식", 0, deleted, first, other), nearby))
                .deleteSubsection("parent", "deleted").apply("deleted,deleted"))
                .isEqualTo(new Destination("nearby", "other"));
        assertThat(new MediaNavRelocation(List.of(tab("parent", "공식", 0, deleted, first, other), unrelated))
                .deleteSubsection("parent", "deleted").apply("deleted"))
                .isEqualTo(new Destination("parent", "other"));
        assertThat(new MediaNavRelocation(List.of(tab("parent", "공식", 0, deleted, first, all)))
                .deleteSubsection("parent", "deleted").apply("deleted"))
                .isEqualTo(new Destination("parent", "first"));
        assertThat(new MediaNavRelocation(List.of(tab("parent", "공식", 0, deleted, all)))
                .deleteSubsection("parent", "deleted").apply("deleted"))
                .isEqualTo(new Destination("parent", ""));
    }

    private static Label sub(String key, String name, int order) {
        return new Label(key, name, order);
    }

    private static Tab tab(String key, String name, int order, Label... subsections) {
        return new Tab(new Label(key, name, order), List.of(subsections));
    }
}
