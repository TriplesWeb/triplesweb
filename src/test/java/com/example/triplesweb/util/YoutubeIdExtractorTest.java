package com.example.triplesweb.util;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class YoutubeIdExtractorTest {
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
