package com.example.triplesweb.infra;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class YoutubeChannelFeedsTest {
    @Test
    void readsAtomEntriesInOrderIncludingShorts() {
        assertThat(YoutubeChannelFeeds.videoIds("""
                <?xml version="1.0" encoding="UTF-8"?>
                <feed xmlns="http://www.w3.org/2005/Atom"
                      xmlns:yt="http://www.youtube.com/xml/schemas/2015">
                  <yt:channelId>UCJnL-TBcsYrF2SLs7tmiC8Q</yt:channelId>
                  <entry>
                    <id>yt:video:KhfPvQb4WZQ</id><yt:videoId>KhfPvQb4WZQ</yt:videoId>
                    <link rel="alternate" href="https://www.youtube.com/watch?v=KhfPvQb4WZQ"/>
                    <published>2026-12-20T05:00:02+00:00</published>
                  </entry>
                  <entry>
                    <id>yt:video:-n0ooeT7Sdk</id><yt:videoId>-n0ooeT7Sdk</yt:videoId>
                    <link rel="alternate" href="https://www.youtube.com/shorts/-n0ooeT7Sdk"/>
                    <published>2026-12-19T12:00:35+00:00</published>
                  </entry>
                </feed>
                """)).containsExactly("KhfPvQb4WZQ", "-n0ooeT7Sdk");
    }

    @Test
    void rejectsMalformedAndDtdFeeds() {
        assertThat(YoutubeChannelFeeds.videoIds("<feed>")).isEmpty();
        assertThat(YoutubeChannelFeeds.videoIds("""
                <!DOCTYPE feed>
                <feed xmlns="http://www.w3.org/2005/Atom"/>
                """)).isEmpty();
    }

    @Test
    void rejectsExternalEntities() {
        assertThat(YoutubeChannelFeeds.videoIds("""
                <?xml version="1.0"?>
                <!DOCTYPE feed [
                  <!ENTITY xxe SYSTEM "file:///etc/passwd">
                ]>
                <feed xmlns="http://www.w3.org/2005/Atom"
                      xmlns:yt="http://www.youtube.com/xml/schemas/2015">
                  <entry><yt:videoId>&xxe;</yt:videoId></entry>
                </feed>
                """)).isEmpty();
    }

    @Test
    void rejectsOversizedFeeds() {
        assertThat(YoutubeChannelFeeds.videoIds("x".repeat(YoutubeChannelFeeds.MAX_BYTES + 1))).isEmpty();
    }
}
