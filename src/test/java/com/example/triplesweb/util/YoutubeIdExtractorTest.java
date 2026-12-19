package com.example.triplesweb.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class YoutubeIdExtractorTest {
    @Test
    void extractsOnlyTheVideoParameterAndRejectsPartialIds() {
        for (String url : java.util.List.of(
                "https://www.youtube.com/watch?v=WK2zXhyFK3E&feature=youtu.be",
                "https://m.youtube.com/watch?prev=aaaaaaaaaaa&list=PL123&v=WK2zXhyFK3E&t=7s",
                "https://youtu.be/WK2zXhyFK3E?si=token&t=1",
                "https://youtube.com/shorts/WK2zXhyFK3E?feature=share",
                "https://youtube.com/embed/WK2zXhyFK3E?list=abc",
                "https://youtube.com/live/WK2zXhyFK3E?si=abc")) {
            assertThat(YoutubeIdExtractor.extract(url)).as(url).isEqualTo("WK2zXhyFK3E");
            assertThat(YoutubeIdExtractor.missingTitle(url)).isTrue();
        }
        assertThat(YoutubeIdExtractor.extract("https://youtu.be/WK2zXhyFK3EX")).isEmpty();
        assertThat(YoutubeIdExtractor.extract("https://youtube.com/watch?prev=WK2zXhyFK3E")).isEmpty();
        assertThat(YoutubeIdExtractor.missingTitle("SIGNAL https://youtu.be/WK2zXhyFK3E")).isFalse();
    }

    @Test
    void readsAnIdFromWatchShortsLiveEmbedAndShortLinks() {
        assertThat(YoutubeIdExtractor.extract("dQw4w9WgXcQ")).isEqualTo("dQw4w9WgXcQ");
        assertThat(YoutubeIdExtractor.extract("https://youtu.be/dQw4w9WgXcQ?si=abc")).isEqualTo("dQw4w9WgXcQ");
        assertThat(YoutubeIdExtractor.extract("https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=43s")).isEqualTo("dQw4w9WgXcQ");
        assertThat(YoutubeIdExtractor.extract("https://www.youtube.com/watch?list=PL123&v=dQw4w9WgXcQ")).isEqualTo("dQw4w9WgXcQ");
        assertThat(YoutubeIdExtractor.extract("https://m.youtube.com/shorts/dQw4w9WgXcQ")).isEqualTo("dQw4w9WgXcQ");
        assertThat(YoutubeIdExtractor.extract("https://www.youtube.com/live/dQw4w9WgXcQ")).isEqualTo("dQw4w9WgXcQ");
        assertThat(YoutubeIdExtractor.extract("https://www.youtube.com/embed/dQw4w9WgXcQ")).isEqualTo("dQw4w9WgXcQ");
        assertThat(YoutubeIdExtractor.extract("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ")).isEqualTo("dQw4w9WgXcQ");
        assertThat(YoutubeIdExtractor.extract("https://music.youtube.com/watch?v=dQw4w9WgXcQ")).isEqualTo("dQw4w9WgXcQ");
    }

    @Test
    void rejectsTextThatDoesNotContainAVideoId() {
        assertThat(YoutubeIdExtractor.extract(null)).isEmpty();
        assertThat(YoutubeIdExtractor.extract("  ")).isEmpty();
        assertThat(YoutubeIdExtractor.extract("https://www.youtube.com/playlist?list=PL1234567890")).isEmpty();
        assertThat(YoutubeIdExtractor.extract("https://youtu.be/short")).isEmpty();
    }
}
