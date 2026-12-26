package com.example.triplesweb.web;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.ArticleUploadPolicy;
import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.util.unit.DataSize;

import java.time.Duration;
import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class PublicMultipartFilterTest {
    private static final Duration WINDOW = Duration.ofMinutes(10);
    private final AtomicLong clock = new AtomicLong();
    private final AboutAdminAuth auth = new AboutAdminAuth(mock(PasswordEncoder.class));

    @Test
    void rejectsUnknownAndOversizedBodiesBeforeReadingThem() throws Exception {
        var filter = filter(1, 8, 2);
        for (int length : new int[]{-1, 9}) {
            var request = spy(request("192.0.2.1", length));
            request.setContentType("MULTIPART/mixed");
            var chain = mock(FilterChain.class);
            var response = new MockHttpServletResponse();
            filter.doFilter(request, response, chain);
            assertThat(response.getStatus()).isEqualTo(length < 0 ? 411 : 413);
            assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
            assertThat(response.getContentType()).isEqualTo("text/plain;charset=UTF-8");
            assertThat(response.getContentAsString()).contains("업로드 요청");
            assertThat(request.getSession(false)).isNull();
            verify(request, never()).getSession();
            verify(request, never()).getSession(true);
            verify(request, never()).getParameter(anyString());
            verify(request, never()).getParameterMap();
            verify(request, never()).getPart(anyString());
            verify(request, never()).getParts();
            verify(request, never()).getReader();
            verify(request, never()).getInputStream();
            verifyNoInteractions(chain);
        }
        assertThat(send(filter, request("192.0.2.1", 8)).getStatus()).isEqualTo(204);
    }

    @Test
    void countsOnlyAcceptedRequestsAndResetsEachIpWindow() throws Exception {
        var filter = filter(2, 10, 4);
        String ip = "192.0.2.1";
        assertThat(send(filter, request(ip, 8)).getStatus()).isEqualTo(204);
        clock.set(Duration.ofMinutes(1).toNanos());
        var rejected = send(filter, request(ip, 3));
        assertThat(rejected.getStatus()).isEqualTo(429);
        assertThat(rejected.getHeader("Retry-After")).isEqualTo("540");
        assertThat(send(filter, request(ip, 2)).getStatus()).isEqualTo(204);
        assertThat(send(filter, request(ip, 0)).getStatus()).isEqualTo(429);
        assertThat(send(filter, request("192.0.2.2", 8)).getStatus()).isEqualTo(204);
        clock.set(WINDOW.toNanos());
        assertThat(send(filter, request(ip, 8)).getStatus()).isEqualTo(204);
        assertThat(send(filter, request("192.0.2.2", 8)).getStatus()).isEqualTo(429);
    }

    @Test
    void capsTheIpTableWithoutEvictingActiveWindows() throws Exception {
        var filter = filter(1, 10, 1);
        assertThat(send(filter, request("192.0.2.1", 1)).getStatus()).isEqualTo(204);
        var rejected = send(filter, request("192.0.2.2", 1));
        assertThat(rejected.getStatus()).isEqualTo(429);
        assertThat(rejected.getHeader("Retry-After")).isEqualTo("600");
        assertThat(send(filter, request("192.0.2.1", 1)).getStatus()).isEqualTo(429);
        clock.set(WINDOW.toNanos());
        assertThat(send(filter, request("192.0.2.2", 1)).getStatus()).isEqualTo(204);
    }

    @Test
    void ignoresSpoofedHeadersAndUsesTheConnectionPeerUnderWrappers() throws Exception {
        var filter = filter(1, 10, 4);
        var direct = request("192.0.2.1", 1);
        direct.addHeader("X-Real-IP", "198.51.100.1");
        assertThat(send(filter, direct).getStatus()).isEqualTo(204);
        var spoofed = request("192.0.2.1", 1);
        spoofed.addHeader("X-Real-IP", "198.51.100.2");
        spoofed.addHeader("X-Forwarded-For", "172.21.0.1");
        var wrapped = new HttpServletRequestWrapper(spoofed) {
            @Override public String getRemoteAddr() { return "172.21.0.1"; }
        };
        assertThat(send(filter, wrapped).getStatus()).isEqualTo(429);

        var proxied = request("172.21.0.1", 1);
        proxied.addHeader("X-Real-IP", "198.51.100.1");
        assertThat(send(filter, proxied).getStatus()).isEqualTo(204);
        var secondClient = request("172.21.0.1", 1);
        secondClient.addHeader("X-Real-IP", "198.51.100.2");
        assertThat(send(filter, secondClient).getStatus()).isEqualTo(204);
    }

    @Test
    void bypassesAdminsAndNonMultipartRequests() throws Exception {
        var filter = filter(1, 10, 1);
        var admin = request("192.0.2.1", 9);
        admin.getSession().setAttribute(AboutAdminAuth.SESSION_ADMIN, true);
        assertThat(send(filter, admin).getStatus()).isEqualTo(204);
        var ordinary = request("192.0.2.1", -1);
        ordinary.setContentType("application/json");
        assertThat(send(filter, ordinary).getStatus()).isEqualTo(204);
        assertThat(send(filter, request("192.0.2.1", 8)).getStatus()).isEqualTo(204);
    }

    @Test
    void enforcesTheByteLimitUnderConcurrentRequests() throws Exception {
        var filter = filter(30, 5, 1);
        var executor = Executors.newFixedThreadPool(8);
        try {
            var start = new CountDownLatch(1);
            var requests = IntStream.range(0, 20).mapToObj(i -> executor.submit(() -> {
                start.await();
                return send(filter, request("192.0.2.1", 1)).getStatus();
            })).toList();
            start.countDown();
            var statuses = new ArrayList<Integer>();
            for (Future<Integer> result : requests) statuses.add(result.get());
            assertThat(statuses).containsExactlyInAnyOrderElementsOf(
                    IntStream.range(0, 20).mapToObj(i -> i < 5 ? 204 : 429).toList());
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void filtersMultipartContentTypeWithLeadingWhitespaceAndRejectsNonPositiveLimits() throws Exception {
        var filter = filter(1, 8, 2);
        var leadingSpace = request("192.0.2.1", 9);
        leadingSpace.setContentType(" \tmultipart/form-data; boundary=abc");
        assertThat(send(filter, leadingSpace).getStatus()).isEqualTo(413);

        var addresses = new TrustedProxyClientAddress("", "X-Real-IP");
        assertThatThrownBy(() -> new PublicMultipartFilter(auth, addresses, 0, WINDOW, 1, 8, 1, clock::get))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PublicMultipartFilter(auth, addresses, 8, Duration.ZERO, 1, 8, 1, clock::get))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PublicMultipartFilter(auth, addresses, 8, WINDOW, 0, 8, 1, clock::get))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PublicMultipartFilter(auth, addresses, 8, WINDOW, 1, 0, 1, clock::get))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PublicMultipartFilter(auth, addresses, 8, WINDOW, 1, 8, 0, clock::get))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ArticleUploadPolicy(DataSize.ofBytes(0), DataSize.ofBytes(1)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ArticleUploadPolicy(DataSize.ofBytes(1), DataSize.ofBytes(-1)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private PublicMultipartFilter filter(int requests, long bytes, int clients) {
        var addresses = new TrustedProxyClientAddress("172.21.0.1/32", "X-Real-IP");
        return new PublicMultipartFilter(auth, addresses, 8, WINDOW, requests, bytes, clients, clock::get);
    }

    private static MockHttpServletRequest request(String ip, int length) {
        var request = new MockHttpServletRequest("POST", "/any/admin/path");
        request.setContentType("multipart/form-data");
        request.setRemoteAddr(ip);
        if (length >= 0) request.setContent(new byte[length]);
        return request;
    }

    private static MockHttpServletResponse send(PublicMultipartFilter filter, HttpServletRequest request) throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, (req, res) -> response.setStatus(204));
        return response;
    }

}
