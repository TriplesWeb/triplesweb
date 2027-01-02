package com.example.triplesweb.config;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.web.PublicMultipartFilter;
import com.example.triplesweb.web.TrustedProxyClientAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.security.SecurityProperties;
import org.springframework.boot.autoconfigure.session.SessionProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.servlet.HandlerExceptionResolver;
import org.springframework.web.servlet.ModelAndView;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.List;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({SessionProperties.class, SecurityProperties.class})
public class PublicMultipartConfiguration {
    @Bean
    WebMvcConfigurer publicMultipartExceptionConfigurer() {
        return new WebMvcConfigurer() {
            @Override
            public void extendHandlerExceptionResolvers(List<HandlerExceptionResolver> resolvers) {
                // Multipart parsing can fail before MVC selects the controller.
                resolvers.add(0, (request, response, handler, exception) -> {
                    if (!(exception instanceof MultipartException) || !PublicMultipartFilter.isPhotoUploadPath(request)) {
                        return null;
                    }
                    boolean oversized = exception instanceof MaxUploadSizeExceededException;
                    response.setStatus(oversized ? 413 : 400);
                    response.setContentType("text/plain;charset=UTF-8");
                    response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
                    try {
                        response.getWriter().write(oversized ? "사진 요청 크기가 너무 큽니다." : "사진 업로드 요청을 읽을 수 없습니다.");
                    } catch (java.io.IOException ex) {
                        throw new UncheckedIOException(ex);
                    }
                    return new ModelAndView();
                });
            }
        };
    }

    @Bean
    FilterRegistrationBean<PublicMultipartFilter> publicMultipartFilter(
            AboutAdminAuth adminAuth, SessionProperties session, SecurityProperties security,
            TrustedProxyClientAddress addresses,
            @Value("${upload.public.enabled:true}") boolean enabled,
            @Value("${upload.public.max-request-size:6MB}") DataSize maxRequest,
            @Value("${upload.public.rate-window:10m}") Duration window,
            @Value("${upload.public.requests-per-window:20}") int requestLimit) {
        int sessionOrder = session.getServlet().getFilterOrder();
        if ((long) sessionOrder + 1 >= security.getFilter().getOrder()) {
            throw new IllegalStateException("Public multipart filter requires an order between Spring Session and Security");
        }
        var registration = new FilterRegistrationBean<>(new PublicMultipartFilter(
                adminAuth, addresses, enabled, maxRequest.toBytes(), window, requestLimit, 4096, System::nanoTime));
        registration.setOrder(sessionOrder + 1);
        return registration;
    }
}
