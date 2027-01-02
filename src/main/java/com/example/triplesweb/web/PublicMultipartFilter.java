package com.example.triplesweb.web;

import com.example.triplesweb.service.AboutAdminAuth;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

public final class PublicMultipartFilter extends OncePerRequestFilter {
    private final AboutAdminAuth adminAuth;

    public PublicMultipartFilter(AboutAdminAuth adminAuth) {
        this.adminAuth = adminAuth;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (isMultipartContentType(request.getContentType())) return false;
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
        if (adminAuth.isAdmin(request, request.getSession(false))) {
            chain.doFilter(request, response);
            return;
        }
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("text/plain;charset=UTF-8");
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
        response.getWriter().write("파일 업로드는 관리자만 할 수 있습니다. 페이지를 새로고침한 뒤 다시 시도해 주세요.");
    }
}
