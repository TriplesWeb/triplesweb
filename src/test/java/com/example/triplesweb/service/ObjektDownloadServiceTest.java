package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.net.ssl.HttpsURLConnection;
import java.io.ByteArrayInputStream;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ObjektDownloadServiceTest {
    @Test
    void deliversAttachmentWithContentTypeAndIdentifyingFilename() throws Exception {
        byte[] bytes = {1, 2, 3};
        HttpsURLConnection upstream = mock(HttpsURLConnection.class);
        when(upstream.getResponseCode()).thenReturn(200);
        when(upstream.getContentType()).thenReturn("video/mp4");
        when(upstream.getContentLengthLong()).thenReturn(3L);
        when(upstream.getInputStream()).thenReturn(new ByteArrayInputStream(bytes));
        MockHttpServletResponse response = new MockHttpServletResponse();

        ObjektDownloadService.write(upstream, "Cream02 Kaede 504Z", "front", response);

        assertThat(response.getContentAsByteArray()).isEqualTo(bytes);
        assertThat(response.getContentType()).isEqualTo("video/mp4");
        assertThat(response.getHeader("Content-Disposition"))
                .isEqualTo("attachment; filename=\"Cream02-Kaede-504Z-front.mp4\"");
        verify(upstream).setInstanceFollowRedirects(false);
        verify(upstream).disconnect();
    }

    @Test
    void rejectsRedirectsWithoutReadingTheirBody() throws Exception {
        HttpsURLConnection upstream = mock(HttpsURLConnection.class);
        when(upstream.getResponseCode()).thenReturn(302);

        assertThatThrownBy(() -> ObjektDownloadService.write(upstream, "Card", "back", new MockHttpServletResponse()))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(502));
        verify(upstream).setInstanceFollowRedirects(false);
        verify(upstream, never()).getInputStream();
        verify(upstream).disconnect();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://media.objekt.top/collection-images/back/card.webp",
            "https://cdn.apollo.cafe/mco/triples/card.mp4",
            "https://resources.cosmo.fans/images/collection-front-image/card.webp",
            "https://imagedelivery.net/account/card/public",
            "https://a6056a84169c4302bbb29edd133b91f1.cosmo.fans/card.webp"
    })
    void acceptsCatalogCdn(String url) {
        assertThat(ObjektDownloadService.allowedUri(url).toString()).isEqualTo(url);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/internal", "http://media.objekt.top/card.webp", "https://localhost/card.webp",
            "https://169.254.169.254/latest/", "https://[::1]/card.webp",
            "https://media.objekt.top.evil.example/card.webp",
            "https://media.objekt.top@evil.example/card.webp",
            "https://evil.example@media.objekt.top/card.webp",
            "https://media.objekt.top:8443/card.webp", "https://media.objekt.top/card.webp#fragment"
    })
    void rejectsUntrustedOriginsAndMalformedSources(String url) {
        assertThatThrownBy(() -> ObjektDownloadService.allowedUri(url))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(404));
    }
}
