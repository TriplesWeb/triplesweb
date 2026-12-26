package com.example.triplesweb.web;

import com.example.triplesweb.service.AboutAdminAuth;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.function.LongSupplier;

import static java.util.concurrent.TimeUnit.NANOSECONDS;

public final class PublicMultipartFilter extends OncePerRequestFilter {
    private final AboutAdminAuth adminAuth;
    private final TrustedProxyClientAddress addresses;
    private final long requestBytes;
    private final long windowNanos;
    private final int requestLimit;
    private final long windowBytes;
    private final int maxClients;
    private final LongSupplier clock;
    private final LinkedHashMap<String, Window> windows = new LinkedHashMap<>();

    public PublicMultipartFilter(AboutAdminAuth adminAuth, TrustedProxyClientAddress addresses,
                                 long requestBytes, Duration window, int requestLimit,
                                 long windowBytes, int maxClients, LongSupplier clock) {
        if (requestBytes <= 0 || window.isZero() || window.isNegative() || requestLimit <= 0
                || windowBytes <= 0 || maxClients <= 0) {
            throw new IllegalArgumentException("Public multipart limits must be positive");
        }
        this.adminAuth = adminAuth;
        this.addresses = addresses;
        this.requestBytes = requestBytes;
        this.windowNanos = window.toNanos();
        this.requestLimit = requestLimit;
        this.windowBytes = windowBytes;
        this.maxClients = maxClients;
        this.clock = clock;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String contentType = request.getContentType();
        return contentType == null || !contentType.stripLeading().regionMatches(true, 0, "multipart/", 0, 10);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        if (adminAuth.isAdmin(request, request.getSession(false))) {
            chain.doFilter(request, response);
            return;
        }
        long length = request.getContentLengthLong();
        if (length < 0) {
            reject(response, 411, "업로드 요청의 크기를 확인할 수 없습니다.");
            return;
        }
        if (length > requestBytes) {
            reject(response, 413, "업로드 요청의 크기 한도를 초과했습니다.");
            return;
        }
        long retryAfter = reserve(addresses.clientAddress(request), length);
        if (retryAfter > 0) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter));
            reject(response, 429, "업로드 한도를 초과했습니다. 잠시 후 다시 시도해 주세요.");
            return;
        }
        chain.doFilter(request, response);
    }

    private synchronized long reserve(String address, long length) {
        long now = clock.getAsLong();
        var oldest = windows.values().iterator();
        while (oldest.hasNext()) {
            if (now - oldest.next().started >= windowNanos) {
                oldest.remove();
            } else {
                break;
            }
        }
        Window window = windows.get(address);
        if (window == null) {
            if (length > windowBytes) return retrySeconds(windowNanos);
            if (windows.size() >= maxClients) {
                return retrySeconds(windowNanos - (now - windows.values().iterator().next().started));
            }
            window = new Window(now);
            windows.put(address, window);
        }
        if (window.count == requestLimit || length > windowBytes - window.bytes) {
            return retrySeconds(windowNanos - (now - window.started));
        }
        window.count++;
        window.bytes += length;
        return 0;
    }

    private static long retrySeconds(long nanos) {
        return NANOSECONDS.toSeconds(nanos - 1) + 1;
    }

    private static void reject(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("text/plain;charset=UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.getWriter().write(message);
    }

    private static final class Window {
        private final long started;
        private int count;
        private long bytes;

        private Window(long started) {
            this.started = started;
        }
    }
}
