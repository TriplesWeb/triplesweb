package com.example.triplesweb.controller;

import com.example.triplesweb.service.PublicArticlePhotos;
import com.example.triplesweb.service.PublicArticlePhotos.RejectedPhoto;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

@RestController
@Slf4j
public class PublicArticlePhotoController {
    private final PublicArticlePhotos photos;
    private final boolean enabled;

    public PublicArticlePhotoController(PublicArticlePhotos photos,
                                        @Value("${upload.public.enabled:true}") boolean enabled) {
        this.photos = photos;
        this.enabled = enabled;
    }

    @PostMapping({"/api/cosmo/trade/files", "/api/cosmo/sell/files"})
    public ResponseEntity<?> upload(HttpServletRequest request) {
        if (!enabled) return error(403, "사진 첨부가 꺼져 있습니다.");
        try {
            var parts = request.getParts();
            if (parts.size() != 1) return error(400, "사진 파일을 하나만 보내 주세요.");
            var file = parts.iterator().next();
            if (!"file".equals(file.getName()) || file.getSubmittedFileName() == null) {
                return error(400, "사진 파일을 선택해 주세요.");
            }
            return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(Map.of("url", photos.upload(file)));
        } catch (RejectedPhoto ex) {
            return error(ex.status(), ex.getMessage());
        } catch (ServletException ex) {
            return error(400, "사진 업로드 요청을 읽을 수 없습니다.");
        } catch (IOException | RuntimeException ex) {
            log.warn("게시글 사진을 저장하지 못했습니다.", ex);
            return error(500, "사진을 저장하지 못했습니다.");
        }
    }

    private static ResponseEntity<String> error(int status, String message) {
        var response = ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8));
        if (status == 503) response.header(HttpHeaders.RETRY_AFTER, "2");
        return response.body(message);
    }
}
