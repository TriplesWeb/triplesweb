package com.example.triplesweb.service;

import jakarta.servlet.AsyncContext;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.catalina.startup.Tomcat;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.convert.ApplicationConversionService;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.server.ResponseStatusException;

import java.io.BufferedInputStream;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ObjektDownloadServiceTest {
    private static final String TRUSTED_PROXIES = "172.21.0.1/32, 2001:db8:1234::/48";
    private final ApplicationContextRunner downloadContext = new ApplicationContextRunner()
            .withInitializer(context -> context.getBeanFactory()
                    .setConversionService(ApplicationConversionService.getSharedInstance()))
            .withUserConfiguration(ObjektDownloadService.class);
    private static final String VIDEO = "https://cdn.apollo.cafe/mco/triples/card.mp4";
    private static final String IMAGE = "https://resources.cosmo.fans/images/collection-front-image/card.webp";
    private static final byte[] WEBP = "RIFF1234WEBP".getBytes(StandardCharsets.US_ASCII);

    @Test
    void deliversChunkedCosmoImageWithVerifiedTypeAndAttachmentFilename() throws Exception {
        Fixture fixture = new Fixture();
        fixture.returnMedia(200, "application/octet-stream", -1, WEBP);
        fixture.start(IMAGE);
        fixture.run();
        fixture.response.writer.onWritePossible();

        assertThat(fixture.response.bytes.toByteArray()).isEqualTo(WEBP);
        assertThat(fixture.response.getContentType()).isEqualTo("image/webp");
        assertThat(fixture.response.getContentLengthLong()).isEqualTo(WEBP.length);
        assertThat(fixture.response.getHeader("Content-Disposition"))
                .isEqualTo("attachment; filename=\"Cream02-Kaede-504Z-front.webp\"");
        verify(fixture.context).complete();
    }

    @Test
    void rejectsRedirectsAndDeclaredOversizeWithoutReadingTheirBodies() throws IOException {
        for (int status : new int[]{302, 200}) {
            Fixture fixture = new Fixture();
            InputStream body = mock(InputStream.class);
            fixture.returnMedia(status, "video/mp4", ObjektDownloadService.MAX_BYTES + 1, body);
            fixture.start(VIDEO);
            fixture.run();
            assertThat(fixture.response.getStatus()).isEqualTo(502);
            assertThat(fixture.response.writer).isNull();
            verify(body).close();
            verifyNoMoreInteractions(body);
        }
    }

    @Test
    void acceptsUnknownLengthAtCapAndRejectsExcessAndEarlyEof() throws IOException {
        long deadline = System.nanoTime() + Duration.ofSeconds(5).toNanos();
        var body = new byte[]{1, 2, 3, 4};

        assertThat(ObjektDownloadService.stage(new ByteArrayInputStream(body), OutputStream.nullOutputStream(),
                new byte[0], -1, 4, deadline)).isEqualTo(4);
        assertThatThrownBy(() -> ObjektDownloadService.stage(new ByteArrayInputStream(body),
                OutputStream.nullOutputStream(), new byte[0], -1, 3, deadline)).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> ObjektDownloadService.stage(new ByteArrayInputStream(body),
                OutputStream.nullOutputStream(), new byte[0], 5, 6, deadline)).isInstanceOf(EOFException.class);
        assertThatThrownBy(() -> ObjektDownloadService.stage(new ByteArrayInputStream(body),
                OutputStream.nullOutputStream(), new byte[0], -1, 4, System.nanoTime() - 1))
                .isInstanceOf(HttpTimeoutException.class);
    }

    @Test
    void limitsConcurrentTransfersAndReleasesPermitOnTimeout() throws IOException {
        Fixture fixture = new Fixture();
        fixture.start(VIDEO);
        assertThatThrownBy(() -> fixture.start(VIDEO)).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode().value()).isEqualTo(503));

        var listener = ArgumentCaptor.forClass(AsyncListener.class);
        verify(fixture.context).addListener(listener.capture());
        verify(fixture.context).setTimeout(2000L);
        listener.getValue().onTimeout(new AsyncEvent(fixture.context));
        fixture.run();
        assertThat(fixture.response.getStatus()).isEqualTo(502);
        verify(fixture.context).complete();
        assertThatThrownBy(() -> fixture.start(VIDEO)).isInstanceOfSatisfying(ResponseStatusException.class,
                error -> assertThat(error.getStatusCode().value()).isEqualTo(429));
    }

    @Test
    void enforcesAbsoluteTimeoutWhileWaitingForCdnHeaders() throws Exception {
        Fixture fixture = new Fixture(Duration.ofMillis(100));
        var pending = new CompletableFuture<HttpResponse<InputStream>>();
        when(fixture.client.sendAsync(any(), anyBodyHandler())).thenReturn(pending);
        fixture.start(VIDEO);
        fixture.run();

        assertThat(fixture.response.getStatus()).isEqualTo(502);
        assertThat(pending.isCancelled()).isTrue();
        verify(fixture.context).complete();
    }

    @Test
    void servletDeliversStagedBytesAndAbortsStalledTransfers(@TempDir Path directory) throws Exception {
        Fixture fixture = new Fixture();
        fixture.returnMedia(200, "application/octet-stream", -1, WEBP);
        var service = new ObjektDownloadService(1, 3, Duration.ofSeconds(60), Duration.ofSeconds(1),
                TRUSTED_PROXIES, "X-Real-IP", fixture.client);
        var tomcat = new Tomcat();
        tomcat.setBaseDir(directory.toString());
        tomcat.setPort(0);
        tomcat.getConnector().setProperty("address", "127.0.0.1");
        tomcat.getConnector().setProperty("socket.txBufSize", "2048");
        var container = tomcat.addContext("", directory.toString());
        Tomcat.addServlet(container, "download", new HttpServlet() {
            @Override
            protected void doGet(HttpServletRequest request, HttpServletResponse response) {
                try {
                    service.write(IMAGE, "Card", "back", request, response);
                } catch (ResponseStatusException failure) {
                    // Standalone Tomcat has no Spring exception resolver.
                    response.setStatus(failure.getStatusCode().value());
                }
            }
        }).setAsyncSupported(true);
        container.addServletMappingDecoded("/cosmo/objekts/card/download/front", "download");
        container.getPipeline().addValve(ObjektDownloadConnection.valve());
        tomcat.start();
        try {
            HttpClient browser = HttpClient.newHttpClient();
            var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:"
                    + tomcat.getConnector().getLocalPort() + "/cosmo/objekts/card/download/front")).timeout(Duration.ofSeconds(6)).build();
            var completed = browser.send(request, HttpResponse.BodyHandlers.ofByteArray());
            assertThat(completed.statusCode()).isEqualTo(200);
            assertThat(completed.body()).isEqualTo(WEBP);

            var closed = new CountDownLatch(1);
            fixture.returnMedia(200, "image/webp", -1, new InputStream() {
                @Override public int read() throws IOException {
                    try {
                        if (!closed.await(10, TimeUnit.SECONDS)) throw new IOException("Timeout failed to close body");
                    } catch (InterruptedException failure) {
                        Thread.currentThread().interrupt();
                    }
                    throw new IOException("Closed");
                }
                @Override public void close() { closed.countDown(); }
            });
            // The client can receive the response before the server releases the transfer slot.
            long slotDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            var timedOut = browser.send(request, HttpResponse.BodyHandlers.ofByteArray());
            while (timedOut.statusCode() == 503 && System.nanoTime() < slotDeadline) {
                TimeUnit.MILLISECONDS.sleep(10);
                timedOut = browser.send(request, HttpResponse.BodyHandlers.ofByteArray());
            }
            assertThat(timedOut.statusCode()).isEqualTo(502);
            assertThat(closed.getCount()).isZero();

            byte[] large = new byte[8 * 1024 * 1024];
            fixture.returnMedia(200, "video/mp4", large.length, large);
            slotDeadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
            while (true) {
                try (var slowClient = new Socket()) {
                    slowClient.setReceiveBufferSize(1024);
                    slowClient.connect(new InetSocketAddress("127.0.0.1", tomcat.getConnector().getLocalPort()));
                    slowClient.setSoTimeout(5000);
                    slowClient.getOutputStream().write(("GET " + request.uri().getPath()
                            + " HTTP/1.1\r\nHost: localhost\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
                    var stream = new BufferedInputStream(slowClient.getInputStream());
                    var head = new ByteArrayOutputStream();
                    while (!head.toString(StandardCharsets.US_ASCII).endsWith("\r\n\r\n")) {
                        int value = stream.read();
                        if (value == -1) throw new EOFException("Missing download headers");
                        head.write(value);
                    }
                    var headers = head.toString(StandardCharsets.US_ASCII);
                    if (!headers.startsWith("HTTP/1.1 503 ") || System.nanoTime() >= slotDeadline) {
                        assertThat(headers).startsWith("HTTP/1.1 200");
                        Thread.sleep(3000);
                        assertThat(stream.readNBytes(large.length).length).isLessThan(large.length);
                        break;
                    }
                }
                TimeUnit.MILLISECONDS.sleep(10);
            }
        } finally {
            tomcat.stop();
            tomcat.destroy();
        }
    }

    @Test
    void doesNotTrustClientIpHeaderWithoutProxyConfiguration() {
        downloadContext.run(context -> {
            var service = context.getBean(ObjektDownloadService.class);
            var request = new MockHttpServletRequest();
            request.setRemoteAddr("172.21.0.1");
            request.addHeader("X-Real-IP", "198.51.100.1");
            assertThat(service.clientAddress(request)).isEqualTo("172.21.0.1");
        });
    }

    @Test
    void trustsOnlyExplicitIpv4ProxyAddress() {
        downloadContext.withPropertyValues("objekt.download.trusted-proxy-cidrs=172.21.0.1/32").run(context -> {
            var service = context.getBean(ObjektDownloadService.class);
            var request = new MockHttpServletRequest();
            request.addHeader("X-Real-IP", "198.51.100.1");
            request.setRemoteAddr("172.21.0.1");
            assertThat(service.clientAddress(request)).isEqualTo("198.51.100.1");
            request.setRemoteAddr("172.21.0.2");
            assertThat(service.clientAddress(request)).isEqualTo("172.21.0.2");
        });
    }

    @Test
    void usesConfiguredClientIpHeader() {
        downloadContext.withPropertyValues("objekt.download.trusted-proxy-cidrs=172.21.0.1/32",
                "objekt.download.client-ip-header=X-Client-IP").run(context -> {
            var service = context.getBean(ObjektDownloadService.class);
            var request = new MockHttpServletRequest();
            request.setRemoteAddr("172.21.0.1");
            request.addHeader("X-Real-IP", "198.51.100.1");
            assertThat(service.clientAddress(request)).isEqualTo("172.21.0.1");
            request.addHeader("X-Client-IP", "198.51.100.2");
            assertThat(service.clientAddress(request)).isEqualTo("198.51.100.2");
        });
    }

    @Test
    void failsToStartWithInvalidProxyCidr() {
        downloadContext.withPropertyValues("objekt.download.trusted-proxy-cidrs=172.21.0.1/33").run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseInstanceOf(IllegalArgumentException.class)
                    .hasRootCauseMessage("Invalid objekt.download.trusted-proxy-cidrs entry: 172.21.0.1/33");
        });
    }

    @Test
    void capsRateByRawPeerAddressAndResetsAfterWindow() {
        Fixture fixture = new Fixture();
        fixture.request.setRemoteAddr("192.0.2.1");
        fixture.request.addHeader("X-Real-IP", "198.51.100.1");
        fixture.request.addHeader("X-Forwarded-For", "172.21.0.1");
        var wrapped = new HttpServletRequestWrapper(fixture.request) {
            @Override public String getRemoteAddr() { return "172.21.0.1"; }
        };
        String peer = fixture.service.clientAddress(wrapped);
        assertThat(peer).isEqualTo("192.0.2.1");

        fixture.service.checkRate(peer, 0);
        assertThatThrownBy(() -> fixture.service.checkRate(peer, 1))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(429));
        fixture.service.checkRate("192.0.2.2", 1);
        fixture.service.checkRate(peer, Duration.ofSeconds(60).toNanos());
    }

    @Test
    void givesDistinctProxyClientsSeparateRateBuckets() {
        Fixture fixture = new Fixture();
        fixture.request.setRemoteAddr("172.21.0.1");
        fixture.request.addHeader("X-Forwarded-For", "192.0.2.1");
        fixture.request.addHeader("X-Real-IP", "198.51.100.1");
        String first = fixture.service.clientAddress(fixture.request);
        assertThat(first).isEqualTo("198.51.100.1");
        fixture.service.checkRate(first, 0);
        assertThatThrownBy(() -> fixture.service.checkRate(first, 1))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(429));

        fixture.request.removeHeader("X-Real-IP");
        fixture.request.addHeader("X-Real-IP", "198.51.100.2");
        String second = fixture.service.clientAddress(fixture.request);
        assertThat(second).isEqualTo("198.51.100.2");
        fixture.service.checkRate(second, 1);
    }

    @Test
    void normalizesIpv6FromConfiguredIpv6Proxy() {
        Fixture fixture = new Fixture();
        fixture.request.setRemoteAddr("2001:db8:1234::2");
        fixture.request.addHeader("X-Real-IP", "2001:DB8::FFFF");
        assertThat(fixture.service.clientAddress(fixture.request)).isEqualTo("2001:db8:0:0:0:0:0:ffff");
    }

    @Test
    void ignoresOtherHeadersAndRepeatedClientIpHeaders() {
        Fixture fixture = new Fixture();
        fixture.request.setRemoteAddr("172.21.0.1");
        fixture.request.addHeader("X-Forwarded-For", "198.51.100.1");
        fixture.request.addHeader("CF-Connecting-IP", "198.51.100.2");
        assertThat(fixture.service.clientAddress(fixture.request)).isEqualTo("172.21.0.1");

        fixture.request.addHeader("X-Real-IP", List.of("198.51.100.1", "198.51.100.2"));
        assertThat(fixture.service.clientAddress(fixture.request)).isEqualTo("172.21.0.1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "localhost", "127.1", "256.0.0.1", "198.051.100.1", "198.51.100.1, 198.51.100.2",
            "198.51.100.1:443", "[2001:db8::1]", "fe80::1%eth0"})
    void fallsBackToTrustedPeerWhenClientIpHeaderIsInvalid(String header) {
        Fixture fixture = new Fixture();
        fixture.request.setRemoteAddr("172.21.0.1");
        fixture.request.addHeader("X-Real-IP", header);
        assertThat(fixture.service.clientAddress(fixture.request)).isEqualTo("172.21.0.1");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://media.objekt.top/collection-images/back/card.webp",
            VIDEO, IMAGE,
            "https://imagedelivery.net/qQuMkbHJ-0s6rwu8vup_5w/card/original",
            "https://a6056a84169c4302bbb29edd133b91f1.cosmo.fans/card.webp"
    })
    void acceptsCatalogCdn(String url) {
        assertThat(ObjektDownloadService.allowedUri(url).toString()).isEqualTo(url);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/internal", "http://media.objekt.top/card.webp", "https://localhost/card.webp",
            "https://169.254.169.254/latest/", "https://[::1]/card.webp",
            "https://media.objekt.top.evil.example/card.webp",
            "https://media.objekt.top@evil.example/card.webp",
            "https://evil.example@media.objekt.top/card.webp",
            "https://media.objekt.top:8443/card.webp", "https://media.objekt.top/card.webp#fragment",
            "https://imagedelivery.net/other-account/card/public",
            "https://imagedelivery.net/qQuMkbHJ-0s6rwu8vup_5w/../other-account/card/public",
            "https://imagedelivery.net/qQuMkbHJ-0s6rwu8vup_5w/%2e%2e%2fother-account/public"
    })
    void rejectsUntrustedOriginsAndMalformedSources(String url) {
        assertThatThrownBy(() -> ObjektDownloadService.allowedUri(url))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode().value()).isEqualTo(404));
    }

    private static HttpResponse.BodyHandler<InputStream> anyBodyHandler() {
        return any();
    }

    private static final class Fixture {
        final HttpClient client = mock(HttpClient.class);
        final AsyncContext context = mock(AsyncContext.class);
        final MockHttpServletRequest request = new MockHttpServletRequest();
        final CapturedResponse response = new CapturedResponse();
        final ObjektDownloadService service;

        Fixture() { this(Duration.ofSeconds(2)); }

        Fixture(Duration timeout) {
            service = new ObjektDownloadService(1, 1, Duration.ofSeconds(60), timeout, TRUSTED_PROXIES, "X-Real-IP", client);
        }

        void start(String uri) {
            var wrapped = new HttpServletRequestWrapper(request) {
                @Override public AsyncContext startAsync(jakarta.servlet.ServletRequest req,
                                                          jakarta.servlet.ServletResponse res) { return context; }
            };
            service.write(uri, "Cream02 Kaede 504Z", "front", wrapped, response);
        }

        void run() {
            var task = ArgumentCaptor.forClass(Runnable.class);
            verify(context).start(task.capture());
            task.getValue().run();
        }

        void returnMedia(int status, String type, long length, byte[] body) {
            returnMedia(status, type, length, new ByteArrayInputStream(body));
        }

        @SuppressWarnings("unchecked")
        void returnMedia(int status, String type, long length, InputStream body) {
            HttpResponse<InputStream> media = mock(HttpResponse.class);
            when(media.statusCode()).thenReturn(status);
            when(media.body()).thenReturn(body);
            var headers = length >= 0
                    ? Map.of("Content-Type", List.of(type), "Content-Length", List.of(Long.toString(length)))
                    : Map.of("Content-Type", List.of(type));
            when(media.headers()).thenReturn(HttpHeaders.of(headers, (name, value) -> true));
            when(client.sendAsync(any(), anyBodyHandler())).thenReturn(CompletableFuture.completedFuture(media));
        }
    }

    private static final class CapturedResponse extends MockHttpServletResponse {
        final ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        WriteListener writer;

        @Override
        public ServletOutputStream getOutputStream() {
            return new ServletOutputStream() {
                @Override public boolean isReady() { return true; }
                @Override public void setWriteListener(WriteListener listener) { writer = listener; }
                @Override public void write(int value) { bytes.write(value); }
            };
        }
    }
}
