package com.example.triplesweb.config;

import com.example.triplesweb.service.MediaService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 배포 직후 기존 영상의 탭을 다시 맞춘다.
 * 쇼츠 목록에 있는 영상은 멤버 채널과 제목 규칙보다 먼저 Shorts 탭으로 보낸다.
 */
@Slf4j
@Component
@Order(3)
@Profile("!test")
@RequiredArgsConstructor
public class MediaTabReclassifyRunner implements ApplicationRunner {
    private final MediaService media;

    @Override
    public void run(ApplicationArguments args) {
        try {
            int changed = media.reclassifyStoredTabs();
            if (changed > 0) log.info("Reclassified {} media tabs", changed);
            int subsections = media.classifyInitializedSubsections();
            if (subsections > 0) log.info("Classified {} media subsections", subsections);
            Thread worker = new Thread(() -> {
                try {
                    int moved = media.promoteThumbnailShorts();
                    if (moved > 0) log.info("Moved {} shorts by thumbnail", moved);
                } catch (RuntimeException ex) {
                    log.warn("Shorts thumbnail pass skipped: {}", ex.getMessage());
                }
            }, "media-shorts-thumbnails");
            worker.setDaemon(true);
            worker.start();
        } catch (RuntimeException ex) {
            log.warn("Media tab reclassify skipped: {}", ex.getMessage());
        }
    }
}
