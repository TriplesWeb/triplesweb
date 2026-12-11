package com.example.triplesweb.media;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SocialMediaLinksTest {
    private final HttpClient http = mock(HttpClient.class);
    private final SocialMediaLinks links = new SocialMediaLinks(new ObjectMapper(), http);

    @Test
    void normalizesDirectUrlsWithoutChangingInstagramPostIdCase() {
        assertThat(links.resolve(MediaProvider.INSTAGRAM, "https://instagram.com/reel/Case_1/?igsh=share").url())
                .isEqualTo("https://www.instagram.com/reel/Case_1/");
        assertThat(links.resolve(MediaProvider.TIKTOK, "https://tiktok.com/@account/video/123/?share=1").url())
                .isEqualTo("https://www.tiktok.com/@account/video/123");
        for (String url : List.of("https://instagram.com.example.net/reel/Case_1/",
                "https://instagram.com:8443/reel/Case_1/", "http://instagram.com/reel/Case_1/",
                "https://user@instagram.com/reel/Case_1/", "https://instagram.com/p/Case_1/")) {
            assertThatIllegalArgumentException().isThrownBy(() -> links.resolve(MediaProvider.INSTAGRAM, url));
        }
        verifyNoInteractions(http);
    }

    @Test
    void followsOnlyAllowlistedTikTokShareLinks() throws Exception {
        HttpResponse<InputStream> redirect = redirectTo("https://www.tiktok.com/@account/video/123?share=1");
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(redirect);
        for (String host : List.of("vm.tiktok.com", "vt.tiktok.com")) {
            assertThat(links.resolve(MediaProvider.TIKTOK, "https://" + host + "/shareCode/"))
                    .isEqualTo(new SocialMediaLinks.Post(MediaProvider.TIKTOK, "123",
                            "https://www.tiktok.com/@account/video/123"));
        }
        HttpResponse<InputStream> invalidDestination = redirectTo("https://example.com/video/123");
        when(http.send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class))).thenReturn(invalidDestination);
        assertThatIllegalArgumentException()
                .isThrownBy(() -> links.resolve(MediaProvider.TIKTOK, "https://vm.tiktok.com/shareCode/"));
        verify(http, times(3)).send(any(HttpRequest.class), any(HttpResponse.BodyHandler.class));
    }

    @SuppressWarnings("unchecked")
    private static HttpResponse<InputStream> redirectTo(String target) {
        HttpResponse<InputStream> response = mock(HttpResponse.class);
        when(response.statusCode()).thenReturn(302);
        when(response.headers()).thenReturn(HttpHeaders.of(Map.of("Location", List.of(target)), (key, value) -> true));
        when(response.body()).thenReturn(InputStream.nullInputStream());
        return response;
    }
}
