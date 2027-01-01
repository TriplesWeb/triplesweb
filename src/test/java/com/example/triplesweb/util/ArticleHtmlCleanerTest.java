package com.example.triplesweb.util;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Comment;
import org.jsoup.nodes.Element;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArticleHtmlCleanerTest {

    @Test
    void stripsEditorChromeAndNormalizesUploadSrc() {
        String html = """
                <div class="content-media">
                  <img src="https://example.com/uploads/images/free/2026-10-24/a.jpg" data-saved-name="a.jpg">
                  <span class="remove-btn">×</span>
                </div>
                <p>본문</p>
                """;

        String cleaned = ArticleHtmlCleaner.clean(html);

        assertFalse(cleaned.contains("remove-btn"));
        assertFalse(cleaned.contains("content-media"));
        assertTrue(cleaned.contains("src=\"/uploads/images/free/2026-10-24/a.jpg\""));
        assertTrue(cleaned.contains("<p>본문</p>"));
    }

    @Test
    void blankMarkupHasNoVisibleContentAndMatchesTheSameText() {
        assertFalse(ArticleHtmlCleaner.hasVisibleContent("<p><br></p>"));
        assertTrue(ArticleHtmlCleaner.hasVisibleContent("<p>본문</p>"));
        assertTrue(ArticleHtmlCleaner.hasVisibleContent("<img src=\"/uploads/a.jpg\">"));
        assertEquals(ArticleHtmlCleaner.fingerprint("<p>같은 글</p>"),
                ArticleHtmlCleaner.fingerprint("<div class=\"content-media\"><p>같은 글</p></div>"));
    }

    @Test
    void emptyInputReturnsEmpty() {
        assertEquals("", ArticleHtmlCleaner.clean(null));
        assertEquals("", ArticleHtmlCleaner.clean("   "));
    }

    @Test
    void removesNonContentSubtreesAndKeepsTextFromUnsupportedWrappers() {
        String cleaned = ArticleHtmlCleaner.clean("""
                <section><custom-box><p style="color:red" class="theme" id="message" name="message"
                  data-state="open" onclick="void(0)"><strong>본문</strong></p></custom-box>
                  <img src="/images/sample.jpg" alt="사진" OnError="void(0)">
                  <div class="remove-btn"><b>편집 버튼</b></div>
                  <div><script>script marker</script><style>style marker</style>
                    <template><div>template marker</div></template>
                    <noscript><div>noscript marker</div></noscript>
                    <iframe>iframe marker</iframe><object><div>object marker</div></object>
                    <svg><text>svg marker</text></svg><math><mi>math marker</mi></math>
                    <!-- comment marker -->
                  </div>
                </section>
                """);
        Element body = Jsoup.parseBodyFragment(cleaned).body();
        assertThat(body.children()).extracting(Element::normalName).containsExactly("p", "img", "div");
        assertThat(body.select("p, p strong, div")).allSatisfy(element -> assertThat(element.attributes()).isEmpty());
        assertThat(body.selectFirst("img").attributes().asList()).extracting(attribute -> attribute.getKey())
                .containsExactlyInAnyOrder("src", "alt");
        assertEquals("본문", body.text());
        body.traverse((node, depth) -> assertFalse(node instanceof Comment));
        assertFalse(ArticleHtmlCleaner.hasVisibleContent("<script>void(0)</script>"));
        assertEquals(cleaned, ArticleHtmlCleaner.clean(cleaned));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "  JaVaScRiPt&colon;void(0)  ", "jav&#x09;ascript:void(0)", "&#x0a;JavaScript:void(0)",
            "https&#9;://example.test/a", "&#x01;https://example.test/a",
            "//example.test/uploads/a", "///uploads/a", "relative/file.jpg",
            "/uploads/../a", "/images/.%2e/a", "/uploads/%252e%252e/a", "/uploads/%5c/a",
            "/uploads/dir\\a", "https://example.test/uploads/%2E%2e/a",
            "data:image/svg+xml;base64,PHN2Zz4=", "data:text/html;base64,eA=="
    })
    void rejectsDisallowedAddresses(String address) {
        String html = """
                <p><a href="%1$s"><b>링크 글자</b></a></p>
                <img src="%1$s"><video src="%1$s"><source src="%1$s"></video>
                """.formatted(address);
        Element body = Jsoup.parseBodyFragment(ArticleHtmlCleaner.clean(html)).body();
        assertThat(body.select("a, img, video, source")).isEmpty();
        assertEquals("링크 글자", body.selectFirst("p > b").text());
    }

    @Test
    void preservesFormattingTablesAndSupportedMedia() {
        String html = """
                <h2>제목</h2>
                <p>첫째 줄<br>둘째 줄  <em>강조</em>  1 &lt; 2 &amp; 3</p>
                <pre>

                들여쓰기
                  두 칸</pre>
                <table><caption>표</caption><thead><tr><th colspan="2" rowspan="-1">머리</th></tr></thead>
                <tbody><tr><td rowspan="2" colspan="two">셀</td></tr></tbody></table>
                <a href=" HTTPS://example.test/?a=1&amp;b=2 " target="_self" rel="opener">링크</a>
                <img src="https://example.test/uploads/picture.jpg" alt="첨부" width="100" height="1em">
                <img src="data:image/png;base64,aW1hZ2U=" alt="붙여 넣기">
                <video autoplay width="+320" height="180" src="data:video/mp4;base64,eA==">
                  <source src="/uploads/clip.mp4" type="video/mp4" media="screen">
                  <source src="https://example.test/clip.webm" type="audio/webm">
                </video>
                <source src="/uploads/orphan.mp4">
                """;
        String cleaned = ArticleHtmlCleaner.clean(html);
        Element body = Jsoup.parseBodyFragment(cleaned).body();
        assertThat(cleaned).contains("<p>첫째 줄<br>둘째 줄  <em>강조</em>  1 &lt; 2 &amp; 3</p>\n");
        assertEquals("첫째 줄 둘째 줄 강조 1 < 2 & 3", body.selectFirst("p").text());
        assertEquals("\n들여쓰기\n  두 칸", body.selectFirst("pre").wholeText());
        assertThat(body.selectFirst("th").attributes().asList()).extracting(attribute -> attribute.getKey())
                .containsExactly("colspan");
        assertEquals("2", body.selectFirst("td").attr("rowspan"));
        assertFalse(body.selectFirst("td").hasAttr("colspan"));
        Element link = body.selectFirst("a");
        assertEquals("HTTPS://example.test/?a=1&b=2", link.attr("href"));
        assertEquals("_blank", link.attr("target"));
        assertEquals("noopener noreferrer nofollow ugc", link.attr("rel"));
        assertThat(link.attributes().asList()).extracting(attribute -> attribute.getKey())
                .containsExactlyInAnyOrder("href", "target", "rel");
        assertThat(body.selectFirst("img").attributes().asList()).extracting(attribute -> attribute.getKey())
                .containsExactlyInAnyOrder("src", "alt", "width");
        assertEquals("/uploads/picture.jpg", body.selectFirst("img").attr("src"));
        assertEquals("data:image/png;base64,aW1hZ2U=", body.select("img").get(1).attr("src"));
        assertThat(body.selectFirst("video").attributes().asList()).extracting(attribute -> attribute.getKey())
                .containsExactlyInAnyOrder("height", "controls");
        assertThat(body.select("video > source")).hasSize(2).isEqualTo(body.select("source"));
        assertThat(body.selectFirst("source").attributes().asList()).extracting(attribute -> attribute.getKey())
                .containsExactlyInAnyOrder("src", "type");
        assertEquals("video/mp4", body.selectFirst("source").attr("type"));
        assertFalse(body.select("source").get(1).hasAttr("type"));
        assertEquals(Set.of("/uploads/picture.jpg", "/uploads/clip.mp4"), HtmlMediaParser.extractUploadUrls(cleaned));
        assertEquals(cleaned, ArticleHtmlCleaner.clean(cleaned));
        assertEquals("1 < 2 & 3\n", ArticleHtmlCleaner.fingerprint("1 < 2 & 3"));
    }

    @Test
    void normalizedMalformedTableIsStable() {
        String cleaned = ArticleHtmlCleaner.clean("<table><p><pre>\n\n본문</pre></p></table>");
        Element body = Jsoup.parseBodyFragment(cleaned).body();
        assertEquals("\n본문", body.selectFirst("pre").wholeText());
        assertThat(body.select("table pre")).isEmpty();
        assertEquals(cleaned, ArticleHtmlCleaner.clean(cleaned));
    }

    @Test
    void keepsVideoWithOwnSourceAndDropsVideosWithOnlyUnsupportedSources() {
        Element body = Jsoup.parseBodyFragment(ArticleHtmlCleaner.clean("""
                <video src="http://example.test/uploads/clip.mp4?version=1#t=2" autoplay></video>
                <video><source src="/images/not-a-video.mp4"></video>
                <video><div><source src="/uploads/not-a-direct-source.mp4"></div></video>
                """)).body();
        assertThat(body.select("video")).hasSize(1);
        Element video = body.selectFirst("video");
        assertEquals("/uploads/clip.mp4?version=1#t=2", video.attr("src"));
        assertTrue(video.hasAttr("controls"));
        assertFalse(video.hasAttr("autoplay"));
    }

    @Test
    void percentEncodesBrowserAllowedCharactersInHttpUrlsAndPreservesValidation() {
        String cleaned = ArticleHtmlCleaner.clean("""
                <p><a href="https://example.test/path with space/a|b?q=[1]&amp;v={2}^`#sec#2">외부 링크</a></p>
                <p><a href="http://[::1]:8080/items [1]?filter=a|b">IPv6 링크</a></p>
                <img src="https://cdn.example.test/folder 1/pic|a[2].png?opt={x}^`">
                <img src="https://example.test/uploads/images/photo [1].jpg?v=a|b">
                <video><source src="https://cdn.example.test/video 1|a.mp4?k=[2]" type="video/mp4"></video>
                """);
        Element body = Jsoup.parseBodyFragment(cleaned).body();
        assertThat(body.select("a")).hasSize(2);
        assertEquals("https://example.test/path%20with%20space/a%7Cb?q=%5B1%5D&v=%7B2%7D%5E%60#sec%232",
                body.select("a").get(0).attr("href"));
        assertEquals("http://[::1]:8080/items%20%5B1%5D?filter=a%7Cb",
                body.select("a").get(1).attr("href"));
        assertThat(body.select("img")).hasSize(2);
        assertEquals("https://cdn.example.test/folder%201/pic%7Ca%5B2%5D.png?opt=%7Bx%7D%5E%60",
                body.select("img").get(0).attr("src"));
        assertEquals("/uploads/images/photo%20%5B1%5D.jpg?v=a%7Cb",
                body.select("img").get(1).attr("src"));
        assertEquals("https://cdn.example.test/video%201%7Ca.mp4?k=%5B2%5D",
                body.selectFirst("video > source").attr("src"));
        assertEquals(Set.of("/uploads/images/photo%20%5B1%5D.jpg?v=a%7Cb"),
                HtmlMediaParser.extractUploadUrls(cleaned));
        assertEquals(cleaned, ArticleHtmlCleaner.clean(cleaned));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://example .test/a",
            "http://user@/a",
            "https://example.test/a b\\c",
            "https://example.test/a b&#x09;c",
            "https://example.test/uploads/../a b.jpg",
            "https://example.test/uploads/%2e%2e/a [1].jpg",
            "https://example.test/uploads/%252e%252e/a|b.jpg"
    })
    void rejectsDisallowedCharactersEvenWithHttpEncoding(String address) {
        String html = "<p><a href=\"%1$s\">링크</a><img src=\"%1$s\"></p>".formatted(address);
        Element body = Jsoup.parseBodyFragment(ArticleHtmlCleaner.clean(html)).body();
        assertThat(body.select("a, img")).isEmpty();
        assertEquals("링크", body.selectFirst("p").text());
    }

    @Test
    void trimsOuterWhitespaceAndRemainsIdempotent() {
        String cleanedParagraph = ArticleHtmlCleaner.clean("  \n<p>본문</p>\n  ");
        assertEquals("<p>본문</p>", cleanedParagraph);
        assertEquals(cleanedParagraph, ArticleHtmlCleaner.clean(cleanedParagraph));

        String cleanedPre = ArticleHtmlCleaner.clean("  <pre>\n\n들여쓰기\n  두 칸</pre>  ");
        assertEquals("<pre>\n\n들여쓰기\n  두 칸</pre>", cleanedPre);
        assertEquals(cleanedPre, ArticleHtmlCleaner.clean(cleanedPre));

        String cleanedText = ArticleHtmlCleaner.clean("   글자   ");
        assertEquals("글자", cleanedText);
        assertEquals(cleanedText, ArticleHtmlCleaner.clean(cleanedText));
    }

    @Test
    void discardsRawTextAndMetadataSubtreesWithoutPromotingMarkup() {
        String cleaned = ArticleHtmlCleaner.clean("""
                <div><xmp><p>raw</p><a href="https://example.test/">link</a></xmp></div>
                <title>문서 제목</title>
                <applet>플러그인</applet>
                <p>유지할 글</p>
                """);
        Element body = Jsoup.parseBodyFragment(cleaned).body();
        assertThat(body.select("a, xmp, title, applet")).isEmpty();
        assertEquals("유지할 글", body.text());
        assertEquals(cleaned, ArticleHtmlCleaner.clean(cleaned));
        assertTrue(ArticleHtmlCleaner.hasVisibleCleanedContent(cleaned));
        assertFalse(ArticleHtmlCleaner.hasVisibleCleanedContent("<div></div>"));
    }
}
