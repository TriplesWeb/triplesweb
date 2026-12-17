package com.example.triplesweb.util;

import java.util.regex.Pattern;

public final class XPostId {
    private static final Pattern STATUS_URL = Pattern.compile(
            "(?i)https?://(?:www\\.)?(?:x\\.com|twitter\\.com)/(?:[a-z0-9_]+/status|i/web/status)/([0-9]{1,20})(?=[/?#\\s)\"<>.,!;\\]]|$)");

    private XPostId() {}

    /** 업로드 설명에서 부모 URL은 첫 번째, 미디어 답글 URL은 그 뒤에 둔다. */
    public static String parentFromDescription(String description) {
        if (description == null) return "";
        var match = STATUS_URL.matcher(description);
        if (!match.find()) return "";
        return match.group(1).replaceFirst("^0+", "");
    }
}
