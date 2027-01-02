package com.example.triplesweb.service;

import com.example.triplesweb.entity.Article;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;
import java.nio.charset.StandardCharsets;

@Component
public class ArticleOwnership {
    private static final String COOKIE = "article_owner";
    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9_-]{42}[AEIMQUYcgkosw048]");
    private final SecureRandom random = new SecureRandom();
    private final boolean secure;

    public ArticleOwnership(@Value("${server.servlet.session.cookie.secure:false}") boolean secure) {
        this.secure = secure;
    }

    public String ensureOwner(HttpServletRequest request, HttpServletResponse response) {
        String token = token(request);
        if (token == null) {
            byte[] bytes = new byte[32];
            random.nextBytes(bytes);
            token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
            response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE, token)
                    .httpOnly(true).sameSite("Lax").path("/").secure(secure)
                    .maxAge(Duration.ofDays(365)).build().toString());
        }
        return hash(token);
    }

    public boolean owns(HttpServletRequest request, Article article) {
        String token = token(request);
        String expected = article.getOwnerHash();
        return token != null && expected != null && MessageDigest.isEqual(
                hash(token).getBytes(StandardCharsets.US_ASCII),
                expected.getBytes(StandardCharsets.US_ASCII));
    }

    private static String token(HttpServletRequest request) {
        var cookies = request.getCookies();
        if (cookies == null) return null;
        for (var cookie : cookies) {
            if (COOKIE.equals(cookie.getName()) && cookie.getValue() != null
                    && TOKEN.matcher(cookie.getValue()).matches()) return cookie.getValue();
        }
        return null;
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.US_ASCII)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
