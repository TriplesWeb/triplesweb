package com.example.triplesweb.util;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.jsoup.nodes.Element;
import org.jsoup.nodes.Node;
import org.jsoup.nodes.TextNode;
import org.jsoup.safety.Cleaner;
import org.jsoup.safety.Safelist;
import org.jsoup.select.NodeFilter;
import org.jsoup.select.NodeVisitor;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.BiPredicate;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/** 게시글 에디터 HTML에서 표시할 수 있는 서식과 미디어만 남긴다. */
public final class ArticleHtmlCleaner {

    private static final Safelist ALLOWED_HTML = Safelist.none()
            .addTags("p", "div", "br", "span", "b", "strong", "i", "em", "u", "s", "strike", "sub", "sup",
                    "blockquote", "ul", "ol", "li", "pre", "code", "hr", "h1", "h2", "h3", "h4", "h5", "h6",
                    "table", "thead", "tbody", "tfoot", "tr", "th", "td", "caption", "a", "img", "video", "source")
            .addAttributes("th", "colspan", "rowspan")
            .addAttributes("td", "colspan", "rowspan")
            .addAttributes("a", "href")
            .addProtocols("a", "href", "http", "https")
            .preserveRelativeLinks(true)
            .addEnforcedAttribute("a", "target", "_blank")
            .addEnforcedAttribute("a", "rel", "noopener noreferrer nofollow ugc")
            .addAttributes("img", "src", "alt", "width", "height")
            .addAttributes("video", "src", "width", "height")
            .addEnforcedAttribute("video", "controls", "controls")
            .addAttributes("source", "src", "type");

    private static final String DISCARD_SUBTREE =
            ".remove-btn, script, style, template, noscript, iframe, object, embed, applet, svg, math, noembed, noframes, xmp, title, head";
    private static final Pattern DECIMAL = Pattern.compile("[0-9]+");
    private static final Pattern RASTER_DATA = Pattern.compile(
            "data:image/(?:png|jpeg|gif|webp);base64,[a-z0-9+/]+={0,2}", Pattern.CASE_INSENSITIVE);
    private static final Pattern VIDEO_TYPE = Pattern.compile("video/[a-z0-9!#$&^_.+-]+", Pattern.CASE_INSENSITIVE);
    private static final Pattern PERCENT_ESCAPE = Pattern.compile("%[0-9a-fA-F]{2}");
    private static final char[] HEX = "0123456789ABCDEF".toCharArray();

    private record ParsedAddress(String value, URI uri) {}
    private record MediaRef(String src, boolean image) {}

    private ArticleHtmlCleaner() {}

    /** 텍스트와 미디어 주소만 남겨, 같은 글인지 비교할 때 편집기 마크업 차이를 무시한다. */
    public static String fingerprint(String html) {
        String cleaned = clean(html);
        if (cleaned.isEmpty()) return "\n";
        return fingerprintBody(Jsoup.parseBodyFragment(cleaned).body());
    }

    public static boolean hasVisibleContent(String html) {
        return !fingerprint(html).isBlank();
    }

    /** 이미 {@link #clean(String)}을 거친 HTML에 표시할 글자나 미디어가 있는지 확인한다. */
    public static boolean hasVisibleCleanedContent(String cleanedHtml) {
        if (cleanedHtml == null || cleanedHtml.isBlank()) return false;
        return !fingerprintBody(Jsoup.parseBodyFragment(cleanedHtml).body()).isBlank();
    }

    private static String fingerprintBody(Element body) {
        StringBuilder text = new StringBuilder();
        StringJoiner sources = new StringJoiner("|");
        body.traverse(new NodeVisitor() {
            @Override
            public void head(Node node, int depth) {
                if (node instanceof TextNode words) {
                    text.append(words.getWholeText());
                } else if (node instanceof Element element) {
                    text.append(' ');
                    if (element.hasAttr("src")) sources.add(element.attr("src"));
                }
            }

            @Override
            public void tail(Node node, int depth) {
                if (node instanceof Element) text.append(' ');
            }
        });
        return text.toString().replace('\u00a0', ' ').replaceAll("\\s+", " ").trim() + "\n" + sources;
    }

    public static String clean(String html) {
        return cleanInternal(html, null, true);
    }

    /** 비관리자 작성·수정: 기존 글의 같은 종류 미디어와 허용된 공개 첨부 사진만 남긴다. */
    public static String cleanPublicWrite(String html, String previousHtml, Predicate<String> allowedNewPhoto) {
        Set<MediaRef> existing = mediaRefs(clean(previousHtml));
        return cleanInternal(html,
                (src, image) -> existing.contains(new MediaRef(src, image)) || (image && allowedNewPhoto.test(src)),
                false);
    }

    private static String cleanInternal(String html, BiPredicate<String, Boolean> mediaKeep, boolean rewriteUploads) {
        if (html == null || html.isBlank()) return "";

        // 깨진 표처럼 파싱할 때 위치가 보정되는 마크업도 다시 정제했을 때 같은 결과를 돌려준다.
        String current = html;
        for (int pass = 0; pass < 4; pass++) {
            String cleaned = cleanFragment(current, mediaKeep, rewriteUploads);
            if (cleaned.equals(current) || cleaned.isBlank()) return cleaned.isBlank() ? "" : cleaned;
            current = cleaned;
        }

        // 파싱 결과가 계속 달라지는 입력에서는 정제된 문서의 글자만 보존한다.
        String text = Jsoup.parseBodyFragment(current).body().wholeText();
        if (text.isBlank()) return "";
        Document plain = Document.createShell("");
        plain.outputSettings().prettyPrint(false);
        plain.body().appendChild(new TextNode(text));
        String cleaned = new Cleaner(ALLOWED_HTML).clean(plain).body().html().trim();
        return cleaned.isBlank() ? "" : cleaned;
    }

    public static Set<String> mediaSources(String html) {
        if (html == null || html.isBlank()) return Set.of();
        var sources = new LinkedHashSet<String>();
        for (Element media : Jsoup.parseBodyFragment(html).select("img[src], video[src], video > source[src]")) {
            sources.add(media.attr("src"));
        }
        return sources;
    }

    private static Set<MediaRef> mediaRefs(String cleanedHtml) {
        if (cleanedHtml == null || cleanedHtml.isBlank()) return Set.of();
        var refs = new LinkedHashSet<MediaRef>();
        for (Element media : Jsoup.parseBodyFragment(cleanedHtml).select("img[src], video[src], video > source[src]")) {
            refs.add(new MediaRef(media.attr("src"), media.normalName().equals("img")));
        }
        return refs;
    }

    /** Returns null if every source was kept. The caller supplies already cleaned HTML. */
    public static String filterMedia(String cleaned, BiPredicate<String, Boolean> keep) {
        var document = Jsoup.parseBodyFragment(cleaned);
        document.outputSettings().prettyPrint(false);
        boolean changed = false;
        for (Element media : document.select("img[src], video[src], video > source[src]")) {
            boolean image = media.normalName().equals("img");
            if (keep.test(media.attr("src"), image)) continue;
            changed = true;
            if (media.normalName().equals("video")) media.removeAttr("src");
            else media.remove();
        }
        if (!changed) return null;
        for (Element video : document.select("video:not([src])")) {
            if (!hasDirectSource(video)) video.unwrap();
        }
        return clean(document.body().html());
    }

    private static boolean hasDirectSource(Element video) {
        return video.children().stream()
                .anyMatch(child -> child.normalName().equals("source") && child.hasAttr("src"));
    }

    private static String cleanFragment(String html, BiPredicate<String, Boolean> mediaKeep, boolean rewriteUploads) {
        var document = Jsoup.parseBodyFragment(html);
        document.outputSettings().prettyPrint(false);
        document.select(DISCARD_SUBTREE).remove();
        Element body = document.body();

        // 링크와 미디어의 위치 및 값은 속성 이름만 검사하는 Safelist에 앞서 검증한다.
        for (Element element : body.select("*")) {
            if (element == body) continue;
            if (element.hasClass("content-media") || !ALLOWED_HTML.isSafeTag(element.normalName())) {
                element.unwrap();
            }
        }
        body.select("a").forEach(link -> {
            ParsedAddress parsed = parseAddress(link.attr("href").strip());
            if (parsed != null && isHttp(parsed.uri())) link.attr("href", parsed.value());
            else link.unwrap();
        });
        body.select("img").forEach(image -> {
            if (!validateMediaSrc(image, true, rewriteUploads)
                    || (mediaKeep != null && !mediaKeep.test(image.attr("src"), true))) {
                image.remove();
            }
        });
        body.select("source").forEach(source -> {
            if (!source.parent().normalName().equals("video")
                    || !validateMediaSrc(source, false, rewriteUploads)
                    || (mediaKeep != null && !mediaKeep.test(source.attr("src"), false))) {
                source.remove();
            } else if (!VIDEO_TYPE.matcher(source.attr("type")).matches()) {
                source.removeAttr("type");
            }
        });
        body.select("video").forEach(video -> {
            boolean validSrc = validateMediaSrc(video, false, rewriteUploads);
            boolean keptSrc = validSrc && (mediaKeep == null || mediaKeep.test(video.attr("src"), false));
            if (validSrc && !keptSrc) {
                video.removeAttr("src");
            }
            if (!keptSrc && !hasDirectSource(video)) {
                if (mediaKeep != null) video.unwrap();
                else video.remove();
            }
        });

        body.select("img, video").forEach(element -> retainNumbers(element, "width", "height"));
        body.select("td, th").forEach(element -> retainNumbers(element, "colspan", "rowspan"));
        body.filter((node, depth) -> (node instanceof Element || node instanceof TextNode)
                ? NodeFilter.FilterResult.CONTINUE
                : NodeFilter.FilterResult.REMOVE);
        for (Element pre : body.select("pre")) {
            // HTML 파서가 여는 pre 태그 직후의 첫 줄바꿈 하나를 소비한다.
            if (pre.firstChild() instanceof TextNode text && text.getWholeText().startsWith("\n")) {
                text.text("\n" + text.getWholeText());
            }
        }
        return new Cleaner(ALLOWED_HTML).clean(document).body().html().trim();
    }

    private static void retainNumbers(Element element, String... attributes) {
        for (String attribute : attributes) {
            if (!DECIMAL.matcher(element.attr(attribute)).matches()) element.removeAttr(attribute);
        }
    }

    private static boolean validateMediaSrc(Element element, boolean image, boolean rewriteUploads) {
        String src = element.attr("src").strip();
        if (image && RASTER_DATA.matcher(src).matches()) {
            element.attr("src", src);
            return true;
        }
        ParsedAddress parsed = parseAddress(src);
        if (rewriteUploads && parsed != null && isHttp(parsed.uri())) {
            URI address = parsed.uri();
            String path = address.getRawPath();
            int uploadStart = path.indexOf("/uploads/");
            if (uploadStart >= 0) {
                // URL 접두부만 떼어 내고 쿼리와 프래그먼트는 보존한다.
                String relative = path.substring(uploadStart)
                        + (address.getRawQuery() == null ? "" : "?" + address.getRawQuery())
                        + (address.getRawFragment() == null ? "" : "#" + address.getRawFragment());
                parsed = parseAddress(relative);
            }
        }

        if (parsed != null && (isHttp(parsed.uri()) || isLocalMedia(parsed.uri(), image))) {
            element.attr("src", parsed.value());
            return true;
        }
        element.removeAttr("src");
        return false;
    }

    private static ParsedAddress parseAddress(String value) {
        if (value.isEmpty() || value.startsWith("//") || value.indexOf('\\') >= 0
                || value.codePoints().anyMatch(Character::isISOControl)) return null;
        int schemeEnd = httpSchemePrefixLength(value);
        String candidate = schemeEnd > 0 ? encodeHttpRest(value, schemeEnd) : value;
        try {
            URI address = new URI(candidate);
            String rawPath = address.getRawPath();
            if (rawPath != null && (rawPath.contains("/uploads/") || rawPath.startsWith("/images/"))
                    && !isSafeMediaPath(address.getPath())) return null;
            return new ParsedAddress(candidate, address);
        } catch (URISyntaxException ex) {
            return null;
        }
    }

    private static int httpSchemePrefixLength(String value) {
        if (value.regionMatches(true, 0, "http://", 0, 7)) return 7;
        if (value.regionMatches(true, 0, "https://", 0, 8)) return 8;
        return -1;
    }

    private static String encodeHttpRest(String value, int schemeEnd) {
        int restStart = -1;
        for (int i = schemeEnd; i < value.length(); i++) {
            char ch = value.charAt(i);
            if (ch == '/' || ch == '?' || ch == '#') {
                restStart = i;
                break;
            }
        }
        if (restStart < 0) return value;

        StringBuilder out = null;
        boolean inFragment = false;
        for (int i = restStart; i < value.length(); ) {
            int cp = value.codePointAt(i);
            int charCount = Character.charCount(cp);
            boolean shouldEncode = false;
            if (cp == '#') {
                if (inFragment) shouldEncode = true;
                else inFragment = true;
            } else if (isEncodableHttpChar(cp)) {
                shouldEncode = true;
            }
            if (shouldEncode) {
                if (out == null) {
                    out = new StringBuilder(value.length() + 16);
                    out.append(value, 0, i);
                }
                appendPercentEncoded(out, value, i, i + charCount);
            } else if (out != null) {
                out.appendCodePoint(cp);
            }
            i += charCount;
        }
        return out == null ? value : out.toString();
    }

    private static boolean isEncodableHttpChar(int cp) {
        return switch (cp) {
            case ' ', '"', '<', '>', '[', ']', '^', '`', '{', '|', '}' -> true;
            default -> Character.isSpaceChar(cp);
        };
    }

    private static void appendPercentEncoded(StringBuilder out, String value, int start, int end) {
        byte[] bytes = value.substring(start, end).getBytes(StandardCharsets.UTF_8);
        for (byte b : bytes) {
            out.append('%')
                    .append(HEX[(b >>> 4) & 0x0F])
                    .append(HEX[b & 0x0F]);
        }
    }

    private static boolean isHttp(URI address) {
        if (address == null || address.getRawAuthority() == null || address.getScheme() == null) return false;
        String scheme = address.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) return false;
        return address.getHost() != null || hasNonEmptyAuthorityHost(address.getRawAuthority());
    }

    private static boolean hasNonEmptyAuthorityHost(String rawAuthority) {
        int at = rawAuthority.lastIndexOf('@');
        String hostPort = at >= 0 ? rawAuthority.substring(at + 1) : rawAuthority;
        if (hostPort.isEmpty()) return false;
        String host = hostPort.startsWith("[") ? hostPort : hostPort.split(":", 2)[0];
        return !host.isEmpty();
    }

    private static boolean isLocalMedia(URI address, boolean image) {
        if (address == null || address.isAbsolute() || address.getRawAuthority() != null) return false;
        String rawPath = address.getRawPath();
        return rawPath.startsWith("/uploads/") && rawPath.length() > "/uploads/".length()
                || image && rawPath.startsWith("/images/") && rawPath.length() > "/images/".length();
    }

    private static boolean isSafeMediaPath(String path) {
        // 디코딩 후에도 이스케이프가 남으면 다음 디코딩에서 경로가 달라질 수 있다.
        return !path.contains("..") && path.indexOf('\\') < 0
                && !PERCENT_ESCAPE.matcher(path).find() && path.codePoints().noneMatch(Character::isISOControl);
    }
}
