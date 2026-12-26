package com.example.triplesweb.service;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
class SearchSuggestionRefresh {
    private final SiteSearchService search;

    @EventListener(ApplicationReadyEvent.class)
    @Scheduled(fixedDelay = 300000, initialDelay = 300000)
    public void refresh() {
        search.refreshSuggestions();
    }
}
