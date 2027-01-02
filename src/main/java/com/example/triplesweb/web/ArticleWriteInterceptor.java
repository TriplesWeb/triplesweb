package com.example.triplesweb.web;

import com.example.triplesweb.controller.ArticleController;
import com.example.triplesweb.service.AboutAdminAuth;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import java.io.IOException;
import java.net.Inet6Address;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.function.LongSupplier;

import static java.util.concurrent.TimeUnit.NANOSECONDS;

public final class ArticleWriteInterceptor implements HandlerInterceptor {
    private final AboutAdminAuth adminAuth;
    private final TrustedProxyClientAddress addresses;
    private final long windowNanos;
    private final int requestLimit;
    private final int maxClients;
    private final LongSupplier clock;
    private final LinkedHashMap<String, Window> windows = new LinkedHashMap<>();

    public ArticleWriteInterceptor(AboutAdminAuth adminAuth, TrustedProxyClientAddress addresses,
                                   Duration window, int requestLimit, int maxClients, LongSupplier clock) {
        if (window == null || window.isZero() || window.isNegative() || requestLimit <= 0 || maxClients <= 0) {
            throw new IllegalArgumentException("Article write limits must be positive");
        }
        this.adminAuth = adminAuth;
        this.addresses = addresses;
        this.windowNanos = window.toNanos();
        this.requestLimit = requestLimit;
        this.maxClients = maxClients;
        this.clock = clock;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
            throws IOException {
        if (!"POST".equalsIgnoreCase(request.getMethod()) || !(handler instanceof HandlerMethod method)
                || !ArticleController.class.isAssignableFrom(method.getBeanType())
                || adminAuth.isAdmin(request, request.getSession(false))) {
            return true;
        }
        long retryAfter = reserve(rateKey(addresses.clientAddress(request)));
        if (retryAfter == 0) return true;

        response.setStatus(429);
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter));
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.setContentType("text/plain;charset=UTF-8");
        response.getWriter().write("게시글 요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.");
        return false;
    }

    static String rateKey(String address) {
        if (address == null) return "unknown";
        String literal = address.strip();
        if (literal.isEmpty()) return "unknown";
        if (literal.startsWith("[") && literal.endsWith("]") && literal.length() > 2) {
            literal = literal.substring(1, literal.length() - 1);
        }
        int scope = literal.indexOf('%');
        if (scope >= 0 && literal.indexOf(':') >= 0) {
            literal = literal.substring(0, scope);
        }
        var ip = TrustedProxyClientAddress.parseIp(literal);
        if (ip instanceof Inet6Address) {
            return HexFormat.of().formatHex(ip.getAddress(), 0, 8) + "/64";
        }
        return ip == null ? literal : ip.getHostAddress();
    }

    private synchronized long reserve(String key) {
        long now = clock.getAsLong();
        var oldest = windows.values().iterator();
        while (oldest.hasNext() && now - oldest.next().started >= windowNanos) {
            oldest.remove();
        }
        Window window = windows.get(key);
        if (window == null) {
            if (windows.size() >= maxClients) {
                var first = windows.keySet().iterator();
                first.next();
                first.remove();
            }
            window = new Window(now);
            windows.put(key, window);
        }
        if (window.count >= requestLimit) {
            return NANOSECONDS.toSeconds(windowNanos - (now - window.started) - 1) + 1;
        }
        window.count++;
        return 0;
    }

    private static final class Window {
        private final long started;
        private int count;

        private Window(long started) {
            this.started = started;
        }
    }
}
