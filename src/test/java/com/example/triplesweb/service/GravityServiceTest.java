package com.example.triplesweb.service;

import com.example.triplesweb.controller.CosmoGravityDetailController;
import com.example.triplesweb.controller.GravityApiController;
import com.example.triplesweb.controller.GravityController;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.ui.ExtendedModelMap;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GravityServiceTest {
    @Test
    void servesArchiveThroughPagesAndBothApiAliases() throws Exception {
        var service = new GravityService(new ObjectMapper(),
                Clock.fixed(Instant.parse("2026-11-27T04:00:00Z"), ZoneOffset.UTC));
        var list = service.fetchGravityList("tripleS");
        assertThat(list).hasSize(132);
        assertThat(service.toMap(service.fetchGravityDetails(257)))
                .containsEntry("statusLabel", "진행 중").containsEntry("hasComo", true);
        assertThat(service.toMap(service.fetchPollDetails(275)))
                .containsEntry("gravityId", 234L).containsEntry("artistId", "tripleS");
        var listModel = new ExtendedModelMap();
        assertThat(new GravityController(service).gravity("tripleS", "", "", listModel)).isEqualTo("cosmo/gravity");
        assertThat(listModel.get("gravityCount")).isEqualTo("132");
        var detailModel = new ExtendedModelMap();
        assertThat(new CosmoGravityDetailController(service).detail(234, 275L, detailModel))
                .isEqualTo("cosmo/gravity-detail");
        assertThat(detailModel.get("hasResults")).isEqualTo(false);

        var mvc = MockMvcBuilders.standaloneSetup(new GravityApiController(service)).build();
        for (String path : new String[]{"/api/gravity", "/api/cosmo/gravity"}) {
            mvc.perform(get(path)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(132));
            mvc.perform(get(path + "/234")).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(234));
            mvc.perform(get(path + "/polls/275")).andExpect(status().isOk()).andExpect(jsonPath("$.gravityId").value(234));
            mvc.perform(get(path + "/9999")).andExpect(status().isNotFound());
            mvc.perform(get(path + "/polls/9999")).andExpect(status().isNotFound());
            mvc.perform(get(path).param("artistId", "artms")).andExpect(status().isGone());
            mvc.perform(get(path).param("artistId", "idntt")).andExpect(status().isGone());
            mvc.perform(get(path).param("artistId", "unknown")).andExpect(status().isBadRequest());
        }
    }
}
