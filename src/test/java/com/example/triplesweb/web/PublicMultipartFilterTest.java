package com.example.triplesweb.web;

import com.example.triplesweb.service.AboutAdminAuth;
import jakarta.servlet.ServletInputStream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class PublicMultipartFilterTest {
    private final PublicMultipartFilter filter = new PublicMultipartFilter(new AboutAdminAuth(null));

    @ParameterizedTest
    @CsvSource({"/cosmo/trade/new,multipart/form-data", "/schedule,'  MuLtIpArT/mixed'", "/,multipart/related"})
    void rejectsBeforeReadingBody(String path, String type) throws Exception {
        var request = new MockHttpServletRequest("POST", path) {
            @Override public ServletInputStream getInputStream() { throw new AssertionError("Unexpected body access"); }
            @Override public String getParameter(String name) { throw new AssertionError("Unexpected parameter access"); }
        };
        request.setContentType(type);
        var response = new MockHttpServletResponse();
        var chain = new MockFilterChain();
        filter.doFilter(request, response, chain);

        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentType()).isEqualTo("text/plain;charset=UTF-8");
        assertThat(response.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(chain.getRequest()).isNull();
        assertThat(request.getSession(false)).isNull();
    }

    @Test
    void passesAdminAndOrdinaryForms() throws Exception {
        var admin = new MockHttpServletRequest("POST", "/");
        admin.setContentType("multipart/form-data");
        admin.getSession().setAttribute(AboutAdminAuth.SESSION_ADMIN, true);
        var form = new MockHttpServletRequest("POST", "/");
        form.setContentType("application/x-www-form-urlencoded");
        for (var request : new MockHttpServletRequest[]{admin, form}) {
            var chain = new MockFilterChain();
            filter.doFilter(request, new MockHttpServletResponse(), chain);
            assertThat(chain.getRequest()).isSameAs(request);
        }
        assertThat(form.getSession(false)).isNull();
    }

    @Test
    void rejectsDuplicateMultipartHeaderAndOtherMethodsBeforeReadingBody() throws Exception {
        var duplicate = new MockHttpServletRequest("POST", "/cosmo/trade/new") {
            @Override public ServletInputStream getInputStream() { throw new AssertionError("Unexpected body access"); }
        };
        duplicate.addHeader("Content-Type", "application/x-www-form-urlencoded");
        duplicate.addHeader("Content-Type", "multipart/form-data; boundary=x");
        var put = new MockHttpServletRequest("PUT", "/api/about/albums/1") {
            @Override public ServletInputStream getInputStream() { throw new AssertionError("Unexpected body access"); }
        };
        put.setContentType("multipart/form-data; boundary=x");

        for (var request : new MockHttpServletRequest[]{duplicate, put}) {
            var response = new MockHttpServletResponse();
            var chain = new MockFilterChain();
            filter.doFilter(request, response, chain);
            assertThat(response.getStatus()).isEqualTo(403);
            assertThat(chain.getRequest()).isNull();
        }
    }
}
