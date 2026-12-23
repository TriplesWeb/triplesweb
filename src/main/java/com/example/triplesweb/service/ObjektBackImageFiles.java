package com.example.triplesweb.service;

import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import javax.imageio.stream.MemoryCacheImageInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

@Service
@RequiredArgsConstructor
public class ObjektBackImageFiles {
    static final String DIRECTORY = "objekt-back";
    private static final long MAX_BYTES = 10L * 1024 * 1024;
    private final FileStorageService storage;

    String save(MultipartFile file) throws IOException {
        if (file.isEmpty() || file.getSize() > MAX_BYTES) throw new IOException("파일 크기");
        String extension = extension(file.getOriginalFilename());
        try (var input = file.getInputStream()) {
            boolean valid = switch (extension) {
                case "png" -> decodable(input, "png");
                case "jpg", "jpeg" -> decodable(input, "jpeg");
                case "webp" -> webp(input.readNBytes((int) MAX_BYTES + 1));
                default -> false;
            };
            if (!valid) throw new IOException("이미지 형식");
        }
        return storage.saveWithMeta(file, DIRECTORY).getUrl();
    }

    private static boolean decodable(java.io.InputStream input, String format) throws IOException {
        try (var data = new MemoryCacheImageInputStream(input)) {
            var readers = ImageIO.getImageReaders(data);
            if (!readers.hasNext()) return false;
            var reader = readers.next();
            try {
                if (!format.equalsIgnoreCase(reader.getFormatName())) return false;
                reader.setInput(data, true, true);
                var options = reader.getDefaultReadParam();
                int step = Math.max(1, Math.max(reader.getWidth(0), reader.getHeight(0)) / 1024);
                options.setSourceSubsampling(step, step, 0, 0);
                return reader.read(0, options) != null;
            } finally {
                reader.dispose();
            }
        }
    }

    private static boolean webp(byte[] bytes) {
        if (bytes.length < 26 || bytes.length > MAX_BYTES || !at(bytes, 0, "RIFF") || !at(bytes, 8, "WEBP")) return false;
        ByteBuffer data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN);
        if (data.getInt(4) != bytes.length - 8) return false;
        return webpImageChunks(data, 12, bytes.length, true);
    }

    private static boolean webpImageChunks(ByteBuffer data, int start, int end, boolean container) {
        boolean image = false;
        int offset = start;
        while (end - offset >= 8) {
            int length = data.getInt(offset + 4);
            int payload = offset + 8;
            if (length < 0 || length > end - payload - (length & 1)) return false;
            byte[] bytes = data.array();
            if (at(bytes, offset, "VP8 ")) {
                if (length < 10 || (bytes[payload] & 1) != 0 || (bytes[payload + 3] & 255) != 0x9d
                        || bytes[payload + 4] != 1 || bytes[payload + 5] != 0x2a) return false;
                image = true;
            } else if (at(bytes, offset, "VP8L")) {
                if (length <= 5 || bytes[payload] != 0x2f || (bytes[payload + 4] & 0xe0) != 0) return false;
                image = true;
            } else if (at(bytes, offset, "VP8X") && (!container || offset != start || length != 10)) {
                return false;
            } else if (at(bytes, offset, "ANMF")) {
                if (!container || length < 24 || !webpImageChunks(data, payload + 16, payload + length, false)) return false;
                image = true;
            }
            offset = payload + length + (length & 1);
        }
        return image && offset == end;
    }

    void delete(String source) {
        storage.deleteFile(source);
    }

    public void download(String source, String name, HttpServletResponse response) {
        // Only literal URL path segments are accepted, without decoding or normalization.
        if (!source.matches("/uploads/(?:[a-zA-Z0-9_-][a-zA-Z0-9_.-]*/)*[a-zA-Z0-9_-][a-zA-Z0-9_.-]*")) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        String extension = extension(source);
        String type = switch (extension) {
            case "jpeg", "jpg" -> "image/jpeg";
            case "png" -> "image/png";
            case "webp" -> "image/webp";
            default -> throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        };
        Path file;
        long size;
        try {
            Path root = storage.resolvePhysicalPath("/uploads/").toRealPath();
            file = storage.resolvePhysicalPath(source).toRealPath();
            if (!file.startsWith(root) || !Files.isRegularFile(file)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND);
            }
            size = Files.size(file);
        } catch (IOException ex) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
        String stem = name.replaceAll("[^a-zA-Z0-9_-]", "-");
        response.setContentType(type);
        response.setContentLengthLong(size);
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                .filename(stem + "-back." + extension).build().toString());
        try {
            Files.copy(file, response.getOutputStream());
        } catch (IOException ex) {
            if (!response.isCommitted()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        }
    }

    private static boolean at(byte[] bytes, int offset, String value) {
        return value.equals(new String(bytes, offset, value.length(), StandardCharsets.US_ASCII));
    }

    private static String extension(String name) {
        int dot = name == null ? -1 : name.lastIndexOf('.');
        return dot < 0 ? "" : name.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
