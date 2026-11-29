package com.example.triplesweb.service;

import jakarta.servlet.AsyncContext;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.ServletOutputStream;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletRequestWrapper;
import jakarta.servlet.WriteListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

@Service
public class ObjektDownloadService {
    private static final String IMAGE_ACCOUNT = "/qQuMkbHJ-0s6rwu8vup_5w/";
    private static final Set<String> COSMO_ORIGINS = Set.of(
            "resources.cosmo.fans", "a6056a84169c4302bbb29edd133b91f1.cosmo.fans");
    private static final Set<String> HOSTS = Set.of("media.objekt.top", "cdn.apollo.cafe", "imagedelivery.net",
            "resources.cosmo.fans", "a6056a84169c4302bbb29edd133b91f1.cosmo.fans");
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp", "image/gif", "gif",
            "image/avif", "avif", "image/apng", "apng", "video/mp4", "mp4", "video/webm", "webm");
    static final long MAX_BYTES = 64L * 1024 * 1024;
    private static final int MAX_CLIENTS = 4096;

    private final HttpClient client;
    private final Semaphore slots;
    private final int requestLimit;
    private final long windowNanos;
    private final long timeoutMillis;
    private final List<Cidr> trustedProxies;
    private final String clientIpHeader;
    private final Map<String, Window> windows = new HashMap<>();

    @Autowired
    public ObjektDownloadService(
            @Value("${objekt.download.max-concurrent:4}") int maxConcurrent,
            @Value("${objekt.download.requests-per-window:12}") int requestLimit,
            @Value("${objekt.download.rate-window:60s}") Duration window,
            @Value("${objekt.download.timeout:45s}") Duration timeout,
            @Value("${objekt.download.trusted-proxy-cidrs:}") String trustedProxyCidrs,
            @Value("${objekt.download.client-ip-header:X-Real-IP}") String clientIpHeader) {
        this(maxConcurrent, requestLimit, window, timeout, trustedProxyCidrs, clientIpHeader, HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NEVER).connectTimeout(Duration.ofSeconds(5)).build());
    }

    ObjektDownloadService(int maxConcurrent, int requestLimit, Duration window, Duration timeout,
                          String trustedProxyCidrs, String clientIpHeader, HttpClient client) {
        if (maxConcurrent < 1 || requestLimit < 1 || window.isZero() || window.isNegative()
                || timeout.toMillis() < 1) {
            throw new IllegalArgumentException("Objekt download limits must be positive");
        }
        this.client = client;
        this.slots = new Semaphore(maxConcurrent);
        this.requestLimit = requestLimit;
        this.windowNanos = window.toNanos();
        this.timeoutMillis = timeout.toMillis();
        this.trustedProxies = trustedProxyCidrs.isBlank() ? List.of()
                : Arrays.stream(trustedProxyCidrs.split(",", -1)).map(Cidr::parse).toList();
        this.clientIpHeader = clientIpHeader;
    }

    public void write(String source, String name, String face, HttpServletRequest request, HttpServletResponse response) {
        URI uri = allowedUri(source);
        if (!slots.tryAcquire()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE);
        try {
            checkRate(clientAddress(request), System.nanoTime());
            AsyncContext context = request.startAsync(request, response);
            context.setTimeout(timeoutMillis);
            var transfer = new Transfer(context, response, uri, name, face,
                    (Runnable) request.getAttribute(ObjektDownloadConnection.ABORT));
            context.addListener(transfer);
            context.start(transfer::prepare);
        } catch (RuntimeException failure) {
            slots.release();
            throw failure;
        }
    }

    String clientAddress(HttpServletRequest request) {
        // Check the connection peer and headers before ForwardedHeaderFilter can rewrite them.
        ServletRequest peer = request;
        while (peer instanceof ServletRequestWrapper wrapper) peer = wrapper.getRequest();
        String remoteAddress = peer.getRemoteAddr();
        InetAddress remoteIp = parseIp(remoteAddress);
        if (remoteIp != null && trustedProxies.stream().anyMatch(cidr -> cidr.contains(remoteIp))
                && peer instanceof HttpServletRequest original) {
            var values = Collections.list(original.getHeaders(clientIpHeader));
            if (values.size() == 1) {
                InetAddress clientIp = parseIp(values.get(0));
                if (clientIp != null) return clientIp.getHostAddress();
            }
        }
        return remoteAddress;
    }

    private static InetAddress parseIp(String value) {
        if (value == null) return null;
        int lastColon = value.lastIndexOf(':');
        if (lastColon >= 0 && !value.matches("[0-9a-fA-F:.]+")) return null;
        if (lastColon < 0 || value.indexOf('.') >= 0) {
            String ipv4 = value.substring(lastColon + 1);
            if (!ipv4.matches("(0|[1-9][0-9]{0,2})(\\.(0|[1-9][0-9]{0,2})){3}")) return null;
        }
        try {
            // The syntax check above limits getByName to numeric literals.
            return InetAddress.getByName(value);
        } catch (UnknownHostException invalidAddress) {
            return null;
        }
    }

    private record Cidr(byte[] address, int prefix) {
        static Cidr parse(String value) {
            String[] parts = value.strip().split("/", -1);
            InetAddress ip = parseIp(parts[0]);
            if (parts.length == 2 && ip != null && parts[1].matches("[0-9]{1,3}")) {
                byte[] address = ip.getAddress();
                int prefix = Integer.parseInt(parts[1]);
                if (prefix <= address.length * Byte.SIZE) return new Cidr(address, prefix);
            }
            throw new IllegalArgumentException("Invalid objekt.download.trusted-proxy-cidrs entry: " + value);
        }

        boolean contains(InetAddress ip) {
            byte[] candidate = ip.getAddress();
            if (candidate.length != address.length) return false;
            int bytes = prefix / Byte.SIZE;
            if (!Arrays.equals(address, 0, bytes, candidate, 0, bytes)) return false;
            int bits = prefix % Byte.SIZE;
            int shift = Byte.SIZE - bits;
            return bits == 0 || (address[bytes] >> shift) == (candidate[bytes] >> shift);
        }
    }

    synchronized void checkRate(String address, long now) {
        Window window = windows.get(address);
        if (window == null || now - window.started() >= windowNanos) {
            if (windows.size() >= MAX_CLIENTS) {
                windows.values().removeIf(entry -> now - entry.started() >= windowNanos);
                if (windows.size() >= MAX_CLIENTS) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
            }
            windows.put(address, new Window(now, 1));
        } else {
            if (window.count() >= requestLimit) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS);
            windows.put(address, new Window(window.started(), window.count() + 1));
        }
    }

    private record Window(long started, int count) {}

    private final class Transfer implements AsyncListener, WriteListener {
        private final AsyncContext context;
        private final HttpServletResponse response;
        private final URI uri;
        private final Runnable abortConnection;
        private final String filename;
        private final long deadline = System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(timeoutMillis);
        private final byte[] buffer = new byte[8192];
        private CompletableFuture<HttpResponse<InputStream>> request;
        private InputStream upstream;
        private InputStream file;
        private ServletOutputStream output;
        private long remaining;
        private boolean finished;
        private boolean prepared;

        Transfer(AsyncContext context, HttpServletResponse response, URI uri, String name, String face,
                 Runnable abortConnection) {
            this.context = context;
            this.response = response;
            this.uri = uri;
            this.abortConnection = abortConnection;
            String stem = name.replaceAll("[^a-zA-Z0-9_-]+", "-").replaceAll("^-+|-+$", "");
            this.filename = (stem.isEmpty() ? "objekt" : stem) + "-" + face;
        }

        void prepare() {
            Path temp = null;
            try {
                CompletableFuture<HttpResponse<InputStream>> pending;
                synchronized (this) {
                    if (finished) return;
                    pending = client.sendAsync(HttpRequest.newBuilder(uri)
                                    .timeout(Duration.ofNanos(timeLeft(deadline))).GET().build(),
                            HttpResponse.BodyHandlers.ofInputStream());
                    request = pending;
                }
                HttpResponse<InputStream> media = pending.get(timeLeft(deadline), TimeUnit.NANOSECONDS);
                try (InputStream body = media.body()) {
                    synchronized (this) {
                        if (finished) return;
                        request = null;
                        upstream = body;
                    }
                    if (media.statusCode() != 200) throw new IOException("Unexpected CDN status");
                    long length = media.headers().firstValueAsLong("Content-Length").orElse(-1);
                    checkLength(length, MAX_BYTES);
                    String contentType = media.headers().firstValue("Content-Type").orElse("");
                    byte[] prefix = isCosmoOctetStream(uri, contentType) ? body.readNBytes(12) : new byte[0];
                    String type = mediaType(uri, contentType, prefix);
                    if (!EXTENSIONS.containsKey(type)) throw new IOException("Unsupported CDN media type");
                    temp = Files.createTempFile("objekt-download-", ".tmp");
                    long size;
                    try (OutputStream staged = Files.newOutputStream(temp)) {
                        size = stage(body, staged, prefix, length, MAX_BYTES, deadline);
                    }
                    synchronized (this) {
                        if (finished) return;
                        timeLeft(deadline);
                        file = Files.newInputStream(temp, java.nio.file.StandardOpenOption.DELETE_ON_CLOSE);
                        remaining = size;
                        response.setContentType(type);
                        response.setContentLengthLong(size);
                        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                                .filename(filename + "." + EXTENSIONS.get(type)).build().toString());
                        response.setHeader("X-Content-Type-Options", "nosniff");
                        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
                        if (abortConnection == null) response.setHeader(HttpHeaders.CONNECTION, "close");
                        output = response.getOutputStream();
                        output.setWriteListener(this);
                    }
                } finally {
                    synchronized (this) { upstream = null; }
                }
            } catch (InterruptedException failure) {
                Thread.currentThread().interrupt();
                finish(false);
            } catch (IOException | ExecutionException | TimeoutException | RuntimeException failure) {
                finish(false);
            } finally {
                if (temp != null) {
                    try { Files.deleteIfExists(temp); } catch (IOException ignored) { }
                }
                synchronized (this) {
                    prepared = true;
                    if (finished) slots.release();
                }
            }
        }

        @Override
        public synchronized void onWritePossible() throws IOException {
            try {
                while (!finished && remaining > 0 && output.isReady()) {
                    timeLeft(deadline);
                    int count = file.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                    if (count < 0) throw new EOFException("Incomplete staged Objekt");
                    output.write(buffer, 0, count);
                    remaining -= count;
                }
                if (remaining == 0) finish(true);
            } catch (IOException failure) {
                finish(false);
            }
        }

        private synchronized void finish(boolean success) {
            if (finished) return;
            finished = true;
            if (request != null && !request.cancel(true) && upstream == null) {
                request.thenAccept(media -> close(media.body()));
            }
            close(upstream);
            close(file);
            if (prepared) slots.release();
            if (!success) {
                if (!response.isCommitted()) {
                    response.reset();
                    response.setStatus(HttpStatus.BAD_GATEWAY.value());
                } else if (abortConnection != null) {
                    abortConnection.run();
                }
            }
            context.complete();
        }

        @Override public void onTimeout(AsyncEvent event) { finish(false); }
        @Override public void onError(AsyncEvent event) { finish(false); }
        @Override public void onError(Throwable failure) { finish(false); }
        @Override public void onComplete(AsyncEvent event) { }
        @Override public void onStartAsync(AsyncEvent event) { }
    }

    private static void close(InputStream stream) {
        if (stream != null) {
            try { stream.close(); } catch (IOException ignored) { }
        }
    }

    static long timeLeft(long deadline) throws HttpTimeoutException {
        long remaining = deadline - System.nanoTime();
        if (remaining <= 0) throw new HttpTimeoutException("Objekt download timed out");
        return remaining;
    }

    static void checkLength(long declared, long limit) throws IOException {
        if (declared < -1 || declared == 0 || declared > limit) throw new IOException("Invalid CDN media length");
    }

    static long stage(InputStream body, OutputStream staged, byte[] prefix, long length, long limit, long deadline)
            throws IOException {
        checkLength(length, limit);
        long maximum = length < 0 ? limit : length;
        long size = prefix.length;
        if (size > maximum) throw new IOException("CDN media exceeds allowed length");
        staged.write(prefix);
        byte[] buffer = new byte[8192];
        while (true) {
            timeLeft(deadline);
            int count = body.read(buffer, 0, (int) Math.min(buffer.length, maximum - size + 1));
            timeLeft(deadline);
            if (count == -1) break;
            if (count > maximum - size) throw new IOException("CDN media exceeds allowed length");
            staged.write(buffer, 0, count);
            size += count;
        }
        if (size == 0 || (length >= 0 && size != length)) throw new EOFException("Incomplete CDN media");
        return size;
    }

    private static String normalizedType(String contentType) {
        return contentType.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
    }

    private static boolean isCosmoOctetStream(URI uri, String contentType) {
        return "application/octet-stream".equals(normalizedType(contentType))
                && COSMO_ORIGINS.contains(uri.getHost().toLowerCase(Locale.ROOT));
    }

    private static String mediaType(URI uri, String contentType, byte[] prefix) {
        String type = normalizedType(contentType);
        if (!isCosmoOctetStream(uri, type)) return type;
        if (prefix.length >= 12 && new String(prefix, 0, 4, StandardCharsets.US_ASCII).equals("RIFF")
                && new String(prefix, 8, 4, StandardCharsets.US_ASCII).equals("WEBP")) return "image/webp";
        if (prefix.length >= 8 && prefix[0] == (byte) 0x89
                && new String(prefix, 1, 7, StandardCharsets.US_ASCII).equals("PNG\r\n\u001a\n")) return "image/png";
        if (prefix.length >= 3 && prefix[0] == (byte) 0xff && prefix[1] == (byte) 0xd8 && prefix[2] == (byte) 0xff) {
            return "image/jpeg";
        }
        return type;
    }

    static URI allowedUri(String source) {
        URI uri;
        try {
            uri = URI.create(source.strip());
        } catch (IllegalArgumentException failure) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        if (!"https".equalsIgnoreCase(uri.getScheme()) || !HOSTS.contains(host)
                || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)
                || uri.getRawFragment() != null
                || ("imagedelivery.net".equals(host) && !uri.getRawPath().matches(
                        IMAGE_ACCOUNT + "[a-zA-Z0-9_-]+/[a-zA-Z0-9_-]+"))) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return uri;
    }
}
