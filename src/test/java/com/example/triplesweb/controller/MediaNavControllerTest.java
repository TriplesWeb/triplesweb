package com.example.triplesweb.controller;

import com.example.triplesweb.service.AboutAdminAuth;
import com.example.triplesweb.service.MediaNavService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.List;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class MediaNavControllerTest {
    @Test
    void sharedManagerSupportsJsonAndTheLegacyEndpointKeepsItsTreeResponse() throws Exception {
        var nav = mock(MediaNavService.class);
        var auth = mock(AboutAdminAuth.class);
        var mvc = MockMvcBuilders.standaloneSetup(new MediaNavController(nav, auth, new ObjectMapper())).build();
        var sub = new MediaNavService.SubDef("challenge", "챌린지", "#ABCDEF");
        var tab = new MediaNavService.TabDef("shorts", "Shorts", "#123456", "shortsCategory",
                "media-subtabs", "Shorts 분류", List.of(sub));
        when(nav.state()).thenReturn(new MediaNavService.NavState(true, List.of(tab)));
        when(nav.createTab("Shorts", "#123456")).thenReturn(tab);
        when(nav.createSubsection("shorts", "챌린지", "#ABCDEF")).thenReturn(sub);
        String endpoint = "/api/media/official/nav";

        mvc.perform(get(endpoint + "/tabs"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].subsections[0].color").value("#ABCDEF"));
        mvc.perform(post(endpoint + "/tabs").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"Shorts\",\"color\":\"#123456\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.key").value("shorts"));
        mvc.perform(post(endpoint + "/tabs/shorts/subsections").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"label\":\"챌린지\",\"color\":\"#ABCDEF\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.key").value("challenge"));
        mvc.perform(put(endpoint + "/tabs/shorts/subsections/challenge").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"color\":\"#ABCDEF\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.color").value("#ABCDEF"));
        verify(nav).updateSubsection("shorts", "challenge", null, "#ABCDEF");
        mvc.perform(post(endpoint + "/tabs/shorts/subsections/challenge/move").param("direction", "-1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].key").value("challenge"));
        verify(nav).moveSubsection("shorts", "challenge", -1);
        mvc.perform(delete(endpoint + "/tabs/shorts/subsections/challenge")).andExpect(status().isNoContent());
        verify(nav).deleteSubsection("shorts", "challenge");
        mvc.perform(post(endpoint + "/tabs").param("label", "기존 등록"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].subsections[0].key").value("challenge"));
        verify(nav).createTab("기존 등록");
    }
}
