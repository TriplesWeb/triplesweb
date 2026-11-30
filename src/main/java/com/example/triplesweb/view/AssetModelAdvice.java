package com.example.triplesweb.view;

import com.example.triplesweb.service.StaticAssetVersionService;
import com.samskivert.mustache.Mustache;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

import java.util.Arrays;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Mustache에서 {@code {{#asset}}/js/chemistry.js{{/asset}}} → {@code /js/chemistry.js?v=&lt;hash&gt;}.
 * {@code @WebMvcTest} 슬라이스에 서비스 빈이 없어도 동작하도록 {@link ObjectProvider}를 쓴다.
 */
@ControllerAdvice
public class AssetModelAdvice {

    // ImageIO에 WebP 리더가 없어 WebP는 ?w= 변형이 원본 바이트 그대로 나간다. 변형이 실제로 줄어드는 JPEG만 대상으로 한다.
    private static final Pattern RESPONSIVE_UPLOAD = Pattern.compile(
            "^/uploads/(?!thumbs/)[^?#,\\s]+\\.(?:jpe?g|jfif)$", Pattern.CASE_INSENSITIVE);

    private final StaticAssetVersionService staticAssetVersionService;

    public AssetModelAdvice(ObjectProvider<StaticAssetVersionService> provider) {
        this.staticAssetVersionService = provider.getIfAvailable(StaticAssetVersionService::new);
    }

    @ModelAttribute("asset")
    public Mustache.Lambda asset() {
        return (frag, out) -> out.write(staticAssetVersionService.versionedUrl(frag.execute()));
    }

    @ModelAttribute("uploadVariants")
    public Mustache.Lambda uploadVariants() {
        return (frag, out) -> {
            // Fragment substitutions are already HTML-escaped by Mustache.
            String[] parts = frag.execute().split("\\|", 3);
            String url = parts[2];
            if (!RESPONSIVE_UPLOAD.matcher(url).matches()) return;
            String candidates = srcset(url, parts[1]);
            if (candidates.isEmpty()) return;
            out.write(parts[0] + "=\"" + candidates + "\"");
        };
    }

    /** 변형 가능한 업로드 JPEG의 srcset 값. 그 외(WebP 등)는 빈 문자열이라 원본 URL 하나만 쓴다. */
    public static String srcset(String url, String widths) {
        if (url == null || !RESPONSIVE_UPLOAD.matcher(url).matches()) return "";
        return Arrays.stream(widths.split(","))
                .map(width -> url + "?w=" + width + " " + width + "w")
                .collect(Collectors.joining(", "));
    }
}
