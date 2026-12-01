package com.example.triplesweb;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.csrf.CsrfTokenRequestHandler;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.util.StringUtils;

import java.util.function.Supplier;

/**
 * 공개 읽기는 허용. 상태 변경 요청은 CSRF(쿠키 + X-XSRF-TOKEN 헤더)로 보호.
 * About 관리자 권한은 HttpOnly 세션으로 판별한다.
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    /** 정적 리소스·업로드 이미지(GET/HEAD): 공유 캐시 대상이므로 XSRF-TOKEN·JSESSIONID 쿠키를 만들지 않는다. */
    private static final String[] STATIC_PATTERNS = {
            "/css/**", "/js/**", "/fonts/**", "/images/**", "/uploads/**",
            "/favicon.ico", "/favicon.png", "/favicon.svg", "/apple-touch-icon.png"
    };

    @Bean
    @Order(1)
    public SecurityFilterChain staticResourceFilterChain(HttpSecurity http) throws Exception {
        RequestMatcher[] matchers = new RequestMatcher[STATIC_PATTERNS.length * 2];
        for (int i = 0; i < STATIC_PATTERNS.length; i++) {
            matchers[i * 2] = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.GET, STATIC_PATTERNS[i]);
            matchers[i * 2 + 1] = PathPatternRequestMatcher.withDefaults().matcher(HttpMethod.HEAD, STATIC_PATTERNS[i]);
        }
        http
                .securityMatcher(new OrRequestMatcher(matchers))
                .csrf(csrf -> csrf.disable())
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))
                .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(rc -> rc.disable())
                .securityContext(sc -> sc.disable())
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .formLogin(login -> login.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable());
        return http.build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain filterChain(HttpSecurity http, @Value("${app.csrf.cookie-name:XSRF-TOKEN}") String cookieName) throws Exception {
        CookieCsrfTokenRepository tokenRepository = CookieCsrfTokenRepository.withHttpOnlyFalse();
        tokenRepository.setCookieName(cookieName);
        http
                .csrf(csrf -> csrf
                        .csrfTokenRepository(tokenRepository)
                        .csrfTokenRequestHandler(new SpaCsrfTokenRequestHandler()))
                .headers(h -> h.frameOptions(f -> f.sameOrigin()))
                .authorizeHttpRequests(auth -> auth.anyRequest().permitAll())
                .formLogin(login -> login.disable())
                .httpBasic(basic -> basic.disable())
                .logout(logout -> logout.disable());
        return http.build();
    }

    /**
     * SPA fetch가 쿠키의 raw 토큰을 X-XSRF-TOKEN으로 보내도 검증되도록 한다.
     * @see <a href="https://docs.spring.io/spring-security/reference/servlet/exploits/csrf.html#csrf-integration-javascript">Spring Security CSRF JS</a>
     */
    static final class SpaCsrfTokenRequestHandler implements CsrfTokenRequestHandler {
        private final CsrfTokenRequestHandler plain = new CsrfTokenRequestAttributeHandler();
        private final CsrfTokenRequestHandler xor = new XorCsrfTokenRequestAttributeHandler();

        @Override
        public void handle(HttpServletRequest request, HttpServletResponse response,
                           Supplier<CsrfToken> csrfToken) {
            this.xor.handle(request, response, csrfToken);
            csrfToken.get();
        }

        @Override
        public String resolveCsrfTokenValue(HttpServletRequest request, CsrfToken csrfToken) {
            String headerValue = request.getHeader(csrfToken.getHeaderName());
            return (StringUtils.hasText(headerValue) ? this.plain : this.xor)
                    .resolveCsrfTokenValue(request, csrfToken);
        }
    }
}
