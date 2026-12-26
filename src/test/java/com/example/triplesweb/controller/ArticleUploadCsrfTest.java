package com.example.triplesweb.controller;

import com.example.triplesweb.SecurityConfig;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.entity.SavedMeta;
import com.example.triplesweb.service.ArticleUploadPolicy;
import com.example.triplesweb.service.FileStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = ArticleUploadController.class)
@Import({SecurityConfig.class, ArticleUploadPolicy.class})
class ArticleUploadCsrfTest {
    @Autowired MockMvc mvc;
    @MockitoBean FileStorageService storage;

    private MockMultipartFile file() {
        return new MockMultipartFile("file", "triples.png", "image/png", new byte[]{1, 2, 3});
    }

    private SavedMeta meta() {
        return SavedMeta.builder()
                .originalName("triples.png")
                .savedName("images/trade/2026-10-31/uuid.png")
                .url("/uploads/images/trade/2026-10-31/uuid.png")
                .size(3)
                .fileType("image/png")
                .mediaType(MediaType.IMAGE)
                .build();
    }

    @Test void uploadWithoutCsrfIsForbidden() throws Exception {
        mvc.perform(multipart("/api/cosmo/trade/files").file(file()))
                .andExpect(status().isForbidden());
        verifyNoInteractions(storage);
    }

    @Test void uploadWithValidCsrfSucceeds() throws Exception {
        when(storage.saveWithMeta(any(), eq("trade"))).thenReturn(meta());
        mvc.perform(multipart("/api/cosmo/trade/files")
                        .file(file())
                        .with(csrf()))
                .andExpect(status().isOk());
        mvc.perform(multipart("/api/article/trade/uploadFile").file(file()).with(csrf()))
                .andExpect(status().isOk());
        verify(storage, org.mockito.Mockito.times(2)).saveWithMeta(any(), eq("trade"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"jpg", "jpeg", "jfif", "png", "gif", "webp", "bmp", "heic", "heif", "avif",
            "mp4", "mov", "m4v", "avi", "mkv", "webm", "JPG", "WEBM"})
    void acceptsSupportedExtensions(String extension) throws Exception {
        var upload = new MockMultipartFile("file", "test." + extension, null, new byte[]{1});
        mvc.perform(multipart("/api/cosmo/sell/files").file(upload).with(csrf()))
                .andExpect(status().isOk());
        verify(storage).saveWithMeta(any(), eq("sell"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"test.svg", "test.html", "test", "test.", "test.jpg.html"})
    void rejectsUnsupportedExtensions(String filename) throws Exception {
        var upload = new MockMultipartFile("file", filename, null, new byte[]{1});
        mvc.perform(multipart("/api/article/trade/uploadFile").file(upload).with(csrf()))
                .andExpect(status().isUnsupportedMediaType())
                .andExpect(content().contentType("text/plain;charset=UTF-8"))
                .andExpect(content().string("지원하지 않는 파일 형식입니다."));
        verifyNoInteractions(storage);
    }

    @ParameterizedTest
    @CsvSource({"test.jpg,20", "test.mp4,100"})
    void rejectsOversizedFiles(String filename, long limitMb) throws Exception {
        var upload = new MockMultipartFile("file", filename, null, new byte[]{1}) {
            @Override public long getSize() { return limitMb * 1024 * 1024 + 1; }
        };
        mvc.perform(multipart("/api/cosmo/trade/files").file(upload).with(csrf()))
                .andExpect(status().isPayloadTooLarge());
        verifyNoInteractions(storage);
    }

    @Test void legacyUploadRejectsOtherCategories() throws Exception {
        mvc.perform(multipart("/api/article/free/uploadFile").file(file()).with(csrf()))
                .andExpect(status().isNotFound());
        verifyNoInteractions(storage);
    }

    @Test void rejectsEmptyValidFileWithNoStorePlainText() throws Exception {
        var empty = new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);
        mvc.perform(multipart("/api/cosmo/trade/files").file(empty).with(csrf()))
                .andExpect(status().isBadRequest())
                .andExpect(header().string("Cache-Control", "no-store"))
                .andExpect(content().contentType("text/plain;charset=UTF-8"))
                .andExpect(content().string("빈 파일은 업로드할 수 없습니다."));
        verifyNoInteractions(storage);
    }
}
