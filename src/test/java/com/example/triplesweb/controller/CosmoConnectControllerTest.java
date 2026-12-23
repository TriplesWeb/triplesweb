package com.example.triplesweb.controller;

import com.example.triplesweb.config.MustacheConfig;
import com.example.triplesweb.service.AboutAdminAuth;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(controllers = {CosmoConnectController.class, ChemistryApiController.class}, properties = "chemistry.admin.password=test-password")
@AutoConfigureMockMvc(addFilters = false)
@Import({AboutAdminAuth.class, MustacheConfig.class, com.example.triplesweb.config.PasswordConfig.class})
class CosmoConnectControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean com.example.triplesweb.service.ChemistryService chemistryService;
    @MockitoBean com.example.triplesweb.service.ChemistryGroupService chemistryGroupService;





    @Test void chemistryLoginAndGravityLogoutShareSession() throws Exception {
        var session = new MockHttpSession();
        mvc.perform(post("/api/about/chemistry/admin/login").session(session)
                .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"test-password\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.admin").value(true))
                .andExpect(jsonPath("$.token").doesNotExist());
        mvc.perform(get("/api/cosmo/gravity/connect/status").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.admin").value(true));
        // 토큰 헤더만으로는 더 이상 인증되지 않는다 (세션 전용).
        mvc.perform(get("/api/cosmo/gravity/connect/status").header("X-About-Admin-Token", "ignored"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.admin").value(false));
        mvc.perform(post("/api/cosmo/gravity/connect/admin-logout").session(session)
                .header("X-Gravity-Connect", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.admin").value(false));
        mvc.perform(get("/api/about/chemistry/admin/status").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.admin").value(false));
    }

    @Test void gravityLoginIsRecognizedByChemistry() throws Exception {
        var session = new MockHttpSession();
        mvc.perform(post("/api/cosmo/gravity/connect/admin-login").session(session).header("X-Gravity-Connect", "1")
                .contentType(MediaType.APPLICATION_JSON).content("{\"password\":\"test-password\"}"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/about/chemistry/admin/status").session(session))
                .andExpect(status().isOk()).andExpect(jsonPath("$.admin").value(true));
    }




    @Test void oldConnectionPageRedirectsAndEmailEndpointsAreRemoved() throws Exception {
        mvc.perform(get("/cosmo/gravity/connect")).andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/cosmo/gravity"));
        mvc.perform(post("/api/cosmo/gravity/connect/email")).andExpect(status().isNotFound());
        mvc.perform(post("/api/cosmo/gravity/connect/verify")).andExpect(status().isNotFound());
    }
}
