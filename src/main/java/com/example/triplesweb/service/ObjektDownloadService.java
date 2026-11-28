package com.example.triplesweb.service;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import javax.net.ssl.HttpsURLConnection;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Service
public class ObjektDownloadService {
    private static final Set<String> HOSTS = Set.of(
            "media.objekt.top", "cdn.apollo.cafe", "resources.cosmo.fans", "imagedelivery.net",
            "a6056a84169c4302bbb29edd133b91f1.cosmo.fans");
    private static final Map<String, String> EXTENSIONS = Map.of(
            "image/jpeg", "jpg", "image/png", "png", "image/webp", "webp", "image/gif", "gif",
            "image/avif", "avif", "image/apng", "apng", "video/mp4", "mp4", "video/webm", "webm");
    private static final long MAX_BYTES = 64L * 1024 * 1024;

    public void write(String source, String name, String face, HttpServletResponse response) throws IOException {
        URI uri = allowedUri(source);
        HttpsURLConnection upstream = (HttpsURLConnection) uri.toURL().openConnection();
        write(upstream, name, face, response);
    }

    static void write(HttpsURLConnection upstream, String name, String face, HttpServletResponse response)
            throws IOException {
        upstream.setInstanceFollowRedirects(false);
        upstream.setConnectTimeout(5000);
        upstream.setReadTimeout(10000);
        try {
            if (upstream.getResponseCode() != 200) throw unavailable();
            String type = upstream.getContentType();
            type = type == null ? "" : type.split(";", 2)[0].strip().toLowerCase(Locale.ROOT);
            String extension = EXTENSIONS.get(type);
            long length = upstream.getContentLengthLong();
            if (extension == null || length <= 0 || length > MAX_BYTES) throw unavailable();

            try (InputStream body = upstream.getInputStream()) {
                String filename = name.replaceAll("[^a-zA-Z0-9_-]+", "-").replaceAll("^-+|-+$", "");
                if (filename.isEmpty()) filename = "objekt";
                response.setContentType(type);
                response.setContentLengthLong(length);
                response.setHeader(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(filename + "-" + face + "." + extension).build().toString());
                response.setHeader("X-Content-Type-Options", "nosniff");
                response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store");
                var output = response.getOutputStream();
                byte[] buffer = new byte[8192];
                long remaining = length;
                while (remaining > 0) {
                    int count = body.read(buffer, 0, (int) Math.min(buffer.length, remaining));
                    if (count == -1) throw new EOFException("Incomplete Objekt download");
                    output.write(buffer, 0, count);
                    remaining -= count;
                }
            }
        } catch (IOException failure) {
            if (response.isCommitted()) throw failure;
            response.reset();
            throw unavailable();
        } finally {
            upstream.disconnect();
        }
    }

    static URI allowedUri(String source) {
        URI uri;
        try {
            uri = URI.create(source.strip());
        } catch (IllegalArgumentException failure) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        String host = uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null
                || !HOSTS.contains(host.toLowerCase(Locale.ROOT))
                || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443)
                || uri.getRawFragment() != null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        return uri;
    }

    private static ResponseStatusException unavailable() {
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY, "오브젝트 파일을 받을 수 없습니다.");
    }
}
