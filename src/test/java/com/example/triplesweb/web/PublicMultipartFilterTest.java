package com.example.triplesweb.web;

import com.example.triplesweb.service.AboutAdminAuth;
import jakarta.servlet.ServletInputStream;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Duration;
import java.util.Collections;
import java.util.Enumeration;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PublicMultipartFilterTest {
    private final PublicMultipartFilter filter = makeFilter(true, 20);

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
        var form = new MockHttpServletRequest("POST", "/cosmo/trade/new") {
            @Override public ServletInputStream getInputStream() { throw new AssertionError("Unexpected body access"); }
        };
        form.setContentType("application/x-www-form-urlencoded");
        var duplicate = withDuplicateContentType(form);
        var put = new MockHttpServletRequest("PUT", "/api/about/albums/1") {
            @Override public ServletInputStream getInputStream() { throw new AssertionError("Unexpected body access"); }
        };
        put.setContentType("multipart/form-data; boundary=x");

        for (var request : List.of(duplicate, put)) {
            var response = new MockHttpServletResponse();
            var chain = new MockFilterChain();
            filter.doFilter(request, response, chain);
            assertThat(response.getStatus()).isEqualTo(403);
            assertThat(chain.getRequest()).isNull();
        }
    }

    private PublicMultipartFilter makeFilter(boolean enabled, int limit) {
        return new PublicMultipartFilter(new AboutAdminAuth(null), new TrustedProxyClientAddress("", "X-Real-IP"),
                enabled, 6 * 1024 * 1024, Duration.ofMinutes(10), limit, 4096, () -> 0);
    }

    @ParameterizedTest
    @CsvSource({
            "POST,/api/cosmo/trade/files,200", "POST,/api/cosmo/sell/files,200",
            "POST,/api/cosmo/trade/files/,403", "POST,/api/cosmo/trade/files;x,403",
            "POST,/api/cosmo/%74rade/files,403", "POST,/api/cosmo/Trade/files,403",
            "POST,/api/article/trade/uploadFile,403", "PUT,/api/cosmo/trade/files,403"
    })
    void admitsOnlyLiteralPostRoutes(String method, String path, int status) throws Exception {
        var request = upload(method, path, 200);
        assertThat(send(filter, request).getStatus()).isEqualTo(status);
    }

    @Test
    void checksLengthTypeAndSwitch() throws Exception {
        String path = "/api/cosmo/trade/files";
        assertThat(send(filter, upload("POST", path, -1)).getStatus()).isEqualTo(411);
        assertThat(send(filter, upload("POST", path, 6 * 1024 * 1024 + 1)).getStatus()).isEqualTo(413);
        var duplicate = withDuplicateContentType(upload("POST", path, 100));
        assertThat(send(filter, duplicate).getStatus()).isEqualTo(403);
        var mixed = upload("POST", path, 100);
        mixed.setContentType("multipart/mixed; boundary=x");
        assertThat(send(filter, mixed).getStatus()).isEqualTo(403);
        var admin = upload("POST", path, -1);
        admin.getSession().setAttribute(AboutAdminAuth.SESSION_ADMIN, true);
        var disabled = makeFilter(false, 20);
        assertThat(send(disabled, admin).getStatus()).isEqualTo(403);
        assertThat(send(disabled, upload("POST", path, 100)).getStatus()).isEqualTo(403);
        assertThat(send(filter, admin).getStatus()).isEqualTo(200);
    }

    @Test
    void sharesLimitAcrossBoardsAndIpv6SubnetButIgnoresForwardedHeader() throws Exception {
        var limited = makeFilter(true, 1);
        var trade = upload("POST", "/api/cosmo/trade/files", 100);
        trade.setRemoteAddr("2001:db8:abcd::1");
        trade.addHeader("X-Forwarded-For", "198.51.100.1");
        assertThat(send(limited, trade).getStatus()).isEqualTo(200);
        var sell = upload("POST", "/api/cosmo/sell/files", 100);
        sell.setRemoteAddr("2001:db8:abcd::2");
        sell.addHeader("X-Forwarded-For", "198.51.100.2");
        var rejected = send(limited, sell);
        assertThat(rejected.getStatus()).isEqualTo(429);
        assertThat(rejected.getHeader("Retry-After")).isEqualTo("600");
        assertThat(rejected.getHeader("Cache-Control")).isEqualTo("no-store");
        assertThat(rejected.getContentType()).isEqualTo("text/plain;charset=UTF-8");
        sell.setRemoteAddr("2001:db8:abcd:1::2");
        assertThat(send(limited, sell).getStatus()).isEqualTo(200);
    }

    @Test
    void rejectsChunkedConflictingLengthsMethodOverrideAndContextMismatch() throws Exception {
        String path = "/api/cosmo/trade/files";
        var chunkedWithLength = upload("POST", path, 100);
        chunkedWithLength.addHeader("Content-Length", "100");
        chunkedWithLength.addHeader("Transfer-Encoding", "chunked");
        var chunkedResp = send(filter, chunkedWithLength);
        assertThat(chunkedResp.getStatus()).isEqualTo(400);
        assertThat(chunkedResp.getHeader("Cache-Control")).isEqualTo("no-store");

        var chunkedOnly = upload("POST", path, -1);
        chunkedOnly.addHeader("Transfer-Encoding", "chunked");
        assertThat(send(filter, chunkedOnly).getStatus()).isEqualTo(411);

        var duplicateLength = upload("POST", path, 100);
        duplicateLength.addHeader("Content-Length", "100");
        duplicateLength.addHeader("Content-Length", "99999999");
        assertThat(send(filter, duplicateLength).getStatus()).isEqualTo(400);

        var commaLength = upload("POST", path, 100);
        commaLength.addHeader("Content-Length", "100, 99999999");
        assertThat(send(filter, commaLength).getStatus()).isEqualTo(400);

        var methodOverride = upload("PUT", path, 100);
        methodOverride.addHeader("X-HTTP-Method-Override", "POST");
        assertThat(send(filter, methodOverride).getStatus()).isEqualTo(403);

        var wrongContext = upload("POST", path, 100);
        wrongContext.setContextPath("/other");
        assertThat(send(filter, wrongContext).getStatus()).isEqualTo(403);

        var inner = upload("POST", "/api/about/albums/1", 100);
        var spoofedWrapper = new HttpServletRequestWrapper(inner) {
            @Override public String getRequestURI() { return "/app/api/cosmo/trade/files"; }
            @Override public String getContextPath() { return "/app"; }
        };
        var wrapperResponse = new MockHttpServletResponse();
        filter.doFilter(spoofedWrapper, wrapperResponse, new MockFilterChain());
        assertThat(wrapperResponse.getStatus()).isEqualTo(403);
    }

    private static MockHttpServletRequest upload(String method, String path, long size) {
        var request = new MockHttpServletRequest(method, "/app" + path) {
            @Override public long getContentLengthLong() { return size; }
            @Override public ServletInputStream getInputStream() { throw new AssertionError("Unexpected body access"); }
            @Override public String getParameter(String name) { throw new AssertionError("Unexpected parameter access"); }
        };
        request.setContextPath("/app");
        request.setContentType("multipart/form-data; boundary=x");
        return request;
    }

    private static HttpServletRequest withDuplicateContentType(MockHttpServletRequest request) {
        return new HttpServletRequestWrapper(request) {
            @Override
            public Enumeration<String> getHeaders(String name) {
                if (HttpHeaders.CONTENT_TYPE.equalsIgnoreCase(name)) {
                    return Collections.enumeration(List.of(request.getContentType(), "multipart/form-data; boundary=x"));
                }
                return super.getHeaders(name);
            }
        };
    }

    private static MockHttpServletResponse send(PublicMultipartFilter filter, HttpServletRequest request)
            throws Exception {
        var response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response;
    }
}
