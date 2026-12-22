package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class SocialMediaUploadFilesTest {
    private final FileStorageService storage = mock(FileStorageService.class);
    private final SocialMediaUploadFiles files = new SocialMediaUploadFiles(storage);

    @Test
    void requiresSupportedExtensionsAndMatchingSignatures() throws Exception {
        byte[] mp4 = {0, 0, 0, 24, 'f', 't', 'y', 'p'};
        for (String name : new String[]{"clip.MP4", "clip.mov", "clip.m4v"}) {
            files.validate(new MockMultipartFile("video", name, "video/mp4", mp4), false);
        }
        for (String name : new String[]{"clip.exe", "clip.webm"}) {
            assertThatThrownBy(() -> files.validate(new MockMultipartFile("video", name, "video/mp4", mp4), false))
                    .isInstanceOfSatisfying(ResponseStatusException.class, error ->
                            assertThat(error.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE));
        }
        assertThatThrownBy(() -> files.validate(new MockMultipartFile("cover", "fake.png", "image/png", mp4), true))
                .isInstanceOfSatisfying(ResponseStatusException.class, error ->
                        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.UNSUPPORTED_MEDIA_TYPE));
        assertThatThrownBy(() -> files.validate(new MockMultipartFile("video", "clip.mp4", "video/mp4", new byte[0]), false))
                .isInstanceOfSatisfying(ResponseStatusException.class, error ->
                        assertThat(error.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }

    @Test
    void rejectsOversizedFilesWithoutReadingThem() {
        MultipartFile file = mock(MultipartFile.class);
        when(file.getSize()).thenReturn(files.maxVideoBytes() + 1, files.maxCoverBytes() + 1);
        for (boolean cover : new boolean[]{false, true}) {
            assertThatThrownBy(() -> files.validate(file, cover))
                    .isInstanceOfSatisfying(ResponseStatusException.class, error ->
                            assertThat(error.getStatusCode()).isEqualTo(HttpStatus.PAYLOAD_TOO_LARGE));
        }
    }

    @Test
    void neverDeletesPathsOutsideTheExpectedUploadDirectories() {
        files.delete("/uploads/videos/media-social/../../other.mp4", "/uploads/images/archive/a.jpg");
        files.delete("https://other.test/uploads/videos/media-social/2026-12-21/a.mp4", "/uploads/images/media-social/a.svg");
        files.delete(null, null);
        verifyNoInteractions(storage);
    }
}
