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

    private static final Pattern RESPONSIVE_UPLOAD = Pattern.compile(
            "^/uploads/(?!thumbs/)[^?#,\\s]+\\.(?:jpe?g|jfif|webp)$", Pattern.CASE_INSENSITIVE);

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
            String candidates = Arrays.stream(parts[1].split(","))
                    .map(width -> url + "?w=" + width + " " + width + "w")
                    .collect(Collectors.joining(", "));
            out.write(parts[0] + "=\"" + candidates + "\"");
        };
    }
}
