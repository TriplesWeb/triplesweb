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
import org.springframework.util.unit.DataSize;

import java.time.Duration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({SessionProperties.class, SecurityProperties.class})
public class PublicMultipartConfiguration {
    @Bean
    FilterRegistrationBean<PublicMultipartFilter> publicMultipartFilter(
            AboutAdminAuth adminAuth, SessionProperties session, SecurityProperties security,
            @Value("${upload.public.max-request-size:110MB}") DataSize requestSize,
            @Value("${upload.public.rate-window:10m}") Duration window,
            @Value("${upload.public.requests-per-window:60}") int requestLimit,
            @Value("${upload.public.max-bytes-per-window:1GB}") DataSize windowSize,
            @Value("${upload.public.max-tracked-clients:4096}") int maxClients,
            @Value("${objekt.download.trusted-proxy-cidrs:}") String trustedProxies,
            @Value("${objekt.download.client-ip-header:X-Real-IP}") String clientIpHeader) {
        int sessionOrder = session.getServlet().getFilterOrder();
        if ((long) sessionOrder + 1 >= security.getFilter().getOrder()) {
            throw new IllegalStateException("Public multipart filter requires an order between Spring Session and Security");
        }
        // The proxy must overwrite a dedicated client header. X-Forwarded-For may retain client-supplied values.
        String header = clientIpHeader == null ? "" : clientIpHeader.strip();
        String uploadIpHeader = "X-Forwarded-For".equalsIgnoreCase(header) ? "" : header;
        var addresses = new TrustedProxyClientAddress(trustedProxies, uploadIpHeader);
        var filter = new PublicMultipartFilter(adminAuth, addresses, requestSize.toBytes(),
                window, requestLimit, windowSize.toBytes(), maxClients, System::nanoTime);
        var registration = new FilterRegistrationBean<>(filter);
        registration.setOrder(sessionOrder + 1);
        return registration;
    }
}
