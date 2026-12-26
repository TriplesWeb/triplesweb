package com.example.triplesweb.config;

import jakarta.servlet.MultipartConfigElement;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.boot.autoconfigure.ImportAutoConfiguration;
import org.springframework.boot.autoconfigure.web.embedded.EmbeddedWebServerFactoryCustomizerAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.MultipartAutoConfiguration;
import org.springframework.boot.autoconfigure.web.servlet.ServletWebServerFactoryAutoConfiguration;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.boot.web.servlet.ServletRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(classes = TomcatMultipartLimitsTest.Probe.class,
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = "server.address=127.0.0.1")
class TomcatMultipartLimitsTest {
    private static final String BOUNDARY = "tomcat-multipart-test-boundary";
    private static final String UPLOAD_PATH = "/multipart-probe";
    private static final String LONG_FILENAME = "한".repeat(180) + ".jpg";

    @LocalServerPort
    int port;

    @ParameterizedTest
    @CsvSource({"52, false", "1, true", "52, true"})
    void parsesManyPartsAndLongFilenameHeaders(int partCount, boolean longFilename)
            throws IOException, InterruptedException {
        var body = new StringBuilder();
        for (int part = 0; part < partCount; part++) {
            String filename = part == 0 && longFilename ? LONG_FILENAME : "image.jpg";
            body.append("--").append(BOUNDARY).append("\r\n")
                    .append("Content-Disposition: form-data; name=\"file\"; filename=\"")
                    .append(filename).append("\"\r\n")
                    .append("Content-Type: image/jpeg\r\n\r\n").append("data\r\n");
        }
        body.append("--").append(BOUNDARY).append("--\r\n");
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + UPLOAD_PATH))
                .timeout(Duration.ofSeconds(10))
                .header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
                .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                .build();
        var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).isEqualTo(200);
        assertThat(response.body()).isEqualTo(Integer.toString(partCount));
    }

    @TestComponent
    @Configuration(proxyBeanMethods = false)
    @ImportAutoConfiguration({ServletWebServerFactoryAutoConfiguration.class,
            EmbeddedWebServerFactoryCustomizerAutoConfiguration.class, MultipartAutoConfiguration.class})
    static class Probe {
        @Bean
        ServletRegistrationBean<HttpServlet> multipartProbe(MultipartConfigElement multipartConfig) {
            var servlet = new HttpServlet() {
                @Override
                protected void doPost(HttpServletRequest request, HttpServletResponse response)
                        throws ServletException, IOException {
                    response.getWriter().print(request.getParts().size());
                }
            };
            var registration = new ServletRegistrationBean<HttpServlet>(servlet, UPLOAD_PATH);
            registration.setMultipartConfig(multipartConfig);
            return registration;
        }
    }
}
