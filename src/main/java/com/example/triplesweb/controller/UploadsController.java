package com.example.triplesweb.controller;

import com.example.triplesweb.service.UploadImageResizeService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.request.ServletWebRequest;

import java.net.URI;
import java.io.IOException;
import java.util.Set;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * {@code /uploads/**} 서빙. 로컬 파일이 없으면 공유 원본(운영) URL로 리다이렉트한다.
 * 공유 DB를 쓰는 로컬·협업자 PC에서도 멤버/유닛 이미지가 보이게 한다.
 */
@RestController
public class UploadsController {

    private static final Pattern UUID_FILENAME = Pattern.compile(
            "[0-9a-f]{32}(?:\\.[^.]+)?", Pattern.CASE_INSENSITIVE);

    private final Path uploadRoot;
    private final Path uploadRootReal;
    private final String fallbackBaseUrl;
    private final UploadImageResizeService imageResizeService;

    public UploadsController(
            @Value("${file.upload-dir}") String uploadDir,
            @Value("${upload.fallback-base-url:}") String fallbackBaseUrl,
            UploadImageResizeService imageResizeService
    ) {
        this.uploadRoot = Paths.get(uploadDir).toAbsolutePath().normalize();
        Path real = this.uploadRoot;
        try {
            Files.createDirectories(this.uploadRoot);
            real = this.uploadRoot.toRealPath();
        } catch (IOException ignored) {
            // 루트가 아직 없으면 normalize 경로로 심볼릭 링크 검사를 한다.
        }
        this.uploadRootReal = real;
        this.fallbackBaseUrl = StringUtils.hasText(fallbackBaseUrl)
                ? fallbackBaseUrl.trim().replaceAll("/+$", "")
                : "";
        this.imageResizeService = imageResizeService;
    }

    @RequestMapping(value = "/uploads/**", method = {RequestMethod.GET, RequestMethod.HEAD})
    public ResponseEntity<Resource> serve(HttpServletRequest request, HttpServletResponse response) {
        String relative = relativeUploadPath(request);
        if (!StringUtils.hasText(relative)) {
            return ResponseEntity.notFound().build();
        }

        if (relative.toLowerCase(Locale.ROOT).endsWith(".orig")) {
            return ResponseEntity.notFound().build();
        }
        Path local = uploadRoot.resolve(relative).normalize();
        if (!local.startsWith(uploadRoot)) {
            return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
        }
        Integer width = parseCardWidth(request.getParameter("w"));
        boolean cachedOnly = cachedVariantOnly(width, request);
        boolean preview = Integer.valueOf(UploadImageResizeService.PREVIEW_WIDTH).equals(width);
        boolean requireVariant = preview || (cachedOnly && width == UploadImageResizeService.CARD_WIDTH);

        if (Files.isRegularFile(local) && Files.isReadable(local)) {
            try {
                if (!local.toRealPath().startsWith(uploadRootReal)) {
                    return ResponseEntity.status(HttpStatus.FORBIDDEN).build();
                }
            } catch (IOException e) {
                return ResponseEntity.notFound().build();
            }
            VariantSelection variant = maybeVariant(local, width, cachedOnly);
            if (variant.path() != null || !requireVariant) {
                return fileResponse(variant.path(), local, variant.temporaryFallback(), request, response);
            }
        }

        if (requireVariant) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).header(HttpHeaders.CACHE_CONTROL, "no-store").build();
        }

        if (!StringUtils.hasText(fallbackBaseUrl)) {
            return ResponseEntity.notFound().build();
        }

        // 운영 서버 자신으로 폴백하면 리다이렉트 루프 → 404
        try {
            String fallbackHost = URI.create(fallbackBaseUrl).getHost();
            if (fallbackHost != null && fallbackHost.equalsIgnoreCase(request.getServerName())) {
                return ResponseEntity.notFound().build();
            }
        } catch (IllegalArgumentException ignored) {
            return ResponseEntity.notFound().build();
        }

        URI location = URI.create(fallbackBaseUrl + "/uploads/" + relative.replace('\\', '/'));
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(location)
                .build();
    }

    private ResponseEntity<Resource> fileResponse(Path preferred, Path fallback, boolean temporaryFallback,
                                                  HttpServletRequest request, HttpServletResponse response) {
        Path local = preferred != null ? preferred : fallback;
        String cacheControl = preferred == null && temporaryFallback
                ? "public, no-cache" : cacheControl(local, request);
        long lastModified;
        try {
            lastModified = Files.getLastModifiedTime(local).toMillis();
        } catch (IOException e) {
            return ResponseEntity.notFound().build();
        }
        if (new ServletWebRequest(request, response).checkNotModified(lastModified)) {
            return ResponseEntity.status(response.getStatus())
                    .header(HttpHeaders.CACHE_CONTROL, cacheControl)
                    .lastModified(lastModified)
                    .build();
        }

        MediaType type = imageType(local.getFileName().toString(), MediaTypeFactory.getMediaType(local.getFileName().toString())
                .orElse(MediaType.APPLICATION_OCTET_STREAM));
        if ((request.getRequestURI().startsWith(request.getContextPath() + "/uploads/videos/media-social/")
                || request.getRequestURI().startsWith(request.getContextPath() + "/uploads/videos/article-admin/"))
                && local.getFileName().toString().endsWith(".m4v")) {
            type = MediaType.parseMediaType("video/mp4");
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CACHE_CONTROL, cacheControl)
                .lastModified(lastModified)
                .header("X-Content-Type-Options", "nosniff")
                .header(HttpHeaders.CONTENT_DISPOSITION, safeDisposition(type))
                .contentType(type)
                .body(new FileSystemResource(local));
    }

    private static String cacheControl(Path upload, HttpServletRequest request) {
        String filename = upload.getFileName().toString();
        if (UploadImageResizeService.isVariantFilename(filename) || parseCardWidth(request.getParameter("w")) != null) {
            return "public, max-age=604800";
        }
        return UUID_FILENAME.matcher(filename).matches()
                ? "public, max-age=31536000, immutable"
                : "public, max-age=86400";
    }

    private record VariantSelection(Path path, boolean temporaryFallback) {
        private static final VariantSelection NONE = new VariantSelection(null, false);
        private static final VariantSelection FALLBACK = new VariantSelection(null, true);
    }

    private VariantSelection maybeVariant(Path local, Integer width, boolean cachedOnly) {
        if (width == null || imageResizeService == null) return VariantSelection.NONE;
        try {
            if (width == UploadImageResizeService.PREVIEW_WIDTH) {
                Path preview = imageResizeService.getOrCreatePreview(local);
                return preview != null && preview.toRealPath().startsWith(uploadRootReal)
                        ? new VariantSelection(preview, false) : VariantSelection.FALLBACK;
            }
            if (cachedOnly) {
                Path variant = imageResizeService.findCachedJpegVariant(local, width);
                if (variant == null) {
                    // 업로드 때 변형이 만들어지지 않은 기존 사진은 다음 요청부터 쓰도록 뒤에서 만든다.
                    imageResizeService.scheduleJpegVariant(local, width);
                    return VariantSelection.FALLBACK;
                }
                return variant.toRealPath().startsWith(uploadRootReal)
                        ? new VariantSelection(variant, false) : VariantSelection.FALLBACK;
            }
            UploadImageResizeService.VariantResult result = imageResizeService.requestJpegVariant(local, width);
            if (result == null || result.path() == null) {
                return result != null && result.timedOut() ? VariantSelection.FALLBACK : VariantSelection.NONE;
            }
            return result.path().toRealPath().startsWith(uploadRootReal)
                    ? new VariantSelection(result.path(), false) : VariantSelection.NONE;
        } catch (IOException ignored) {
            return VariantSelection.FALLBACK;
        }
    }

    private static boolean cachedVariantOnly(Integer width, HttpServletRequest request) {
        return width != null && (width == UploadImageResizeService.CARD_WIDTH || width == UploadImageResizeService.DETAIL_WIDTH)
                && "1".equals(request.getParameter("cached"));
    }

    private static Integer parseCardWidth(String raw) {
        if (!StringUtils.hasText(raw)) return null;
        try {
            int width = Integer.parseInt(raw.trim());
            return UploadImageResizeService.isAllowedWidth(width) ? width : null;
        } catch (NumberFormatException ex) {
            return null;
        }
    }

    private static String safeDisposition(MediaType type) {
        // 업로드한 HTML/SVG/XML 등은 사이트 권한으로 실행되지 않게 다운로드한다.
        return Set.of("image/jpeg", "image/png", "image/gif", "image/webp", "image/bmp",
                "video/mp4", "video/webm", "video/quicktime", "audio/mpeg", "audio/ogg")
                .contains(type.toString().toLowerCase(Locale.ROOT)) ? "inline" : "attachment";
    }

    private static MediaType imageType(String filename, MediaType fallback) {
        String name = filename.toLowerCase(Locale.ROOT);
        if (name.endsWith(".jfif")) return MediaType.IMAGE_JPEG;
        if (name.endsWith(".webp")) return MediaType.parseMediaType("image/webp");
        return fallback;
    }

    private static String relativeUploadPath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath() == null ? "" : request.getContextPath();
        String prefix = context + "/uploads/";
        if (!uri.startsWith(prefix)) {
            return "";
        }
        String relative = uri.substring(prefix.length());
        // % 인코딩된 한글 파일명 등
        try {
            relative = java.net.URLDecoder.decode(relative, java.nio.charset.StandardCharsets.UTF_8);
        } catch (IllegalArgumentException ignored) {
            // keep raw
        }
        return relative.replace('\\', '/').replaceFirst("^/+", "");
    }
}
