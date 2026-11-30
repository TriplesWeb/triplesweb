package com.example.triplesweb.service;

import com.example.triplesweb.dto.ChemistryDto;
import com.example.triplesweb.util.ChemistryMatrixHtml;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 케미 표 HTML 조각 캐시. 페이지 TTFB에서 매트릭스 재생성·중복 직렬화를 피한다.
 */
@Component
public class ChemistryViewCache {

    private static final long TTL_MS = 120_000L;

    private final ChemistryService chemistryService;

    private volatile Snapshot snapshot;

    public ChemistryViewCache(ChemistryService chemistryService) {
        this.chemistryService = chemistryService;
    }

    public String thead(boolean english) {
        Snapshot current = currentSnapshot();
        return english ? current.theadEn() : current.theadKo();
    }

    public String tbody(boolean english) {
        Snapshot current = currentSnapshot();
        return english ? current.tbodyEn() : current.tbodyKo();
    }

    public synchronized void invalidate() {
        snapshot = null;
    }

    private Snapshot currentSnapshot() {
        Snapshot current = snapshot;
        return fresh(current) ? current : refresh();
    }

    private synchronized Snapshot refresh() {
        if (fresh(snapshot)) return snapshot;
        List<ChemistryDto> pairs = chemistryService.findAll();
        snapshot = new Snapshot(ChemistryMatrixHtml.thead(false), ChemistryMatrixHtml.thead(true),
                ChemistryMatrixHtml.tbody(pairs, false), ChemistryMatrixHtml.tbody(pairs, true),
                System.currentTimeMillis() + TTL_MS);
        return snapshot;
    }

    private static boolean fresh(Snapshot current) {
        return current != null && System.currentTimeMillis() < current.expiresAt();
    }

    private record Snapshot(String theadKo, String theadEn, String tbodyKo, String tbodyEn, long expiresAt) {}
}
