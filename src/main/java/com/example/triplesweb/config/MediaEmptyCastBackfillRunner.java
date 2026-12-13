package com.example.triplesweb.config;

import com.example.triplesweb.service.MediaEmptyCastBackfill;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** 상태가 끝나 있으면 바로 반환한다. 이번 배포 마이그레이션은 끝난 상태로 넣어 기존 출연을 고치지 않는다. */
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
