package com.example.triplesweb.media;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

class SocialMediaLinksTest {
    @Test
    void acceptsLegacyKeysAndGeneratedKeys() {
        assertThat(SocialMediaLinks.isStorageKey("ig:Ab-c_1")).isTrue();
        assertThat(SocialMediaLinks.isStorageKey("tt:12345")).isTrue();
        String token = SocialMediaLinks.newToken();
        assertThat(token).matches("[a-f0-9]{20}").isNotEqualTo(SocialMediaLinks.newToken());
        assertThat(SocialMediaLinks.isStorageKey(SocialMediaLinks.storageKey(MediaProvider.TIKTOK, token))).isTrue();
        assertThat(SocialMediaLinks.isStorageKey("tt:" + "x".repeat(29))).isFalse();
        assertThat(SocialMediaLinks.isStorageKey("ig:../x")).isFalse();
        assertThat(SocialMediaLinks.isStorageKey("abcdefghijk")).isFalse();
    }

    @Test
    void validatesOptionalPlatformLinksWithoutResolvingThem() {
        assertThat(SocialMediaLinks.sourceUrl(MediaProvider.TIKTOK, "  https://vm.tiktok.com/share/  "))
                .isEqualTo("https://vm.tiktok.com/share/");
        assertThat(SocialMediaLinks.sourceUrl(MediaProvider.INSTAGRAM, "https://instagram.com/reel/Abc"))
                .isEqualTo("https://instagram.com/reel/Abc");
        assertThat(SocialMediaLinks.sourceUrl(MediaProvider.TIKTOK, " ")).isNull();
        for (String invalid : new String[]{"http://tiktok.com/a", "https://tiktok.com.evil.test/a",
                "https://tiktok.com@evil.test/a", "https://evil.test@tiktok.com/a",
                "https://instagram.com/reel/Abc", "https://tiktok.com/" + "x".repeat(512),
                "javascript:alert(1)", "https://tiktok.com:8443/a", "https://틱톡.com/a"}) {
            assertThatIllegalArgumentException().isThrownBy(() -> SocialMediaLinks.sourceUrl(MediaProvider.TIKTOK, invalid));
        }
    }
}
