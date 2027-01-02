package com.example.triplesweb.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AboutAdminAuthTest {

    private static final String SECRET_HASH =
            "$2y$10$JQIdaj5fwrsN3/mPkhoNEuRr.1DWSSc97Jz7KuCiK9g9dD3pYeW1u";

    private AboutAdminAuth auth;

    @BeforeEach
    void setUp() {
        auth = new AboutAdminAuth(new BCryptPasswordEncoder());
        ReflectionTestUtils.setField(auth, "adminPassword", SECRET_HASH);
    }

    @Test
    void loginUsesSessionOnlyWithoutToken() {
        MockHttpSession session = new MockHttpSession();
        MockHttpServletRequest request = new MockHttpServletRequest();
        Map<String, Object> result = auth.login(Map.of("password", "secret"), request, session);
        assertThat(result.get("admin")).isEqualTo(true);
        assertThat(result.containsKey("token")).isFalse();
        assertThat(auth.isAdmin(request, session)).isTrue();
    }

    @Test
    void loginAcceptsDockerEscapedBcryptHash() {
        ReflectionTestUtils.setField(auth, "adminPassword", SECRET_HASH.replace("$", "$$"));
        MockHttpSession session = new MockHttpSession();
        MockHttpServletRequest request = new MockHttpServletRequest();
        Map<String, Object> result = auth.login(Map.of("password", "secret"), request, session);
        assertThat(result.get("admin")).isEqualTo(true);
    }

    @Test
    void loginAcceptsLegacyPlaintextPasswordDuringMigration() {
        ReflectionTestUtils.setField(auth, "adminPassword", "plain-secret");
        MockHttpSession session = new MockHttpSession();
        MockHttpServletRequest request = new MockHttpServletRequest();
        Map<String, Object> result = auth.login(Map.of("password", "plain-secret"), request, session);
        assertThat(result.get("admin")).isEqualTo(true);
    }

    @Test
    void loginFailuresAreRateLimited() {
        MockHttpSession session = new MockHttpSession();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.10");
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> auth.login(Map.of("password", "wrong"), request, session))
                    .isInstanceOf(ResponseStatusException.class)
                    .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                    .isEqualTo(HttpStatus.UNAUTHORIZED);
        }
        assertThatThrownBy(() -> auth.login(Map.of("password", "wrong"), request, session))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }

    @Test
    void successfulLoginRotatesTheExistingSession() {
        var request = new MockHttpServletRequest();
        var session = request.getSession();
        String oldId = session.getId();
        session.setAttribute("keep", "value");
        auth.login(Map.of("password", "secret"), request, session);
        assertThat(session.getId()).isNotEqualTo(oldId);
        assertThat(session.getAttribute("keep")).isEqualTo("value");
        assertThat(auth.isAdmin(request, session)).isTrue();
        auth.logout(request, session);
        assertThat(auth.isAdmin(request, session)).isFalse();
    }

    @Test
    void successfulLoginClearsPreviousFailureCount() {
        ReflectionTestUtils.setField(auth, "adminPassword", "plain-secret");
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.55");
        for (int i = 0; i < 4; i++) assertThat(rejectedLogin(request)).isEqualTo(401);
        assertThat(auth.login(Map.of("password", "plain-secret"), request, request.getSession()).get("admin")).isEqualTo(true);
        for (int i = 0; i < 5; i++) assertThat(rejectedLogin(request)).isEqualTo(401);
        assertThat(rejectedLogin(request)).isEqualTo(429);
    }

    @Test
    void concurrentAttemptsShareTheLimitDespiteForwardedHeaders() throws Exception {
        ReflectionTestUtils.setField(auth, "adminPassword", "plain-secret");
        var pool = Executors.newFixedThreadPool(12);
        var start = new CountDownLatch(1);
        try {
            var results = new ArrayList<Future<Integer>>();
            for (int i = 0; i < 12; i++) {
                String forwarded = "192.0.2." + (i + 1);
                results.add(pool.submit(() -> {
                    var request = new MockHttpServletRequest();
                    request.setRemoteAddr("203.0.113.10");
                    request.addHeader("X-Forwarded-For", forwarded);
                    start.await();
                    try {
                        auth.login(Map.of("password", "wrong"), request, request.getSession());
                        return 200;
                    } catch (ResponseStatusException rejected) {
                        return rejected.getStatusCode().value();
                    }
                }));
            }
            start.countDown();
            int failures = 0;
            for (var result : results) {
                int code = result.get(5, TimeUnit.SECONDS);
                assertThat(code).isIn(401, 429);
                if (code == 401) failures++;
            }
            assertThat(failures).isEqualTo(5);
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void capsTrackedClientsAndEvictsTheOldestWindow() {
        ReflectionTestUtils.setField(auth, "adminPassword", "plain-secret");
        var request = new MockHttpServletRequest();
        request.setRemoteAddr("198.51.100.1");
        for (int i = 0; i < 5; i++) assertThat(rejectedLogin(request)).isEqualTo(401);
        assertThat(rejectedLogin(request)).isEqualTo(429);
        for (int i = 0; i < 10_000; i++) {
            request.setRemoteAddr("10.1." + i / 256 + "." + i % 256);
            assertThat(rejectedLogin(request)).isEqualTo(401);
        }
        Object limiter = ReflectionTestUtils.getField(auth, "loginAttempts");
        var windows = (Map<?, ?>) ReflectionTestUtils.getField(limiter, "windows");
        assertThat(windows).hasSize(10_000);
        request.setRemoteAddr("198.51.100.1");
        assertThat(rejectedLogin(request)).isEqualTo(401);
    }

    private int rejectedLogin(MockHttpServletRequest request) {
        try {
            auth.login(Map.of("password", "wrong"), request, request.getSession());
            return 200;
        } catch (ResponseStatusException rejected) {
            return rejected.getStatusCode().value();
        }
    }

    @Test
    void tokenHeaderAloneDoesNotGrantAdmin() {
        MockHttpSession session = new MockHttpSession();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-About-Admin-Token", "a1.ignored");
        assertThat(auth.isAdmin(request, session)).isFalse();
    }
}
