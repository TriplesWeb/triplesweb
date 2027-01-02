package com.example.triplesweb.web;

import com.example.triplesweb.service.AboutAdminAuth;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletRequestWrapper;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Duration;
import java.util.Collections;
import java.util.function.LongSupplier;

public final class PublicMultipartFilter extends OncePerRequestFilter {
    private final AboutAdminAuth adminAuth;
    private final TrustedProxyClientAddress addresses;
    private final boolean enabled;
    private final long maxRequestBytes;
    private final FixedWindowRateLimiter limiter;

    public PublicMultipartFilter(AboutAdminAuth adminAuth, TrustedProxyClientAddress addresses,
                                 boolean enabled, long maxRequestBytes, Duration window,
                                 int requestLimit, int maxClients, LongSupplier clock) {
        this.adminAuth = adminAuth;
        this.addresses = addresses;
        this.enabled = enabled;
        this.maxRequestBytes = maxRequestBytes;
        this.limiter = new FixedWindowRateLimiter(window, requestLimit, maxClients, clock);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        String base = (contextPath == null ? "" : contextPath) + "/api/cosmo/";
        if ((base + "trade/videos").equals(uri) || (base + "sell/videos").equals(uri)
                || isPhotoUploadPath(request) || isMultipartContentType(request.getContentType())) return false;
        var headers = request.getHeaders(HttpHeaders.CONTENT_TYPE);
        while (headers != null && headers.hasMoreElements()) {
            if (isMultipartContentType(headers.nextElement())) return false;
        }
        return true;
    }

    private static boolean isMultipartContentType(String contentType) {
        return contentType != null && contentType.stripLeading().regionMatches(true, 0, "multipart/", 0, 10);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        boolean publicRoute = isPhotoUploadPath(request);
        if (adminAuth.isAdmin(request, request.getSession(false))) {
            chain.doFilter(request, response);
            return;
        }
        if (publicRoute && !enabled) {
            reject(response, 403, "사진 첨부가 꺼져 있습니다.");
            return;
        }
        if (!publicRoute || !"POST".equals(request.getMethod()) || !hasOneFormContentType(request)) {
            reject(response, 403, "파일 업로드는 관리자만 할 수 있습니다. 페이지를 새로고침한 뒤 다시 시도해 주세요.");
            return;
        }
        long length = request.getContentLengthLong();
        var contentLengths = Collections.list(request.getHeaders(HttpHeaders.CONTENT_LENGTH));
        if (hasHeader(request, HttpHeaders.TRANSFER_ENCODING)) {
            reject(response, !contentLengths.isEmpty() || length >= 0 ? 400 : 411, "요청 크기를 확인할 수 없습니다.");
            return;
        }
        if (contentLengths.size() > 1) {
            reject(response, 400, "요청 크기를 확인할 수 없습니다.");
            return;
        }
        if (contentLengths.size() == 1) {
            String raw = contentLengths.get(0).strip();
            if (!raw.matches("[0-9]+")) {
                reject(response, 400, "요청 크기를 확인할 수 없습니다.");
                return;
            }
            try {
                length = Long.parseLong(raw);
            } catch (NumberFormatException overflow) {
                reject(response, 413, "사진 요청 크기가 너무 큽니다.");
                return;
            }
        }
        if (length < 0) {
            reject(response, 411, "요청 크기를 확인할 수 없습니다.");
            return;
        }
        if (length > maxRequestBytes) {
            reject(response, 413, "사진 요청 크기가 너무 큽니다.");
            return;
        }
        long retryAfter = limiter.reserve(ArticleWriteInterceptor.rateKey(addresses.clientAddress(request)));
        if (retryAfter > 0) {
            response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(retryAfter));
            reject(response, 429, "사진 요청이 너무 많습니다. 잠시 후 다시 시도해 주세요.");
            return;
        }
        chain.doFilter(request, response);
    }

    public static boolean isPhotoUploadPath(HttpServletRequest request) {
        if (!matchesPhotoUploadPath(request)) return false;
        ServletRequest inner = request;
        while (inner instanceof ServletRequestWrapper wrapper) inner = wrapper.getRequest();
        return !(inner instanceof HttpServletRequest original) || matchesPhotoUploadPath(original);
    }

    private static boolean matchesPhotoUploadPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        if (uri == null) return false;
        String contextPath = request.getContextPath();
        String base = (contextPath == null ? "" : contextPath) + "/api/cosmo/";
        return uri.equals(base + "trade/files") || uri.equals(base + "sell/files");
    }

    private static boolean hasHeader(HttpServletRequest request, String name) {
        var values = request.getHeaders(name);
        return values != null && values.hasMoreElements();
    }

    private static boolean hasOneFormContentType(HttpServletRequest request) {
        var values = Collections.list(request.getHeaders(HttpHeaders.CONTENT_TYPE));
        if (values.size() != 1) return false;
        try {
            MediaType type = MediaType.parseMediaType(values.get(0));
            return MediaType.MULTIPART_FORM_DATA.equalsTypeAndSubtype(type);
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    private static void reject(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("text/plain;charset=UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.getWriter().write(message);
    }
}
