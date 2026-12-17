package com.example.triplesweb.controller;

import com.example.triplesweb.SecurityConfig;
import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.ArchiveLinkService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@WebMvcTest(ArchiveLinkApiController.class)
@Import(SecurityConfig.class)
class ArchiveLinkApiControllerTest {
    private static final String OPTIONS = "/api/media/archive/1/links";
    private static final String PAIR = OPTIONS + "/2";

    @Autowired MockMvc mvc;
    @MockitoBean ArchiveLinkService links;
    @MockitoBean AboutAdminAuth auth;

    @Test
    void requiresAdminForReadAndBothMutations() throws Exception {
        doThrow(new ResponseStatusException(HttpStatus.FORBIDDEN)).when(auth).requireAdmin(any(), any());
        mvc.perform(get(OPTIONS)).andExpect(status().isForbidden());
        mvc.perform(put(PAIR).with(csrf())).andExpect(status().isForbidden());
        mvc.perform(delete(PAIR).with(csrf())).andExpect(status().isForbidden());
        verifyNoInteractions(links);
    }

    @Test
    void returnsCandidatesAndDelegatesConfirmedChangesWithCsrf() throws Exception {
        when(links.options(1)).thenReturn(new ArchiveLinkService.Options("123",
                List.of(new ArchiveLinkService.Candidate(2, "영상 설명", "", false, true, true))));
        mvc.perform(get(OPTIONS)).andExpect(status().isOk())
                .andExpect(jsonPath("$.parentPostId").value("123"))
                .andExpect(jsonPath("$.cards[0].canLink").value(true))
                .andExpect(jsonPath("$.cards[0].requiresConfirmation").value(true));
        mvc.perform(put(PAIR)).andExpect(status().isForbidden());
        doThrow(new ResponseStatusException(HttpStatus.BAD_REQUEST, "명시적으로 연결해 주세요."))
                .when(links).link(1, 2, false);
        mvc.perform(put(PAIR).with(csrf())).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("명시적으로 연결해 주세요."));
        mvc.perform(put(PAIR).param("confirmSameDayMember", "true").with(csrf())).andExpect(status().isNoContent());
        mvc.perform(delete(PAIR).with(csrf())).andExpect(status().isNoContent());
        verify(links).link(1, 2, false);
        verify(links).link(1, 2, true);
        verify(links).unlink(1, 2);
    }
}
