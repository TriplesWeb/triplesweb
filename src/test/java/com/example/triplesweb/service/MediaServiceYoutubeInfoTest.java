package com.example.triplesweb.service;

import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.infra.YoutubeOembedClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class MediaServiceYoutubeInfoTest {
    private YoutubeOembedClient oembed;
    private YoutubeDataApiClient youtube;
    private MediaService media;

    @BeforeEach
    void setUp() {
        oembed = mock(YoutubeOembedClient.class);
        youtube = mock(YoutubeDataApiClient.class);
        media = new MediaService(null, null, oembed, youtube, null, null);
    }

    @Test
    void failedLookupDoesNotInventATitleOrDuration() {
        when(oembed.fetch(anyString())).thenReturn(null);
        when(youtube.fetchVideo("dQw4w9WgXcQ")).thenReturn(null);

        Map<String, Object> info = media.makeYoutubeInfo("https://www.youtube.com/live/dQw4w9WgXcQ");

        assertThat(info.get("ok")).isEqualTo(false);
        assertThat(info.get("youtubeId")).isEqualTo("dQw4w9WgXcQ");
        assertThat(info.get("title")).isEqualTo("");
        assertThat(info.get("duration")).isEqualTo("");
        assertThat(info.get("error")).isEqualTo("영상 정보를 가져오지 못했습니다.");
        verify(youtube, times(1)).fetchVideo("dQw4w9WgXcQ");
        verify(youtube, never()).fetchVideo(contains("youtube.com"));
    }

    @Test
    void invalidLinkDoesNotCallYoutube() {
        Map<String, Object> info = media.makeYoutubeInfo("https://www.youtube.com/playlist?list=PL123");

        assertThat(info.get("ok")).isEqualTo(false);
        assertThat(info.get("youtubeId")).isEqualTo("");
        assertThat(info.get("error")).isEqualTo("올바르지 않은 유튜브 ID 또는 링크입니다.");
        verifyNoInteractions(youtube, oembed);
    }

    @Test
    void realOembedTitleCountsAsResolved() {
        YoutubeOembedClient.OembedResponse response = new YoutubeOembedClient.OembedResponse();
        response.setTitle("Rising");
        response.setThumbnail_url("https://img.youtube.com/vi/dQw4w9WgXcQ/hqdefault.jpg");
        when(oembed.fetch(anyString())).thenReturn(response);
        when(youtube.fetchVideo(anyString())).thenReturn(null);

        Map<String, Object> info = media.makeYoutubeInfo("dQw4w9WgXcQ");

        assertThat(info.get("ok")).isEqualTo(true);
        assertThat(info.get("title")).isEqualTo("Rising");
        verify(youtube, times(1)).fetchVideo("dQw4w9WgXcQ");
    }
}
