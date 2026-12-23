package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class CosmoCollectionSuggestTest {
    @Test
    void autocompleteReadsOnlyLocalCacheAndDoesNotResolveAnExactMatch() {
        var cache = mock(CosmoUserCacheService.class);
        when(cache.searchPrefixFromCache("hay", 8)).thenReturn(List.of(
                new CosmoUserCacheService.CachedUser("wallet", "hay", ""),
                new CosmoUserCacheService.CachedUser("other", "hayoon", "")));
        var service = new CosmoCollectionService(mock(ArtistSnapshotService.class), cache, null,
                "http://127.0.0.1:1");
        try {
            assertThat(service.suggestNicknames("ha", 8)).isEmpty();
            assertThat(service.suggestNicknames("hay", 8)).containsExactly("hay", "hayoon");
            verify(cache).searchPrefixFromCache("hay", 8);
            verifyNoMoreInteractions(cache);
        } finally {
            service.close();
        }
    }
}
