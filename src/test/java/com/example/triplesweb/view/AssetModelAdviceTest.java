package com.example.triplesweb.view;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AssetModelAdviceTest {

    @Test
    void jpegUploadsGetWidthVariants() {
        assertTrue(AssetModelAdvice.srcset("/uploads/a/b.jpg", "360,720").contains("/uploads/a/b.jpg?w=720 720w"));
    }

    @Test
    void webpAndNonUploadsKeepSingleOriginalUrl() {
        assertEquals("", AssetModelAdvice.srcset("/uploads/a/b.webp", "360,720"));
        assertEquals("", AssetModelAdvice.srcset("https://example.com/b.jpg", "360,720"));
        assertEquals("", AssetModelAdvice.srcset("/uploads/thumbs/b.jpg", "360,720"));
    }
}
