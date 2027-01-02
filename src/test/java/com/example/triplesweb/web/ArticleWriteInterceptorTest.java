package com.example.triplesweb.web;

import com.example.triplesweb.controller.ArticleController;
import com.example.triplesweb.service.AboutAdminAuth;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.time.Duration;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class ArticleWriteInterceptorTest {
    private final AtomicLong now = new AtomicLong();
    private final HandlerMethod write = new HandlerMethod(mock(ArticleController.class),
            Arrays.stream(ArticleController.class.getMethods()).filter(m -> m.getName().equals("deleteArticle"))
                    .findFirst().orElseThrow());
    private final TrustedProxyClientAddress addresses = new TrustedProxyClientAddress("192.0.2.10/32", "X-Real-IP");

    private ArticleWriteInterceptor limiter(int limit, int capacity) {
        return new ArticleWriteInterceptor(new AboutAdminAuth(null), addresses,
                Duration.ofMinutes(10), limit, capacity, now::get);
    }

    @Test
    void groupsScopedIpv6PrefixesAndExpiresFixedWindow() throws Exception {
        var limiter = limiter(1, 10);
        assertThat(send(limiter, "2001:db8:a:1::a%eth0", null)).isEqualTo(200);
        now.set(TimeUnit.SECONDS.toNanos(1));
        assertThat(send(limiter, "2001:DB8:000a:0001:0:0:0:b", null)).isEqualTo(429);
        assertThat(send(limiter, "[2001:db8:a:1::c]", null)).isEqualTo(429);
        assertThat(send(limiter, "2001:db8:a:2::b", null)).isEqualTo(200);
        now.set(TimeUnit.MINUTES.toNanos(10));
        assertThat(send(limiter, "2001:db8:a:1::b", null)).isEqualTo(200);
        assertThat(send(limiter, "2001:db8:a:2::b", null)).isEqualTo(429);
        assertThat(ArticleWriteInterceptor.rateKey("::ffff:192.0.2.20")).isEqualTo("192.0.2.20");
        assertThat(ArticleWriteInterceptor.rateKey("0:0:0:0:0:ffff:192.0.2.20")).isEqualTo("192.0.2.20");
        assertThat(ArticleWriteInterceptor.rateKey("::FFFF:192.0.2.20%eth0")).isEqualTo("192.0.2.20");
        assertThat(ArticleWriteInterceptor.rateKey("::ffff:c000:215")).isEqualTo("192.0.2.21");
    }

    @Test
    void limitsAnyArticleControllerPostAndIgnoresGetOrOtherControllers() throws Exception {
        var limiter = limiter(1, 10);
        var anyArticleMethod = new HandlerMethod(mock(ArticleController.class),
                Arrays.stream(ArticleController.class.getMethods()).filter(m -> m.getName().equals("showArticle"))
                        .findFirst().orElseThrow());
        var otherController = new HandlerMethod(this,
                ArticleWriteInterceptorTest.class.getDeclaredMethod("dummyEndpoint"));

        assertThat(send(limiter, "POST", anyArticleMethod, "198.51.100.9", null)).isEqualTo(200);
        assertThat(send(limiter, "POST", anyArticleMethod, "198.51.100.9", null)).isEqualTo(429);
        assertThat(send(limiter, "GET", anyArticleMethod, "198.51.100.9", null)).isEqualTo(200);
        assertThat(send(limiter, "POST", otherController, "198.51.100.9", null)).isEqualTo(200);
    }

    void dummyEndpoint() {}

    @Test
    void admitsNewClientsAndUsesOnlyTrustedClientAddresses() throws Exception {
        var limiter = limiter(1, 2);
        assertThat(send(limiter, "198.51.100.1", "192.0.2.10")).isEqualTo(200);
        assertThat(send(limiter, "198.51.100.1", "192.0.2.11")).isEqualTo(429);
        assertThat(send(limiter, "192.0.2.10", "198.51.100.2")).isEqualTo(200);
        assertThat(send(limiter, "192.0.2.10", "198.51.100.3")).isEqualTo(200);
        assertThat(send(limiter, "192.0.2.10", "198.51.100.2")).isEqualTo(429);
        assertThat(send(limiter, "198.51.100.1", null)).isEqualTo(200);
    }

    @Test
    void grantsExactlyTheConfiguredQuotaUnderConcurrentRequests() throws Exception {
        var limiter = limiter(60, 4096);
        var pool = Executors.newFixedThreadPool(12);
        try {
            var requests = IntStream.range(0, 100)
                    .<java.util.concurrent.Callable<Integer>>mapToObj(i -> () -> send(limiter, "198.51.100.5", null))
                    .toList();
            int admitted = 0;
            for (var result : pool.invokeAll(requests)) {
                if (result.get() == 200) admitted++;
            }
            assertThat(admitted).isEqualTo(60);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void rejectsNonpositiveConfiguration() {
        assertThatThrownBy(() -> limiter(0, 1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> limiter(1, -1)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ArticleWriteInterceptor(new AboutAdminAuth(null), addresses,
                Duration.ZERO, 1, 1, now::get)).isInstanceOf(IllegalArgumentException.class);
    }

    private int send(ArticleWriteInterceptor limiter, String ip, String header) throws Exception {
        return send(limiter, "POST", write, ip, header);
    }

    private int send(ArticleWriteInterceptor limiter, String method, HandlerMethod handler,
                     String ip, String header) throws Exception {
        var request = new MockHttpServletRequest(method, "/");
        request.setRemoteAddr(ip);
        if (header != null) request.addHeader("X-Real-IP", header);
        var response = new MockHttpServletResponse();
        limiter.preHandle(request, response, handler);
        return response.getStatus();
    }
}
