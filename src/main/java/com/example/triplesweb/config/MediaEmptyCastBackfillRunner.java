package com.example.triplesweb.config;

import com.example.triplesweb.service.MediaEmptyCastBackfill;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 배포 직후 이미 올라온 영상의 빈 출연만 한 번 채운다. */
@Slf4j
@Component
@Profile("!test")
@ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "true")
@RequiredArgsConstructor
public class MediaEmptyCastBackfillRunner {
    private final MediaEmptyCastBackfill backfill;

    @EventListener(ApplicationReadyEvent.class)
    public void fillInBackground() {
        Thread worker = new Thread(() -> {
            try {
                backfill.fillOnce();
            } catch (RuntimeException ex) {
                log.warn("빈 출연 채우기를 건너뜁니다: {}", ex.getMessage());
            }
        }, "media-empty-cast-backfill");
        worker.setDaemon(true);
        worker.start();
    }
}
