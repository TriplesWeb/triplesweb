package com.example.triplesweb.config;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.web.PublicMultipartFilter;
import org.springframework.boot.autoconfigure.security.SecurityProperties;
import org.springframework.boot.autoconfigure.session.SessionProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties({SessionProperties.class, SecurityProperties.class})
public class PublicMultipartConfiguration {
    @Bean
    FilterRegistrationBean<PublicMultipartFilter> publicMultipartFilter(
            AboutAdminAuth adminAuth, SessionProperties session, SecurityProperties security) {
        int sessionOrder = session.getServlet().getFilterOrder();
        if ((long) sessionOrder + 1 >= security.getFilter().getOrder()) {
            throw new IllegalStateException("Public multipart filter requires an order between Spring Session and Security");
        }
        var registration = new FilterRegistrationBean<>(new PublicMultipartFilter(adminAuth));
        registration.setOrder(sessionOrder + 1);
        return registration;
    }
}
