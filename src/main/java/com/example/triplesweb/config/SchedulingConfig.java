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
    @Bean("mediaReviewScheduler")
    @ConditionalOnProperty(name = "spring.flyway.enabled", havingValue = "true")
    ThreadPoolTaskScheduler mediaReviewScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setThreadNamePrefix("media-external-review-");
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
