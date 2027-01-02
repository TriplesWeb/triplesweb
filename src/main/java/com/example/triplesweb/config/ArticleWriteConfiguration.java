package com.example.triplesweb.config;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.web.ArticleWriteInterceptor;
import com.example.triplesweb.web.TrustedProxyClientAddress;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class ArticleWriteConfiguration {
    @Bean
    TrustedProxyClientAddress articleClientAddress(
            @Value("${objekt.download.trusted-proxy-cidrs:}") String trustedProxies,
            @Value("${objekt.download.client-ip-header:X-Real-IP}") String clientIpHeader) {
        String header = clientIpHeader.strip();
        // The proxy must overwrite a dedicated client header.
        if ("X-Forwarded-For".equalsIgnoreCase(header)) header = "";
        return new TrustedProxyClientAddress(trustedProxies, header);
    }

    @Bean
    WebMvcConfigurer articleWriteConfigurer(
            AboutAdminAuth adminAuth, TrustedProxyClientAddress addresses,
            @Value("${article.write.rate-window:10m}") Duration window,
            @Value("${article.write.requests-per-window:60}") int requestLimit,
            @Value("${article.write.max-tracked-clients:4096}") int maxClients) {
        var interceptor = new ArticleWriteInterceptor(adminAuth, addresses, window, requestLimit, maxClients, System::nanoTime);
        return new WebMvcConfigurer() {
            @Override
            public void addInterceptors(InterceptorRegistry registry) {
                registry.addInterceptor(interceptor);
            }
        };
    }
}
