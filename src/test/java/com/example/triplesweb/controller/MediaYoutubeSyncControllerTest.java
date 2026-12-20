package com.example.triplesweb.controller;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.MediaChannelSyncService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.Map;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(value = MediaYoutubeSyncController.class, properties = "chemistry.admin.password=test-password")
@AutoConfigureMockMvc(addFilters = false)
@Import({AboutAdminAuth.class, com.example.triplesweb.config.PasswordConfig.class})
class MediaYoutubeSyncControllerTest {
    @Autowired MockMvc mvc;
    @MockitoBean MediaChannelSyncService sync;

    @Test
    void anonymousCanReadSearchStatusWithoutStartingSearch() throws Exception {
        when(sync.externalSearchReady()).thenReturn(false);
        when(sync.externalSearchRunning()).thenReturn(true);
        mvc.perform(get("/api/media/official/youtube/search-status"))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"ready\":false,\"running\":true}", true));
        verify(sync).externalSearchReady();
        verify(sync).externalSearchRunning();
        org.mockito.Mockito.verifyNoMoreInteractions(sync);
    }

    @Test
    void anonymousCannotSync() throws Exception {
        mvc.perform(post("/api/media/official/youtube/sync")).andExpect(status().isForbidden());
        verifyNoInteractions(sync);
    }

    @Test
    void adminReceivesCounts() throws Exception {
        when(sync.syncFull()).thenReturn(new MediaChannelSyncService.Result(10, 4, 1, 5));
        mvc.perform(post("/api/media/official/youtube/sync").sessionAttr(AboutAdminAuth.SESSION_ADMIN, true))
                .andExpect(status().isOk())
                .andExpect(content().json("{\"scanned\":10,\"inserted\":4,\"updated\":1,\"skipped\":5}", true));
    }

    @Test
    void anonymousCannotReadSyncStatus() throws Exception {
        mvc.perform(get("/api/media/official/youtube/sync-status")).andExpect(status().isForbidden());
        verify(sync, never()).status();
    }

    @Test
    void adminSyncStatusOmitsSecrets() throws Exception {
        when(sync.status()).thenReturn(new MediaChannelSyncService.SyncStatus(
                true, true, true,
                Instant.parse("2026-12-20T05:00:00Z"),
                Instant.parse("2026-12-20T05:01:00Z"),
                1,
                Instant.parse("2026-12-20T04:00:00Z"),
                null, null, true, null, 12L,
                Map.of("videos.list", 12L),
                0, false, Instant.parse("2026-12-20T05:00:00Z"), "00:01/08:00",
                8500L, 100L, 3L, Instant.parse("2026-12-20T07:00:00Z"), 2,
                com.example.triplesweb.infra.YoutubeQuotaBudget.State.OK, Instant.parse("2026-12-20T05:00:00Z"),
                true, Instant.parse("2026-12-20T05:02:00Z"), 2));
        mvc.perform(get("/api/media/official/youtube/sync-status").sessionAttr(AboutAdminAuth.SESSION_ADMIN, true))
                .andExpect(status().isOk())
                .andExpect(content().string(not(containsString("AIza"))))
                .andExpect(content().string(not(containsString("youtube.googleapis"))))
                .andExpect(content().json("""
                        {"enabled":true,"apiKeyPresent":true,"feedEnabled":true,"lastFeedInsertedCount":1,
                         "searchReady":true,"quotaPausedUntil":null,"estimatedQuotaUnitsToday":12,"pendingFeedIds":0,
                         "quietWindow":false,"nextActiveAt":"2026-12-20T05:00:00Z","quietWindowConfig":"00:01/08:00",
                         "quotaDailyBudget":8500,"searchUnitsToday":100,"liveViewUnitsToday":3,
                         "searchSliceNextAt":"2026-12-20T07:00:00Z","searchSlicesDoneToday":2,
                         "quotaGovernorState":"OK","lastOfficialPlaylistCheckAt":"2026-12-20T05:00:00Z",
                         "quotaStateRestored":true,"quotaStateLastSavedAt":"2026-12-20T05:02:00Z","quotaStateSaveFailures":2}
                        """, false));
    }
}
