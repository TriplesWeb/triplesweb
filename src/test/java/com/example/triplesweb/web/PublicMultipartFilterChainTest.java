package com.example.triplesweb.web;

import com.example.triplesweb.service.AboutAdminAuth;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "upload.public.max-request-size=8B",
        "upload.public.requests-per-window=1",
        "objekt.download.trusted-proxy-cidrs=172.21.0.1/32"
})
@ActiveProfiles("test")
@AutoConfigureMockMvc
class PublicMultipartFilterChainTest {
    @Autowired MockMvc mvc;
    @Autowired SessionRepository<?> sessions;
    @Value("${server.servlet.session.cookie.name}") String sessionCookie;

    @Test
    void rejectsOversizedRequestsBeforeSecurityChecksCsrf() throws Exception {
        mvc.perform(post("/api/cosmo/trade/files")
                        .with(req -> { req.setRemoteAddr("192.0.2.10"); return req; })
                        .contentType("multipart/form-data").content(new byte[9]))
                .andExpect(status().isPayloadTooLarge());
        mvc.perform(post("/api/cosmo/trade/files")
                        .with(req -> { req.setRemoteAddr("192.0.2.10"); return req; })
                        .contentType("multipart/form-data").content(new byte[8]))
                .andExpect(status().isForbidden());
    }

    @Test
    void ignoresSpoofedForwardedHeadersInRealFilterChain() throws Exception {
        mvc.perform(post("/api/cosmo/trade/files")
                        .with(req -> { req.setRemoteAddr("192.0.2.20"); return req; })
                        .header("X-Forwarded-For", "172.21.0.1")
                        .header("X-Real-IP", "198.51.100.1")
                        .contentType("multipart/form-data").content(new byte[4]))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/cosmo/trade/files")
                        .with(req -> { req.setRemoteAddr("192.0.2.20"); return req; })
                        .header("X-Forwarded-For", "172.21.0.1")
                        .header("X-Real-IP", "198.51.100.2")
                        .contentType("multipart/form-data").content(new byte[4]))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    void recognizesAdminFromSpringSessionBeforeSecurityChecksCsrf() throws Exception {
        verifyAdminSession(sessions);
    }

    private <S extends Session> void verifyAdminSession(SessionRepository<S> repository) throws Exception {
        S session = repository.createSession();
        session.setAttribute(AboutAdminAuth.SESSION_ADMIN, true);
        repository.save(session);
        String id = Base64.getEncoder().encodeToString(session.getId().getBytes(StandardCharsets.UTF_8));
        try {
            mvc.perform(post("/api/cosmo/trade/files").cookie(new Cookie(sessionCookie, id))
                            .contentType("multipart/form-data").content(new byte[9]))
                    .andExpect(status().isForbidden());
        } finally {
            repository.deleteById(session.getId());
        }
    }
}
