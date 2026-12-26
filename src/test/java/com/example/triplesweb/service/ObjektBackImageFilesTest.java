package com.example.triplesweb.service;

import com.example.triplesweb.entity.SavedMeta;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ObjektBackImageFilesTest {
    @TempDir Path temp;
    private final FileStorageService storage = mock(FileStorageService.class);
    private final ObjektBackImageFiles files = new ObjektBackImageFiles(storage);

    @Test void checksTheImageContentsBeforeCallingFileStorage() throws Exception {
        byte[] png = image("png");
        var fake = new MockMultipartFile("files", "member.png", "image/png", new byte[]{0, 1, 2});
        var mismatched = new MockMultipartFile("files", "member.jpg", "image/jpeg", png);
        var truncated = new MockMultipartFile("files", "member.png", "image/png", java.util.Arrays.copyOf(png, 32));
        assertThatThrownBy(() -> files.save(fake)).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> files.save(mismatched)).isInstanceOf(IOException.class);
        assertThatThrownBy(() -> files.save(truncated)).isInstanceOf(IOException.class);
        verifyNoInteractions(storage);
        var valid = new MockMultipartFile("files", "member.png", "image/png", png);
        when(storage.saveWithMeta(valid, "objekt-back")).thenReturn(SavedMeta.builder().url("/uploads/member.png").build());
        assertThat(files.save(valid)).isEqualTo("/uploads/member.png");
        verify(storage).saveWithMeta(valid, "objekt-back");
    }

    @Test void servesARealUploadAsAnAttachmentAndRejectsPathsOutsideTheRoot() throws Exception {
        Path root = Files.createDirectory(temp.resolve("uploads"));
        byte[] png = image("png");
        Path upload = Files.write(root.resolve("member.png"), png);
        var outside = Files.write(temp.resolve("outside.png"), png);
        when(storage.resolvePhysicalPath("/uploads/")).thenReturn(root);
        when(storage.resolvePhysicalPath("/uploads/member.png")).thenReturn(upload);
        when(storage.resolvePhysicalPath("/uploads/outside.png")).thenReturn(outside);
        var response = new MockHttpServletResponse();
        files.download("/uploads/member.png", "Sample SeoYeon 001Z", response);
        assertThat(response.getContentType()).isEqualTo("image/png");
        assertThat(response.getHeader("Content-Disposition")).contains("attachment", "Sample-SeoYeon-001Z-back.png");
        assertThat(response.getContentAsByteArray()).isEqualTo(png);
        assertThatThrownBy(() -> files.download("/uploads/outside.png", "card", new MockHttpServletResponse()))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> files.download("/uploads//member.png", "card", new MockHttpServletResponse()))
                .isInstanceOf(ResponseStatusException.class);
    }

    private static byte[] image(String format) throws IOException {
        var bytes = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB), format, bytes);
        return bytes.toByteArray();
    }
}
