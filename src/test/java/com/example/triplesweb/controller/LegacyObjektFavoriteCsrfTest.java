package com.example.triplesweb.controller;

import com.example.triplesweb.SecurityConfig;
import com.example.triplesweb.repository.*;
import com.example.triplesweb.service.*;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 배포 전에 열린 화면이 부르는 옛 오브젝트 쓰기 주소가 새 주소와 같은 CSRF 규칙으로 동작하는지 확인한다. */
@WebMvcTest(ObjektFeatureController.class)
@Import({SecurityConfig.class, ObjektDescriptionEditor.class})
class LegacyObjektFavoriteCsrfTest {
    @Autowired MockMvc mvc;
    @MockitoBean ObjektService catalog;
    @MockitoBean ObjektDownloadService downloads;
    @MockitoBean ArtistSnapshotService artists;
    @MockitoBean ObjektMarketDataService market;
    @MockitoBean ObjektLiveSettings live;
    @MockitoBean ObjektFavoriteService favorites;
    @MockitoBean ObjektFavoriteRepository favoriteRepository;
    @MockitoBean ObjektDescriptionRepository descriptions;
    @MockitoBean ObjektDescriptionScopeRepository descriptionScopes;
    @MockitoBean ObjektDescriptionSharePrefRepository descriptionSharePrefs;
    @MockitoBean AboutAdminAuth admin;

    private void stubItem() {
        var item = Map.<String, Object>of("id", "uuid", "slug", "hayeoncc367z");
        when(catalog.findCollections("triples")).thenReturn(List.of(item));
        when(catalog.findByKey(anyString())).thenAnswer(call -> "hayeoncc367z".equals(call.getArgument(0)) ? item : null);
    }

    @Test void legacyFavoritePutWithCsrfSucceeds() throws Exception {
        stubItem();
        when(favorites.contains(any(), any())).thenReturn(true);
        when(favorites.count(any())).thenReturn(1L);
        mvc.perform(put("/cosmo/objekt/detail/hayeoncc367z/favorite").param("favorite", "true").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favorite").value(true));
        verify(favorites).set(anyString(), any(), eq(true));
    }

    @Test void legacyFavoritePutWithoutCsrfIsForbidden() throws Exception {
        stubItem();
        mvc.perform(put("/cosmo/objekt/detail/hayeoncc367z/favorite").param("favorite", "true"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(favorites);
    }
}
