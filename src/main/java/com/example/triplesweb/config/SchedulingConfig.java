package com.example.triplesweb.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import com.example.triplesweb.service.BaseObjektTransfers;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "app.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class SchedulingConfig {
    /** 외부 영상 목록을 읽는 동안 다른 주기 작업의 기본 스레드를 점유하지 않는다. */
    @Bean("mediaSyncScheduler")
    ThreadPoolTaskScheduler mediaSyncScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("media-sync-");
        return scheduler;
    }

    @Bean("taskScheduler")
    ThreadPoolTaskScheduler taskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("scheduled-");
        return scheduler;
    }

    @Bean("baseObjektTransferScheduler")
    @ConditionalOnProperty(name = "objekt.transfers.base-enabled", havingValue = "true")
    ThreadPoolTaskScheduler baseObjektTransferScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("base-objekt-transfers-");
        return scheduler;
    }

    @Bean
    @ConditionalOnProperty(name = "objekt.transfers.base-enabled", havingValue = "true")
    BaseObjektTransferPolling baseObjektTransferPolling(BaseObjektTransfers transfers) {
        return new BaseObjektTransferPolling(transfers);
    }

    record BaseObjektTransferPolling(BaseObjektTransfers transfers) {
        @Scheduled(fixedDelayString = "${objekt.transfers.base-poll-ms:5000}", initialDelay = 1000,
                scheduler = "baseObjektTransferScheduler")
        public void poll() {
            transfers.poll();
        }
    }

    @Bean("objektMintScheduler")
    @ConditionalOnProperty(name = "objekt.mints.chain-enabled", havingValue = "true")
    ThreadPoolTaskScheduler objektMintScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("objekt-mints-");
        return scheduler;
    }
}
