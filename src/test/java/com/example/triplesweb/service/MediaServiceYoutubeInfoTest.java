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
        when(youtube.hasApiKey()).thenReturn(true);
        when(oembed.fetch(anyString())).thenReturn(null);
        when(youtube.fetchVideo("dQw4w9WgXcQ")).thenReturn(null);

        Map<String, Object> info = media.makeYoutubeInfo("https://www.youtube.com/live/dQw4w9WgXcQ");

        assertThat(info.get("ok")).isEqualTo(false);
        assertThat(info.get("youtubeId")).isEqualTo("dQw4w9WgXcQ");
        assertThat(info.get("title")).isEqualTo("");
        assertThat(info.get("duration")).isEqualTo("");
        assertThat(info.get("error")).isEqualTo("영상 정보를 가져오지 못했습니다.");
        verify(youtube, times(2)).fetchVideo("dQw4w9WgXcQ");
        verify(oembed, times(2)).fetch("dQw4w9WgXcQ");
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
        when(oembed.fetch(anyString())).thenReturn(null).thenReturn(response);

        Map<String, Object> info = media.makeYoutubeInfo("dQw4w9WgXcQ");

        assertThat(info.get("ok")).isEqualTo(true);
        assertThat(info.get("title")).isEqualTo("Rising");
        verify(oembed, times(2)).fetch("dQw4w9WgXcQ");
        verify(youtube, never()).fetchVideo(anyString());
    }

    @Test
    void retriesApiThenFallsBackToOembedWithOnlyTheVideoId() {
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.fetchVideo("WK2zXhyFK3E")).thenThrow(new IllegalStateException()).thenReturn(null);
        var response = new YoutubeOembedClient.OembedResponse();
        response.setTitle("공식 비하인드");
        when(oembed.fetch("WK2zXhyFK3E")).thenReturn(response);
        String url = "https://www.youtube.com/watch?v=WK2zXhyFK3E&feature=youtu.be";
        assertThat(media.makeYoutubeInfo(url)).containsEntry("title", "공식 비하인드");
        var order = org.mockito.Mockito.inOrder(youtube, oembed);
        order.verify(youtube, times(2)).fetchVideo("WK2zXhyFK3E");
        order.verify(oembed).fetch("WK2zXhyFK3E");
        response.setTitle(url);
        assertThat(media.makeYoutubeInfo(url)).containsEntry("title", "").containsEntry("ok", false);
    }

    @Test
    void secondApiAttemptCanReplaceAUrlWithoutCallingOembed() {
        when(youtube.hasApiKey()).thenReturn(true);
        when(youtube.fetchVideo("WK2zXhyFK3E"))
                .thenReturn(video("https://youtu.be/WK2zXhyFK3E")).thenReturn(video("새 영상"));
        assertThat(media.makeYoutubeInfo("WK2zXhyFK3E")).containsEntry("title", "새 영상");
        verifyNoInteractions(oembed);
    }

    private static YoutubeDataApiClient.VideosResponse video(String title) {
        var result = new YoutubeDataApiClient.VideosResponse();
        var item = new YoutubeDataApiClient.VideosResponse.Item();
        var snippet = new YoutubeDataApiClient.VideosResponse.Snippet();
        snippet.setTitle(title);
        item.setSnippet(snippet);
        result.setItems(new YoutubeDataApiClient.VideosResponse.Item[]{item});
        return result;
    }
}
