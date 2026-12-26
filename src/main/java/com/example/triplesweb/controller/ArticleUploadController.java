package com.example.triplesweb.controller;

import com.example.triplesweb.entity.SavedMeta;
import com.example.triplesweb.service.ArticleUploadPolicy;
import com.example.triplesweb.service.FileStorageService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * 게시글 작성·수정 폼/에디터용 파일 업로드 REST API.
 * URL: {@code POST /api/article/{category}/uploadFile}
 * 레이어: OK — FileStorageService만 사용한다.
 * 게시글 작성은 비로그인·비관리자도 가능하므로 업로드도 동일하게 공개한다.
 */
@RestController
@RequiredArgsConstructor
public class ArticleUploadController {

    private final FileStorageService fileStorageService;
    private final ArticleUploadPolicy uploadPolicy;

    // TODO: 다음 PR에서 이전 API 주소 매핑을 제거한다.
    @PostMapping({"/api/cosmo/{category:trade|sell}/files", "/api/article/{category:trade|sell}/uploadFile"})
    public ResponseEntity<?> upload(
            @PathVariable String category,
            @RequestParam("file") MultipartFile file
    ) throws IOException {
        var rejection = uploadPolicy.check(file);
        if (rejection != null) return uploadError(rejection.status(), rejection.message());
        if (file.isEmpty()) return uploadError(HttpStatus.BAD_REQUEST, "빈 파일은 업로드할 수 없습니다.");
        SavedMeta meta = fileStorageService.saveWithMeta(file, category);
        return ResponseEntity.ok(meta);
    }

    private ResponseEntity<String> uploadError(HttpStatus status, String message) {
        return ResponseEntity.status(status).cacheControl(CacheControl.noStore())
                .contentType(new MediaType("text", "plain", StandardCharsets.UTF_8)).body(message);
    }
}
