package com.example.triplesweb.controller;

import com.example.triplesweb.SecurityConfig;
import com.example.triplesweb.config.PasswordConfig;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.http.MediaType;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.handler;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.view;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** 배포 전에 열린 화면이 부르는 옛 오브젝트 쓰기 주소가 새 주소와 같은 CSRF 규칙으로 동작하는지 확인한다. */
@WebMvcTest(controllers = {ObjektFeatureController.class, ObjektIncompleteController.class},
        properties = "chemistry.admin.password=test")
@Import({SecurityConfig.class, PasswordConfig.class, ObjektDescriptionEditor.class, AboutAdminAuth.class})
class LegacyObjektFavoriteCsrfTest {
    @Autowired MockMvc mvc;
    @MockitoBean ObjektService catalog;
    @MockitoBean ObjektDownloadService downloads;
    @MockitoBean ObjektBackImageFiles backImageFiles;
    @MockitoBean ArtistSnapshotService artists;
    @MockitoBean ObjektMarketDataService market;
    @MockitoBean ObjektLiveSettings live;
    @MockitoBean ObjektFavoriteService favorites;
    @MockitoBean ObjektFavoriteRepository favoriteRepository;
    @MockitoBean ObjektDescriptionRepository descriptions;
    @MockitoBean ObjektDescriptionScopeRepository descriptionScopes;
    @MockitoBean ObjektDescriptionSharePrefRepository descriptionSharePrefs;
    @MockitoBean ObjektIncompleteService incomplete;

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

    @Test void incompleteHtmlUsesTheAdminRouteBeforeTheCardRoute() throws Exception {
        var path = "/cosmo/objekts/incomplete";
        mvc.perform(get(path).accept(MediaType.TEXT_HTML))
                .andExpect(handler().handlerType(ObjektIncompleteController.class))
                .andExpect(redirectedUrl("/cosmo/objekts"))
                .andExpect(header().string("X-Robots-Tag", "noindex, nofollow"));
        verifyNoInteractions(incomplete);
        when(incomplete.page("all", false, 0)).thenReturn(new ObjektIncompleteService.Page(
                List.of(new ObjektIncompleteService.Group(1, "Test", "001Z", "First", java.time.Instant.now(), 1,
                        List.of(new ObjektIncompleteService.Card(1, "윤서연", "SeoYeon", "seoyeon", "test-seoyeon-001z", "")),
                        List.of())), 1, 1, 0, 1));
        mvc.perform(get(path).accept(MediaType.TEXT_HTML).session(adminSession()))
                .andExpect(status().isOk())
                .andExpect(view().name("cosmo/objekt_incomplete"));
    }

    @Test void incompletePostRequiresBothAdminAndCsrfAndUsesOnlyCardKeys() throws Exception {
        String path = "/cosmo/objekts/incomplete";
        mvc.perform(post(path + "/candidates").with(csrf())).andExpect(status().isForbidden());
        var selection = "{\"keys\":[1],\"image\":\"https://example.test/ignored.png\"}";
        mvc.perform(post(path + "/apply").with(csrf()).contentType(MediaType.APPLICATION_JSON).content(selection))
                .andExpect(status().isForbidden());
        mvc.perform(post(path + "/apply").session(adminSession()).contentType(MediaType.APPLICATION_JSON).content(selection))
                .andExpect(status().isForbidden());
        verifyNoInteractions(incomplete);
        when(incomplete.applyCandidates(List.of(1L))).thenReturn(new ObjektIncompleteService.Result(1, 0, 0));
        mvc.perform(post(path + "/apply").session(adminSession()).with(csrf()).contentType(MediaType.APPLICATION_JSON).content(selection))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saved").value(1));
        verify(incomplete).applyCandidates(List.of(1L));
        mvc.perform(post(path + "/candidates").session(adminSession())).andExpect(status().isForbidden());
        mvc.perform(post(path + "/1/description").session(adminSession()).contentType(MediaType.APPLICATION_JSON)
                .content("{\"keys\":[1],\"text\":\"설명\"}")).andExpect(status().isForbidden());
        mvc.perform(post(path + "/1/upload").session(adminSession())).andExpect(status().isForbidden());
        when(incomplete.findCandidates()).thenReturn(Map.of(1L, "https://example.test/back.png"));
        mvc.perform(post(path + "/candidates").session(adminSession()).with(csrf()))
                .andExpect(status().isOk()).andExpect(jsonPath("$['1']").value("https://example.test/back.png"));
        when(incomplete.fillDescription(eq(1L), eq(List.of(1L)), eq("설명")))
                .thenReturn(new ObjektIncompleteService.Result(1, 0, 0));
        mvc.perform(post(path + "/1/description").session(adminSession()).with(csrf())
                .contentType(MediaType.APPLICATION_JSON).content("{\"keys\":[1],\"text\":\"설명\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.saved").value(1));
    }

    private static MockHttpSession adminSession() {
        var session = new MockHttpSession();
        session.setAttribute(AboutAdminAuth.SESSION_ADMIN, true);
        return session;
    }
}
