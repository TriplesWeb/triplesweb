package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

class MediaViewerProfileTest {
    @Test
    void normalizesEachAxisUsingRankAndPlaylistWeight() {
        MediaDto newest = video("new", "김유연", "mv", "teaser");
        MediaDto older = video("old", "김나경", "signal", "ing");
        MediaDto saved = video("saved", "김나경", "signal", "ing");
        var profile = new MediaViewerProfile(List.of("new", "unknown", "old"), List.of("saved", "saved"),
                Map.of("new", newest, "old", older, "saved", saved));

        assertThat(profile.preference(newest, Set.of("김유연"), Set.of("new")))
                .isCloseTo(10.5 / 3.92, within(1e-12));
        assertThat(profile.preference(older, Set.of("김나경"), Set.of("old")))
                .isCloseTo((7.5 * 2.92 + 3 * .92) / 3.92, within(1e-12));
        assertThat(profile.viewingMultiplier("new")).isEqualTo(.25);
        assertThat(profile.viewingMultiplier("old")).isCloseTo(.31, within(1e-12));
        assertThat(profile.viewingMultiplier("unknown")).isEqualTo(1);
        assertThat(profile.inPlaylist("saved")).isTrue();

        MediaDto split = video("split", "김유연", "mv", "teaser, highlight");
        var comma = new MediaViewerProfile(List.of(), List.of("split"), Map.of("split", split));
        assertThat(comma.preference(split, Set.of("김유연"), Set.of("split")))
                .isCloseTo(10.5, within(1e-12));
        MediaDto half = video("half", "김유연", "mv", "teaser");
        assertThat(comma.preference(half, Set.of("김유연"), Set.of("split")))
                .isCloseTo(4.0 + 3.0 + 2.0 + 0.75, within(1e-12));
    }

    @Test
    void ignoresUnknownIdsAndAcceptsEmptySignals() {
        for (List<String> ids : List.of(List.<String>of(), List.of("unknown"))) {
            var profile = new MediaViewerProfile(ids, ids, Map.of());
            assertThat(profile.isEmpty()).isTrue();
            assertThat(profile.preference(new MediaDto(), Set.of(), Set.of())).isZero();
        }
    }

    private MediaDto video(String title, String cast, String tab, String subsection) {
        MediaDto video = new MediaDto();
        video.setTitle(title);
        video.setArtistNames(cast);
        video.setTab(tab);
        video.setSubsection(subsection);
        return video;
    }
}
