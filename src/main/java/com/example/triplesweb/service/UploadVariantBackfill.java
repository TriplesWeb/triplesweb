package com.example.triplesweb.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.context.WebServerInitializedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 앱이 뜬 뒤 한 번, 미리보기·카드 변형이 아직 없는 최신 사진 몇 장을 낮은 우선순위로 미리 만든다.
 * 요청이 처음 들어올 때 만들면 사용자가 3~9초를 기다리므로(Pi 4 기준) 그 비용을 한가한 때로 옮긴다.
 * 한 장씩 만들고 사이에 쉬어서 CPU 점유를 제한하며, 상한 개수까지만 처리한다.
 */
@Component
public class UploadVariantBackfill {
    private static final Logger log = LoggerFactory.getLogger(UploadVariantBackfill.class);

    private final UploadImageResizeService resize;
    private final Path uploadRoot;
    private final boolean enabled;
    private final int limit;
    private final long pauseMillis;
    private final long initialDelayMillis;
    private volatile boolean started;

    public UploadVariantBackfill(
            UploadImageResizeService resize,
            @Value("${file.upload-dir}") String uploadDir,
            @Value("${upload.variant.backfill.enabled:false}") boolean enabled,
            @Value("${upload.variant.backfill.limit:300}") int limit,
            @Value("${upload.variant.backfill.pause-ms:200}") long pauseMillis,
            @Value("${upload.variant.backfill.initial-delay-ms:60000}") long initialDelayMillis) {
        this.resize = resize;
        this.uploadRoot = Path.of(uploadDir).toAbsolutePath().normalize();
        this.enabled = enabled;
        this.limit = limit;
        this.pauseMillis = pauseMillis;
        this.initialDelayMillis = initialDelayMillis;
    }

    @EventListener
    public void onWebServerReady(WebServerInitializedEvent event) {
        if (!enabled || limit <= 0 || started
                || "management".equals(event.getApplicationContext().getServerNamespace())) return;
        started = true;
        Thread worker = new Thread(() -> {
            try {
                Thread.sleep(initialDelayMillis);
                run();
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
        }, "upload-variant-backfill");
        worker.setDaemon(true);
        worker.setPriority(Thread.MIN_PRIORITY);
        worker.start();
    }

    /** @return 새 변형을 만든 사진 수 */
    int run() throws InterruptedException {
        List<Path> candidates = missingVariants();
        int generated = 0;
        for (Path original : candidates) {
            try {
                if (resize.ensureStandardVariants(original)) generated++;
            } catch (IOException | RuntimeException ex) {
                log.warn("이미지 변형 사전 생성 실패 {}: {}", original.getFileName(), ex.toString());
            }
            Thread.sleep(pauseMillis);
        }
        if (!candidates.isEmpty()) log.info("이미지 변형 사전 생성: 후보 {}장 중 {}장 생성", candidates.size(), generated);
        return generated;
    }

    /** 변형이 없는 원본을 최근 수정 순으로 limit개까지 고른다. thumbs 아래는 건너뛴다. */
    List<Path> missingVariants() {
        if (!Files.isDirectory(uploadRoot)) return List.of();
        record Candidate(Path path, long modified) {}
        List<Candidate> found = new ArrayList<>();
        try {
            Files.walkFileTree(uploadRoot, new SimpleFileVisitor<>() {
                @Override
                public FileVisitResult preVisitDirectory(Path dir, BasicFileAttributes attrs) {
                    boolean thumbs = dir.getParent() != null && dir.getParent().equals(uploadRoot)
                            && dir.getFileName().toString().equals("thumbs");
                    return thumbs ? FileVisitResult.SKIP_SUBTREE : FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) {
                    String name = file.getFileName().toString();
                    if (attrs.isRegularFile() && !attrs.isSymbolicLink() && UploadImageResizeService.supportsVariant(name)
                            && !UploadImageResizeService.isVariantFilename(name)) {
                        found.add(new Candidate(file, attrs.lastModifiedTime().toMillis()));
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) {
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException ex) {
            log.warn("업로드 폴더를 훑지 못했습니다: {}", ex.toString());
            return List.of();
        }
        found.sort(Comparator.comparingLong(Candidate::modified).reversed());
        List<Path> missing = new ArrayList<>();
        for (Candidate candidate : found) {
            if (missing.size() >= limit) break;
            try {
                if (resize.findCachedJpegVariant(candidate.path(), UploadImageResizeService.CARD_WIDTH) == null) {
                    missing.add(candidate.path());
                }
            } catch (IOException ignored) {
                // 읽을 수 없는 파일은 건너뛴다.
            }
        }
        return missing;
    }
}
