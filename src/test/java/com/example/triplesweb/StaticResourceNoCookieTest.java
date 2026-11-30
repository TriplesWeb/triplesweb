package com.example.triplesweb;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@org.springframework.test.context.ActiveProfiles("test")
class StaticResourceNoCookieTest {
    @Autowired MockMvc mvc;

    @Test void staticPathsHaveNoSetCookie() throws Exception {
        for (String path : new String[]{"/css/site.css", "/js/site.js", "/images/banner1.jpg", "/favicon.ico", "/favicon.svg"}) {
            MvcResult r = mvc.perform(get(path)).andReturn();
            assertThat(r.getResponse().getHeaders("Set-Cookie")).as(path).isEmpty();
            assertThat(r.getRequest().getSession(false)).as(path).isNull();
        }
    }

    @Test void htmlPageIssuesXsrfToken() throws Exception {
        MvcResult r = mvc.perform(get("/")).andReturn();
        assertThat(r.getResponse().getHeaders("Set-Cookie")).anyMatch(c -> c.startsWith("XSRF-TOKEN="));
    }

    @Test void postWithoutCsrfStillForbidden() throws Exception {
        mvc.perform(post("/api/article/trade/uploadFile")).andExpect(status().isForbidden());
    }
}
