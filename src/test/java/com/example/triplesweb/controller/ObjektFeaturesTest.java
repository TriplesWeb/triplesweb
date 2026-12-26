package com.example.triplesweb.controller;

import com.example.triplesweb.repository.*;
import com.example.triplesweb.service.*;
import com.example.triplesweb.config.MustacheConfig;
import com.example.triplesweb.dto.ObjektCatalogDto;
import com.example.triplesweb.entity.Artist;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.example.triplesweb.util.ObjektLinks;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;

@WebMvcTest({CosmoController.class, ObjektFeatureController.class})
@AutoConfigureMockMvc(addFilters = false)
@Import({MustacheConfig.class, ObjektDescriptionEditor.class})
class ObjektFeaturesTest {
    @org.junit.jupiter.api.BeforeEach void decorateVisibleCards() {
        when(market.withIssuedSupply(anyList())).thenAnswer(call -> call.getArgument(0));
    }
    @org.junit.jupiter.api.AfterEach void resetDescriptionRuntime() {
        com.example.triplesweb.util.ObjektDescriptionKeys.clearRuntime();
    }
    @Autowired MockMvc mvc;
    @MockitoBean ObjektService catalog;
    @MockitoBean ObjektDownloadService downloads;
    @MockitoBean ObjektBackImageFiles backImageFiles;
    @MockitoBean ArtistSnapshotService artists;
    @MockitoBean ObjektMarketDataService market;
    @MockitoBean ObjektLiveSettings live;
    @MockitoBean EventService eventService;
    @MockitoBean ShopService shopService;
    @MockitoBean ObjektFavoriteService favorites;
    @MockitoBean ObjektFavoriteRepository favoriteRepository;
    @MockitoBean ObjektDescriptionRepository descriptions;
    @MockitoBean ObjektDescriptionScopeRepository descriptionScopes;
    @MockitoBean ObjektDescriptionSharePrefRepository descriptionSharePrefs;
    @MockitoBean AboutAdminAuth admin;
    @Autowired org.springframework.context.ApplicationEventPublisher events;

    /** Mirrors ObjektService.findByKey indexing so detail routes resolve under the mock catalog. */
    private void stubCatalog(List<Map<String, Object>> items) {
        when(catalog.findCollections("triples")).thenReturn(items);
        when(catalog.filterFacets()).thenReturn(ObjektService.FilterFacets.from(items));
        Map<String, Map<String, Object>> index = new HashMap<>();
        Map<String, List<Map<String, Object>>> groups = new HashMap<>();
        Map<String, java.util.LinkedHashSet<String>> seasonNumbers = new HashMap<>();
        for (Map<String, Object> item : items) {
            putIndex(index, string(item, "id"), item);
            putIndex(index, string(item, "collectionId"), item);
            putIndex(index, string(item, "slug"), item);
            String slugLower = string(item, "slug").toLowerCase(Locale.ROOT);
            if (!slugLower.isBlank()) index.putIfAbsent(slugLower, item);
            putIndex(index, ObjektLinks.key(item), item);
            putIndex(index, ObjektLinks.id(item), item);
            String season = string(item, "season");
            String number = string(item, "collectionNo");
            if (!number.isBlank()) {
                String pair = season.toLowerCase(Locale.ROOT) + "|" + number.toLowerCase(Locale.ROOT);
                groups.computeIfAbsent(pair, ignored -> new ArrayList<>()).add(item);
                if (!season.isBlank()) {
                    seasonNumbers.computeIfAbsent(season.toLowerCase(Locale.ROOT), ignored -> new java.util.LinkedHashSet<>())
                            .add(number);
                }
            }
        }
        when(catalog.findByKey(anyString())).thenAnswer(inv -> {
            String key = inv.getArgument(0);
            if (key == null || key.isBlank()) return null;
            Map<String, Object> found = index.get(key);
            return found != null ? found : index.get(key.toLowerCase(Locale.ROOT));
        });
        when(catalog.groupCount(any())).thenAnswer(inv -> {
            Map<String, Object> item = inv.getArgument(0);
            if (item == null) return 1;
            String season = string(item, "season").toLowerCase(Locale.ROOT);
            String number = string(item, "collectionNo").toLowerCase(Locale.ROOT);
            if (number.isBlank()) return 1;
            return Math.max(1, groups.getOrDefault(season + "|" + number, List.of()).size());
        });
        when(catalog.groupCards(anyString(), anyString())).thenAnswer(inv -> {
            String season = inv.getArgument(0, String.class).toLowerCase(Locale.ROOT);
            String number = inv.getArgument(1, String.class).toLowerCase(Locale.ROOT);
            return groups.getOrDefault(season + "|" + number, List.of());
        });
        when(catalog.seasonCollectionNumbers(anyString())).thenAnswer(inv -> {
            String season = inv.getArgument(0, String.class).toLowerCase(Locale.ROOT);
            return List.copyOf(seasonNumbers.getOrDefault(season, new java.util.LinkedHashSet<>()));
        });
        when(descriptions.findByObjektKeyIn(any())).thenAnswer(call -> {
            java.util.Collection<?> keys = call.getArgument(0);
            // 저장 스텁이 테스트마다 따로 잡히므로, 키 단건 조회로 위임한다.
            List<com.example.triplesweb.entity.ObjektDescription> rows = new ArrayList<>();
            for (Object key : keys) {
                descriptions.findByObjektKey(String.valueOf(key)).ifPresent(rows::add);
            }
            return rows;
        });
        when(descriptionSharePrefs.findById(any())).thenReturn(java.util.Optional.empty());
        when(descriptionSharePrefs.findAllById(any())).thenReturn(List.of());
        when(descriptionSharePrefs.save(any())).thenAnswer(call -> call.getArgument(0));
        when(descriptionSharePrefs.saveAll(any())).thenAnswer(call -> {
            java.util.Collection<?> values = call.getArgument(0);
            return List.copyOf(values);
        });
        when(descriptions.saveAll(any())).thenAnswer(call -> {
            java.util.Collection<com.example.triplesweb.entity.ObjektDescription> values = call.getArgument(0);
            for (com.example.triplesweb.entity.ObjektDescription value : values) {
                descriptions.save(value);
            }
            return List.copyOf(values);
        });
        when(descriptionScopes.findAllById(any())).thenReturn(List.of());
        when(descriptionScopes.saveAll(any())).thenAnswer(call -> {
            java.util.Collection<?> values = call.getArgument(0);
            return List.copyOf(values);
        });
        org.mockito.Mockito.doNothing().when(descriptionScopes).deleteAllInBatch(any());
    }

    private static void putIndex(Map<String, Map<String, Object>> index, String key, Map<String, Object> item) {
        if (key == null || key.isBlank()) return;
        index.putIfAbsent(key, item);
    }

    private static String string(Map<String, Object> item, String key) {
        Object value = item.get(key);
        return value == null ? "" : value.toString().trim();
    }

    @Test void favoriteListRemoveFormIncludesCsrfToken() throws Exception {
        var item = new com.example.triplesweb.entity.ObjektFavorite();
        item.setObjektKey("uuid");
        item.setCollectionId("sample");
        when(favoriteRepository.findByVisitorKeyOrderByCreatedAtDesc(anyString())).thenReturn(List.of(item));
        mvc.perform(get("/cosmo/objekts/favorites").flashAttr("_csrf",
                new org.springframework.security.web.csrf.DefaultCsrfToken("X-XSRF-TOKEN","_csrf","remove-form-token")))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"_csrf\" value=\"remove-form-token\"")));
    }

    @Test void mintSortingUsesCountsNotCollectionNumbersWithUnknownAlwaysLast() throws Exception {
        var items = List.<Map<String, Object>>of(
                Map.of("id", "unknown", "slug", "unknown", "numberValue", 1),
                Map.of("id", "many", "slug", "many", "numberValue", 2, "mintCount", 90L),
                Map.of("id", "few", "slug", "few", "numberValue", 999, "mintCount", 5L),
                Map.of("id", "zero", "slug", "zero", "mintCount", 0L));
        stubCatalog(items);
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        when(market.mintCount(anyString())).thenAnswer(call -> {
            String slug = call.getArgument(0);
            return switch (slug) {
                case "many" -> 90L;
                case "few" -> 5L;
                case "zero" -> 0L;
                default -> null;
            };
        });
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("sort", "mint_low"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value("zero"))
                .andExpect(jsonPath("$.items[1].id").value("few"))
                .andExpect(jsonPath("$.items[2].id").value("many"))
                .andExpect(jsonPath("$.items[3].id").value("unknown"));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("sort", "mint_high"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value("many"))
                .andExpect(jsonPath("$.items[1].id").value("few"))
                .andExpect(jsonPath("$.items[2].id").value("zero"))
                .andExpect(jsonPath("$.items[3].id").value("unknown"));
    }

    @Test void memberSortingUsesDebutOrderAndKeepsUnknownLast() throws Exception {
        var items = List.<Map<String, Object>>of(Map.of("id","unknown","member","unknown"),
            Map.of("id","s24","member","SeoAh"), Map.of("id","s2","member","HyeRin"), Map.of("id","s1","member","SeoYeon"));
        stubCatalog(items);
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        mvc.perform(get("/cosmo/objekts/more").param("page","0").param("sort","first_member"))
            .andExpect(jsonPath("$.items[0].id").value("s1"))
            .andExpect(jsonPath("$.items[1].id").value("s2"))
            .andExpect(jsonPath("$.items[2].id").value("s24"))
            .andExpect(jsonPath("$.items[3].id").value("unknown"));
        mvc.perform(get("/cosmo/objekts/more").param("page","0").param("sort","last_member"))
            .andExpect(jsonPath("$.items[0].id").value("s24"))
            .andExpect(jsonPath("$.items[1].id").value("s2"))
            .andExpect(jsonPath("$.items[2].id").value("s1"))
            .andExpect(jsonPath("$.items[3].id").value("unknown"));
    }

    @Test void latestSortPutsMissingCreatedAtLastWhenFilteredBySeason() throws Exception {
        var items = List.<Map<String, Object>>of(
                Map.of("id", "binary", "season", "Binary01", "collectionNo", "201Z"),
                Map.of("id", "cream", "season", "Cream02", "collectionNo", "101Z"),
                Map.of("id", "atom", "season", "Atom01", "createdAt", "2024-01-01T00:00:00Z", "collectionNo", "001Z"));
        stubCatalog(items);
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("sort", "latest")
                        .param("season", "Binary01").param("season", "Cream02").param("season", "Atom01"))
                .andExpect(jsonPath("$.items[0].id").value("atom"))
                .andExpect(jsonPath("$.items[1].id").value("binary"))
                .andExpect(jsonPath("$.items[2].id").value("cream"));
    }

    @Test void latestSortOrdersByCreatedAtOnlyAcrossSeasons() throws Exception {
        var items = List.<Map<String, Object>>of(
                Map.of("id", "binary", "season", "Binary01", "createdAt", "2026-05-22T02:36:12.000Z", "collectionNo", "118A"),
                Map.of("id", "cream", "season", "Cream01", "createdAt", "2024-05-07T06:15:27.000Z", "collectionNo", "332Z"),
                Map.of("id", "divine", "season", "Divine01", "createdAt", "2024-11-08T03:00:16.000Z", "collectionNo", "343Z"));
        stubCatalog(items);
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("sort", "latest")
                        .param("season", "Binary01").param("season", "Cream01").param("season", "Divine01"))
                .andExpect(jsonPath("$.items[0].id").value("binary"))
                .andExpect(jsonPath("$.items[1].id").value("divine"))
                .andExpect(jsonPath("$.items[2].id").value("cream"));
    }

    @Test void latestSortPaginatesByCreatedAtAcrossPages() throws Exception {
        List<Map<String, Object>> items = new ArrayList<>();
        Map<String, Object> titled = new LinkedHashMap<>();
        titled.put("id", "binary-title");
        titled.put("collectionId", "Binary01 SeoYeon 118A");
        titled.put("createdAt", "2026-11-01T00:00:00Z");
        titled.put("collectionNo", "118A");
        items.add(titled);
        items.add(Map.of("id", "binary-suffix", "season", "Binary01 First",
                "createdAt", "2026-10-01T00:00:00Z", "collectionNo", "1Z"));
        for (int i = 0; i < 25; i++) {
            items.add(Map.of("id", "cream-" + i, "season", "Cream02",
                    "createdAt", "2024-01-01T00:00:00Z", "collectionNo", i + "Z"));
        }
        items.add(Map.of("id", "binary", "season", "Binary01",
                "createdAt", "2024-02-01T00:00:00Z", "collectionNo", "201Z"));
        stubCatalog(items);
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        var mapper = new com.fasterxml.jackson.databind.ObjectMapper();
        List<String> ids = new ArrayList<>();
        for (int page = 0; page < 3; page++) {
            String json = mvc.perform(get("/cosmo/objekts/more").param("page", String.valueOf(page)).param("sort", "latest"))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            for (var item : mapper.readTree(json).path("items")) ids.add(item.path("id").asText());
        }
        org.assertj.core.api.Assertions.assertThat(ids.stream().filter(id -> id.startsWith("cream-")).toList()).hasSize(25);
        org.assertj.core.api.Assertions.assertThat(ids).containsExactly(
                "binary-title", "binary-suffix", "binary",
                "cream-0", "cream-1", "cream-2", "cream-3", "cream-4", "cream-5", "cream-6", "cream-7", "cream-8", "cream-9",
                "cream-10", "cream-11", "cream-12", "cream-13", "cream-14", "cream-15", "cream-16",
                "cream-17", "cream-18", "cream-19", "cream-20", "cream-21", "cream-22", "cream-23", "cream-24");
    }

    @Test void firstMemberSortsSameMemberByNewestCreatedAt() throws Exception {
        var items = List.<Map<String, Object>>of(
                Map.of("id", "old", "member", "SeoYeon", "createdAt", "2024-01-01T00:00:00Z", "collectionNo", "1Z"),
                Map.of("id", "new", "member", "SeoYeon", "createdAt", "2026-10-01T00:00:00Z", "collectionNo", "3Z"),
                Map.of("id", "hyerin", "member", "HyeRin", "createdAt", "2026-11-01T00:00:00Z", "collectionNo", "8Z"));
        stubCatalog(items);
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("sort", "first_member"))
                .andExpect(jsonPath("$.items[0].id").value("new"))
                .andExpect(jsonPath("$.items[1].id").value("old"))
                .andExpect(jsonPath("$.items[2].id").value("hyerin"));
    }

    @Test void ownerEndpointValidatesSerialAndReturnsRecoverableFailure() throws Exception {
        Map<String, Object> item = Map.of("id", "uuid", "slug", "sample");
        stubCatalog(List.of(item));
        mvc.perform(get("/cosmo/objekts/uuid/owner").param("serial", "0")).andExpect(status().isBadRequest());
        verifyNoInteractions(market);
        when(market.owner(item, 1)).thenThrow(new IllegalStateException("RPC unavailable"));
        mvc.perform(get("/cosmo/objekts/uuid/owner").param("serial", "1"))
                .andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.message").exists());
    }

    @Test void detailOpensSharedCatalogModalAndKeepsFilters() throws Exception {
        stubCatalog(List.of(Map.of("id","uuid","slug","sample")));
        mvc.perform(get("/cosmo/objekts/sample").accept(MediaType.TEXT_HTML))
            .andExpect(redirectedUrl("/cosmo/objekts?objekt=sample"));
        var filteredDetail = java.net.URI.create("/cosmo/objekts/sample?season=Cream&season=Binary&sort=oldest&search=A%2BB");
        mvc.perform(get(filteredDetail).accept(MediaType.TEXT_HTML))
            .andExpect(redirectedUrl("/cosmo/objekts?objekt=sample&season=Cream&season=Binary&sort=oldest&search=A%2BB"));
    }

    @Test void readableUrlsAndModalActionsAreConnected() throws Exception {
        Map<String, Object> item = Map.of("id", "uuid", "slug", "hayeoncc367z", "collectionId", "Cream02 HaYeon 367Z", "member", "HaYeon");
        stubCatalog(List.of(item));
        var hayeon = new com.example.triplesweb.entity.Artist();
        hayeon.setName("하연");
        hayeon.setEngName("HaYeon");
        hayeon.setColor("#ff6bb5");
        when(artists.findAll()).thenReturn(List.of(hayeon));
        mvc.perform(get("/cosmo/objekts/uuid").accept(MediaType.TEXT_HTML))
                .andExpect(status().is3xxRedirection()).andExpect(redirectedUrl("/cosmo/objekts?objekt=hayeoncc367z"));
        mvc.perform(get("/cosmo/objekts/uuid").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.objektKey").value("hayeoncc367z"))
                .andExpect(jsonPath("$.detailUrl").value("/cosmo/objekts/hayeoncc367z"))
                .andExpect(jsonPath("$.memberUrl").value("/cosmo/objekts?group=members&member=HaYeon"))
                .andExpect(jsonPath("$.memberColor").value("#ff6bb5"))
                .andExpect(jsonPath("$.tradeUrl").value("/cosmo/trade/new?selectedObjektIds=uuid"))
                .andExpect(jsonPath("$.sellUrl").value("/cosmo/sell/new?selectedObjektIds=uuid"));
    }

    @Test void kindFilterIgnoresPunctuationAndCase() throws Exception {
        stubCatalog(List.of(
                Map.of("id", "a", "slug", "a", "collectionNo", "367Z", "member", "HaYeon"),
                Map.of("id", "b", "slug", "b", "collectionNo", "368Z", "member", "HaYeon")));
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("kind", "367-Z"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCount").value(1))
                .andExpect(jsonPath("$.items[0].collectionNo").value("367Z"));
    }

    @Test void motionDetailUsesApolloVideoWhenFrontMediaIsMissing() throws Exception {
        var item = new LinkedHashMap<String, Object>();
        item.put("id", "uuid");
        item.put("slug", "cream02-kaede-504z");
        item.put("collectionId", "Cream02 Kaede 504Z");
        item.put("member", "Kaede");
        item.put("season", "Cream02");
        item.put("class", "Motion");
        item.put("artist", "triples");
        item.put("collectionNo", "504Z");
        stubCatalog(List.of(item));
        mvc.perform(get("/cosmo/objekts/cream02-kaede-504z").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.frontMedia").value("https://cdn.apollo.cafe/mco/triples/cream02-kaede-504z.mp4"));
    }

    @Test void downloadUsesCatalogMediaForTheRequestedFace() throws Exception {
        String back = "https://media.objekt.top/collection-images/back/kaede.webp";
        String image = "https://media.objekt.top/collection-images/front/hayeon.webp";
        when(catalog.findByKey("kaede")).thenReturn(Map.of(
                "class", "Motion", "collectionId", "Cream02 Kaede 504Z", "originalBackImage", back));
        when(catalog.findByKey("hayeon")).thenReturn(Map.of(
                "collectionId", "Cream02 HaYeon 367Z", "frontImage", image));

        mvc.perform(get("/cosmo/objekts/kaede/download/front")
                        .param("url", "https://example.org/untrusted.mp4"))
                .andExpect(status().isOk());
        verify(downloads).write(eq("https://cdn.apollo.cafe/mco/triples/cream02-kaede-504z.mp4"),
                eq("Cream02 Kaede 504Z"), eq("front"), any(), any());

        mvc.perform(get("/cosmo/objekts/kaede/download/back")).andExpect(status().isOk());
        verify(downloads).write(eq(back), eq("Cream02 Kaede 504Z"), eq("back"), any(), any());

        mvc.perform(get("/cosmo/objekts/hayeon/download/front")).andExpect(status().isOk());
        verify(downloads).write(eq(image), eq("Cream02 HaYeon 367Z"), eq("front"), any(), any());

        mvc.perform(get("/cosmo/objekts/hayeon/download/back")).andExpect(status().isNotFound());
        mvc.perform(get("/cosmo/objekts/kaede/download/other")).andExpect(status().isNotFound());
        mvc.perform(get("/cosmo/objekts/missing/download/front")).andExpect(status().isNotFound());
        verifyNoMoreInteractions(downloads);
        when(catalog.findByKey("uploaded")).thenReturn(Map.of(
                "collectionId", "Sample SeoYeon 001Z", "backImage", "/uploads/images/objekt-back/card.png"));
        mvc.perform(get("/cosmo/objekts/uploaded/download/back")).andExpect(status().isOk());
        verify(backImageFiles).download(eq("/uploads/images/objekt-back/card.png"), eq("Sample SeoYeon 001Z"), any());
    }

    @Test void realIndexSlugResolvesShortPublicAliasAndPreservesUpstreamAlias() throws Exception {
        var item = Map.<String,Object>of("id","uuid","slug","cream02-hayeon-367z","season","Cream02","collectionNo","367Z","member","HaYeon");
        stubCatalog(List.of(item));
        mvc.perform(get("/cosmo/objekts/hayeoncc367z").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk()).andExpect(jsonPath("$.detailUrl").value("/cosmo/objekts/hayeoncc367z"));
        mvc.perform(get("/cosmo/objekts/cream02-hayeon-367z").accept(MediaType.TEXT_HTML))
                .andExpect(redirectedUrl("/cosmo/objekts?objekt=hayeoncc367z"));
    }

    @Test void uuidCatalogIdOpensReadableModalAddress() throws Exception {
        String uuid = "01a17092-abe1-72c0-925d-d7058df81a1f";
        var item = Map.<String, Object>of("id", uuid, "slug", uuid, "member", "HaYeon",
                "season", "Cream02", "collectionNo", "368Z");
        stubCatalog(List.of(item));
        mvc.perform(get("/cosmo/objekts/" + uuid).accept(MediaType.TEXT_HTML))
                .andExpect(redirectedUrl("/cosmo/objekts?objekt=hayeoncc368z"));
        mvc.perform(get("/cosmo/objekts/" + uuid).accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.objektKey").value("hayeoncc368z"))
                .andExpect(jsonPath("$.detailUrl").value("/cosmo/objekts/hayeoncc368z"));
    }

    @Test void objektSearchMatchesStoredDescriptionText() throws Exception {
        var hit = new LinkedHashMap<String, Object>();
        hit.put("id", "hit-id");
        hit.put("slug", "hayeon-cream02-367z");
        hit.put("member", "HaYeon");
        hit.put("season", "Cream02");
        hit.put("collectionNo", "367Z");
        hit.put("collectionId", "Cream02 HaYeon 367Z");
        hit.put("searchText", "cream02 hayeon 367z");
        hit.put("class", "Double");
        var miss = new LinkedHashMap<String, Object>();
        miss.put("id", "miss-id");
        miss.put("slug", "xinyu-cream02-306z");
        miss.put("member", "Xinyu");
        miss.put("season", "Cream02");
        miss.put("collectionNo", "306Z");
        miss.put("collectionId", "Cream02 Xinyu 306Z");
        miss.put("searchText", "cream02 xinyu 306z");
        miss.put("class", "Double");
        stubCatalog(List.of(hit, miss));
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        var stored = new com.example.triplesweb.entity.ObjektDescription();
        stored.setObjektKey(com.example.triplesweb.util.ObjektDescriptionKeys.groupKey("Cream02", "367Z"));
        stored.setDescription("네오 시티 네온 사인 특별 문구");
        when(descriptions.findAll()).thenReturn(List.of(stored));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("search", "네온 사인"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCount").value(1))
                .andExpect(jsonPath("$.items[0].collectionNo").value("367Z"));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("search", "없는설명문구"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultCount").value(0));
    }

    @Test void modalDescriptionWritesKeepStableKeyAndRequireAdmin() throws Exception {
        var item = Map.<String,Object>of("id", "uuid", "slug", "hayeoncc367z");
        stubCatalog(List.of(item));
        mvc.perform(post("/cosmo/objekts/hayeoncc367z/description").accept(MediaType.APPLICATION_JSON).param("description", " 새 설명 "))
                .andExpect(status().isOk()).andExpect(jsonPath("$.description").value("새 설명"));
        verify(admin).requireAdmin(any(), any());
        var captor = org.mockito.ArgumentCaptor.forClass(com.example.triplesweb.entity.ObjektDescription.class);
        verify(descriptions).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getObjektKey()).isEqualTo("uuid");
        mvc.perform(post("/cosmo/objekts/hayeoncc367z/description").accept(MediaType.APPLICATION_JSON).param("description", ""))
                .andExpect(status().isOk()).andExpect(jsonPath("$.description").value(""));
        doThrow(new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.FORBIDDEN)).when(admin).requireAdmin(any(), any());
        mvc.perform(post("/cosmo/objekts/hayeoncc367z/description").accept(MediaType.APPLICATION_JSON).param("description", "bad"))
                .andExpect(status().isForbidden());
    }

    @Test void descriptionIsSharedBySeasonAndNumberWithoutOverwritingOtherGroups() throws Exception {
        var a = Map.<String,Object>of("id","a","slug","a","season","Cream02","collectionNo","367Z");
        var b = Map.<String,Object>of("id","b","slug","b","season","Cream02","collectionNo","367Z");
        var c = Map.<String,Object>of("id","c","slug","c","season","Cream02","collectionNo","368Z");
        stubCatalog(List.of(a,b,c));
        var stored = new java.util.HashMap<String,com.example.triplesweb.entity.ObjektDescription>();
        when(descriptions.findByObjektKey(anyString())).thenAnswer(call -> java.util.Optional.ofNullable(stored.get(call.getArgument(0))));
        when(descriptions.save(any())).thenAnswer(call -> {
            com.example.triplesweb.entity.ObjektDescription value=call.getArgument(0);
            stored.put(value.getObjektKey(),value); return value;
        });
        mvc.perform(post("/cosmo/objekts/a/description").accept(MediaType.APPLICATION_JSON).param("description","공통 설명"))
                .andExpect(status().isOk());
        mvc.perform(get("/cosmo/objekts/b").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value("공통 설명"));
        mvc.perform(get("/cosmo/objekts/c").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value(""))
                .andExpect(jsonPath("$.apollo").doesNotExist());
        mvc.perform(post("/cosmo/objekts/b/description").accept(MediaType.APPLICATION_JSON).param("description",""))
                .andExpect(status().isOk());
        mvc.perform(get("/cosmo/objekts/a").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value(""))
                .andExpect(jsonPath("$.descriptionScope").value("group"))
                .andExpect(jsonPath("$.descriptionGroupCount").value(2));
    }

    @Test void selectedMembersAndNumbersCanShareTogether() throws Exception {
        var a = Map.<String,Object>of("id","a","slug","cream02-xinyu-306z","season","Cream02","collectionNo","306Z","member","Xinyu");
        var a2 = Map.<String,Object>of("id","a2","slug","cream02-hayeon-306z","season","Cream02","collectionNo","306Z","member","HaYeon");
        var b = Map.<String,Object>of("id","b","slug","cream02-xinyu-307z","season","Cream02","collectionNo","307Z","member","Xinyu");
        var b2 = Map.<String,Object>of("id","b2","slug","cream02-hayeon-307z","season","Cream02","collectionNo","307Z","member","HaYeon");
        stubCatalog(List.of(a,a2,b,b2));
        var stored = new java.util.HashMap<String,com.example.triplesweb.entity.ObjektDescription>();
        when(descriptions.findByObjektKey(anyString())).thenAnswer(call -> java.util.Optional.ofNullable(stored.get(call.getArgument(0))));
        when(descriptions.save(any())).thenAnswer(call -> {
            com.example.triplesweb.entity.ObjektDescription value=call.getArgument(0);
            stored.put(value.getObjektKey(),value); return value;
        });
        mvc.perform(post("/cosmo/objekts/a/description").accept(MediaType.APPLICATION_JSON)
                        .param("description", "공통306").param("scope", "group"))
                .andExpect(jsonPath("$.description").value("공통306"));
        mvc.perform(post("/cosmo/objekts/b/description").accept(MediaType.APPLICATION_JSON)
                        .param("description", "공통307").param("scope", "group"))
                .andExpect(jsonPath("$.description").value("공통307"));
        mvc.perform(post("/cosmo/objekts/a/description").accept(MediaType.APPLICATION_JSON)
                        .param("description", "신위만 공유")
                        .param("members", "xinyu")
                        .param("numbers", "306Z")
                        .param("numbers", "307Z"))
                .andExpect(jsonPath("$.description").value("신위만 공유"))
                .andExpect(jsonPath("$.descriptionScope").value("member"));
        mvc.perform(get("/cosmo/objekts/b").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value("신위만 공유"));
        mvc.perform(get("/cosmo/objekts/a2").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value("공통306"));
        mvc.perform(get("/cosmo/objekts/b2").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value("공통307"));
    }

    @Test void adminCanSplitOrReunifyTheSameCollectionNumber() throws Exception {
        var a = Map.<String,Object>of("id","a","slug","cream02-seoyeon-323","season","Cream02",
                "collectionNo","323","member","SeoYeon");
        var b = Map.<String,Object>of("id","b","slug","cream02-yubin-323","season","Cream02",
                "collectionNo","323","member","YuBin");
        stubCatalog(List.of(a,b));
        var stored = new java.util.HashMap<String,com.example.triplesweb.entity.ObjektDescription>();
        when(descriptions.findByObjektKey(anyString())).thenAnswer(call -> java.util.Optional.ofNullable(stored.get(call.getArgument(0))));
        when(descriptions.save(any())).thenAnswer(call -> {
            com.example.triplesweb.entity.ObjektDescription value=call.getArgument(0);
            stored.put(value.getObjektKey(),value); return value;
        });
        mvc.perform(post("/cosmo/objekts/a/description").accept(MediaType.APPLICATION_JSON)
                        .param("description","공통").param("scope","group"))
                .andExpect(jsonPath("$.description").value("공통"))
                .andExpect(jsonPath("$.descriptionScope").value("group"));
        mvc.perform(get("/cosmo/objekts/b").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value("공통"));
        mvc.perform(post("/cosmo/objekts/a/description").accept(MediaType.APPLICATION_JSON)
                        .param("description","서연만").param("scope","member"))
                .andExpect(jsonPath("$.description").value("서연만"))
                .andExpect(jsonPath("$.descriptionScope").value("member"));
        mvc.perform(get("/cosmo/objekts/b").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value("공통"))
                .andExpect(jsonPath("$.descriptionScope").value("member"));
        mvc.perform(post("/cosmo/objekts/a/description").accept(MediaType.APPLICATION_JSON)
                        .param("description","다시 공통").param("scope","group"))
                .andExpect(jsonPath("$.descriptionScope").value("group"));
        mvc.perform(get("/cosmo/objekts/b").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value("다시 공통"))
                .andExpect(jsonPath("$.descriptionScope").value("group"));
    }

    @Test void memberSpecificNumbersKeepSeparateDescriptions() throws Exception {
        var seo = Map.<String, Object>of("id", "seo", "slug", "cream02-seoyeon-335a",
                "collectionId", "Cream02 SeoYeon 335A", "season", "Cream02", "collectionNo", "335A", "member", "SeoYeon");
        var yu = Map.<String, Object>of("id", "yu", "slug", "cream02-yubin-335a",
                "collectionId", "Cream02 YuBin 335A", "season", "Cream02", "collectionNo", "335A", "member", "YuBin");
        stubCatalog(List.of(seo, yu));
        var stored = new java.util.HashMap<String, com.example.triplesweb.entity.ObjektDescription>();
        var shared = new com.example.triplesweb.entity.ObjektDescription();
        shared.setObjektKey(com.example.triplesweb.util.ObjektDescriptionKeys.groupKey("Cream02", "335A"));
        shared.setDescription("공통으로 덮인 설명");
        stored.put(shared.getObjektKey(), shared);
        when(descriptions.findByObjektKey(anyString())).thenAnswer(call -> java.util.Optional.ofNullable(stored.get(call.getArgument(0))));
        when(descriptions.save(any())).thenAnswer(call -> {
            com.example.triplesweb.entity.ObjektDescription value = call.getArgument(0);
            stored.put(value.getObjektKey(), value);
            return value;
        });
        mvc.perform(get("/cosmo/objekts/seo").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value(""));
        mvc.perform(post("/cosmo/objekts/seo/description").accept(MediaType.APPLICATION_JSON).param("description", "넵튠"))
                .andExpect(status().isOk());
        mvc.perform(post("/cosmo/objekts/yu/description").accept(MediaType.APPLICATION_JSON).param("description", "제니스"))
                .andExpect(status().isOk());
        mvc.perform(get("/cosmo/objekts/seo").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value("넵튠"));
        mvc.perform(post("/cosmo/objekts/seo/description").accept(MediaType.APPLICATION_JSON).param("description", ""))
                .andExpect(status().isOk());
        mvc.perform(get("/cosmo/objekts/yu").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value("제니스"));
        mvc.perform(get("/cosmo/objekts/seo").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value(""));
    }

    @Test void modalShowsLocalDescriptionOnlyWithoutApolloPayload() throws Exception {
        var item = Map.<String,Object>of("id","uuid","slug","cream02-kotone-356a","season","Cream02","collectionNo","356A","member","Kotone");
        stubCatalog(List.of(item));
        mvc.perform(get("/cosmo/objekts/cream02-kotone-356a").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.description").value(""))
                .andExpect(jsonPath("$.apollo").doesNotExist());
        var stored = new com.example.triplesweb.entity.ObjektDescription();
        stored.setObjektKey("group-key");
        stored.setDescription("관리자 설명");
        when(descriptions.findByObjektKey(anyString())).thenReturn(java.util.Optional.of(stored));
        mvc.perform(get("/cosmo/objekts/cream02-kotone-356a").accept(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.description").value("관리자 설명"))
                .andExpect(jsonPath("$.apollo").doesNotExist());
    }

    @Test void combinedLookupUsesIndexAndNotLiveRpc() throws Exception {
        var item = Map.<String,Object>of("id", "uuid", "slug", "hayeoncc367z");
        stubCatalog(List.of(item));
        when(market.serialLookup(item, 1, 0)).thenReturn(Map.of("status","available","owner",Map.of("status","indexed","nickname","A"),"transfers",List.of()));
        mvc.perform(get("/cosmo/objekts/hayeoncc367z/lookup").param("serial","1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.owner.nickname").value("A"));
        verify(market, never()).owner(anyMap(), anyLong());
    }

    @Test void modalPreview() throws Exception {
        var item = new java.util.LinkedHashMap<String,Object>();
        for (String field : List.of("frontImage","backImage","thumbnailImage","seasonKey","classKey","artist","createdAt","searchText","backgroundColor","textColor")) item.put(field, "");
        item.putAll(Map.of("id","uuid","slug","hayeoncc367z","collectionId","Cream02 HaYeon 367Z","member","HaYeon","season","Cream02","class","Special","collectionNo","367Z","numberValue",367));
        stubCatalog(List.of(item));
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        var result = mvc.perform(get("/cosmo/objekts")).andExpect(status().isOk()).andReturn();
        org.assertj.core.api.Assertions.assertThat(result.getResponse().getContentAsString())
                .contains("href=\"/cosmo/objekts/incomplete\"", "data-admin-only", "hidden");
        java.nio.file.Files.writeString(java.nio.file.Path.of("build/objekt-modal-preview.html"), result.getResponse().getContentAsString());
        mvc.perform(get("/cosmo/objekts/hayeoncc367z").accept(MediaType.TEXT_HTML))
            .andExpect(redirectedUrl("/cosmo/objekts?objekt=hayeoncc367z"));
        String html = result.getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(html.indexOf("id=\"class-dropdown\""))
            .isGreaterThan(html.indexOf("id=\"season-dropdown\""))
            .isLessThan(html.indexOf("id=\"kind-dropdown\""));
        org.assertj.core.api.Assertions.assertThat(html.indexOf("id=\"kind-dropdown\""))
            .isLessThan(html.indexOf("id=\"sort-dropdown\""));
        org.assertj.core.api.Assertions.assertThat(html)
            .contains("data-serial-panel", "objektIssuedCount")
            .contains("objekt-detail-heading", "objekt-detail-post-links")
            .contains("id=\"objektDetailFavorite\"")
            .contains("objekt-fav-icon")
            .contains("id=\"objektDetailFavoriteCount\"")
            .contains("objekt-member-logo")
            .contains("/images/objekt-member-logos/clef.png")
            .contains("id=\"objektDescriptionEdit\"")
            .contains("수정하기")
            .contains("id=\"objektDescriptionScope\"")
            .contains("공유할 멤버")
            .contains("적용할 번호")
            .contains("id=\"objektDescriptionMembersToggle\"")
            .contains("id=\"objektDescriptionNumbersToggle\"")
            .contains("id=\"objektDescriptionMembers\"")
            .contains("id=\"objektDescriptionNumbers\"")
            .contains("id=\"objekt-kind-by-class\"")
            .contains("\"Special\":[\"367Z\"]")
            .contains("objekt-sell-link")
            .doesNotContain("관리자 · 상세 설명 편집")
            .doesNotContain("objekt-head-mints")
            .doesNotContain("발행량 7,193,056개")
            .doesNotContain("objektIssuedRanges", "objektIssuedTime").doesNotContain("id=\"objektDetailFullLink\"")
            .doesNotContain("objekt-modal-favorites-link")
            .doesNotContain("찜한 오브젝트 보기");
    }

    @Test void cardSupplyDoesNotShowPolygonPageTotal() throws Exception {
        var item = new java.util.LinkedHashMap<String, Object>();
        for (String field : List.of("frontImage", "backImage", "thumbnailImage", "seasonKey", "classKey", "artist",
                "createdAt", "searchText", "backgroundColor", "textColor", "seasonColor", "publicKey")) {
            item.put(field, "");
        }
        item.putAll(Map.of("id", "uuid", "slug", "few", "collectionId", "Cream02 SeoYeon 367Z", "member", "SeoYeon",
                "season", "Cream02", "class", "Special", "collectionNo", "367Z", "numberValue", 367));
        item.put("mintCount", 90L);
        item.put("mintCountKnown", true);
        stubCatalog(List.of(item));
        var seoyeon = new com.example.triplesweb.entity.Artist();
        seoyeon.setName("서연");
        seoyeon.setEngName("SeoYeon");
        seoyeon.setColor("#7B61FF");
        when(artists.findAll()).thenReturn(List.of(seoyeon));
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        mvc.perform(get("/cosmo/objekts")).andExpect(status().isOk())
                .andExpect(content().string(containsString("data-scroll-top")))
                .andExpect(content().string(containsString("header-objekt-jump")))
                .andExpect(content().string(not(containsString("objekt-head-mints"))))
                .andExpect(content().string(not(containsString("발행량 7,193,056개"))))
                .andExpect(content().string(containsString("objekt-card-supply")))
                .andExpect(content().string(containsString("발행량 90개")))
                .andExpect(content().string(containsString("objekt-member-chip")))
                .andExpect(content().string(containsString("objekt-member-logo")))
                .andExpect(content().string(containsString("objekt-member-name")))
                .andExpect(content().string(containsString("/images/objekt-member-logos/clef.png")));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].member").value("SeoYeon"))
                .andExpect(jsonPath("$.items[0].memberDisplay").value("윤서연"))
                .andExpect(jsonPath("$.items[0].memberHref").doesNotExist())
                .andExpect(jsonPath("$.items[0].memberColor").value("#7B61FF"))
                .andExpect(jsonPath("$.items[0].memberMarkMask").value("/images/objekt-member-logos/clef.png"))
                .andExpect(jsonPath("$.items[0].memberMarkFill").value("#7B61FF"));
    }

    @Test void unitCardPresentationAndSearchUseTheSameMemberData() throws Exception {
        var unit = Map.<String, Object>of("id", "unit-a", "slug", "unit-a", "collectionId", "Cream02 S1 x S20 601A",
                "member", "S1 x S20", "season", "Cream02", "collectionNo", "601A", "class", "Double",
                "thumbnailImage", "/images/image-upload-pending.png");
        var other = Map.<String, Object>of("id", "unit-b", "slug", "s10-contains-s1", "collectionId", "Cream02 S10 x S13 602A",
                "member", "S10 x S13", "season", "Cream02", "collectionNo", "602A", "class", "Double",
                "thumbnailImage", "/images/image-upload-pending.png");
        var solo = Map.<String, Object>of("id", "solo-c", "slug", "solo-c", "collectionId", "Cream02 ChaeWon 603A",
                "member", "ChaeWon", "season", "Cream02", "collectionNo", "603A", "class", "First",
                "thumbnailImage", "/images/image-upload-pending.png");
        var mapper = new ObjectMapper();
        List<Map<String, Object>> catalogItems = List.of(unit, other, solo).stream()
                .map(item -> ObjektCatalogDto.from(mapper.valueToTree(item)).toEntity())
                .map(ObjektCatalogDto::toView)
                .toList();
        stubCatalog(catalogItems);
        when(artists.findAll()).thenReturn(List.of(
                artistWithColor("윤서연", "#22AEFF"), artistWithColor("박시온", "#FF428A"),
                artistWithColor("서다현", "#FF9AD6"), artistWithColor("니엔", "#FF953F"),
                artistWithColor("김채원", "#C7A3E0")));
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));

        var preview = mvc.perform(get("/cosmo/objekts")).andExpect(status().isOk()).andReturn();
        java.nio.file.Files.writeString(java.nio.file.Path.of("build/objekt-unit-member-preview.html"),
                preview.getResponse().getContentAsString());
        Map<String, Object> previewResults = new LinkedHashMap<>();
        for (String query : List.of("", "s1", "s01", "s10", "s13", "s20", "s21", "seoyeon", "윤서연",
                "서연", "박시온", "시온", "채원", "cc601", "no-match")) {
            var response = mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("search", query))
                    .andExpect(status().isOk()).andReturn().getResponse();
            previewResults.put(query, mapper.readTree(response.getContentAsByteArray()));
        }
        java.nio.file.Files.writeString(java.nio.file.Path.of("build/objekt-unit-member-results.json"),
                mapper.writeValueAsString(previewResults));
        String html = mvc.perform(get("/cosmo/objekts").param("search", "서연"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        org.assertj.core.api.Assertions.assertThat(html)
                .contains("data-member=\"S1 x S20\"", "윤서연 × 박시온", "linear-gradient(135deg, #22AEFF, #FF428A)")
                .contains("objekt-member-logo--filled", "url('/images/objekt-member-logos/clef.png')", "Double</span>")
                .doesNotContain("data-member=\"S10 x S13\"", "/cosmo/objekts/member?name=")
                .doesNotContain("<a class=\"objekt-card-title\"", "<a class=\"objekt-member-chip\"");
        for (String query : List.of("s1", "s01", "s20", "seoyeon", "윤서연", "서연", "박시온", "시온", "cc601")) {
            mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("search", query))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.resultCount").value(1))
                    .andExpect(jsonPath("$.items[0].member").value("S1 x S20"))
                    .andExpect(jsonPath("$.items[0].memberDisplay").value("윤서연 × 박시온"))
                    .andExpect(jsonPath("$.items[0].memberColors[1]").value("#FF428A"));
        }
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("search", "s10"))
                .andExpect(jsonPath("$.items[0].memberMarkFill").value("linear-gradient(135deg, #FF9AD6, #FF953F)"))
                .andExpect(jsonPath("$.items[0].memberMarkMask").value("/images/objekt-member-logos/clef.png"))
                .andExpect(jsonPath("$.items[0].class").value("Double"));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("search", "채원"))
                .andExpect(jsonPath("$.items[0].member").value("김채원"))
                .andExpect(jsonPath("$.items[0].memberDisplay").value("김채원"));
        var detail = mvc.perform(get("/cosmo/objekts/unit-a").accept(org.springframework.http.MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.member").value("S1 x S20"))
                .andExpect(jsonPath("$.memberDisplay").value("윤서연 × 박시온")).andReturn();
        java.nio.file.Files.write(java.nio.file.Path.of("build/objekt-unit-member-detail.json"),
                detail.getResponse().getContentAsByteArray());
    }

    private static Artist artistWithColor(String name, String color) {
        var artist = new Artist();
        artist.setName(name);
        artist.setColor(color);
        return artist;
    }

    @Test void ownerResponseDoesNotExposeInternalVerificationFields() throws Exception {
        Map<String, Object> item = Map.of("id", "uuid", "slug", "sample");
        stubCatalog(List.of(item));
        when(market.owner(item, 1)).thenReturn(Map.of("status", "found", "serial", 1, "nickname", "테스트",
                "address", "0xprivate", "tokenId", "30000001", "verifiedAt", "time", "explorerUrl", "https://basescan.org"));
        mvc.perform(get("/cosmo/objekts/uuid/owner").param("serial", "1")).andExpect(status().isOk())
                .andExpect(jsonPath("$.nickname").value("테스트"))
                .andExpect(jsonPath("$.profileUrl").value("/cosmo/profiles/%ED%85%8C%EC%8A%A4%ED%8A%B8"))
                .andExpect(jsonPath("$.address").doesNotExist()).andExpect(jsonPath("$.tokenId").doesNotExist())
                .andExpect(jsonPath("$.verifiedAt").doesNotExist()).andExpect(jsonPath("$.explorerUrl").doesNotExist());
    }

    @Test void historyEndpointDoesNotRequireLiveOwnerVerification() throws Exception {
        Map<String, Object> item = Map.of("id", "uuid", "slug", "sample");
        stubCatalog(List.of(item));
        when(market.transfers(item, 1, 0)).thenReturn(Map.of("status", "available", "transfers", List.of()));
        mvc.perform(get("/cosmo/objekts/uuid/transfers").param("serial", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("available"))
                .andExpect(header().string("Cache-Control", "no-store"));
        verify(market, never()).owner(anyMap(), anyLong());
        mvc.perform(get("/cosmo/objekts/uuid/transfers").param("serial", "1").param("page", "-1"))
                .andExpect(status().isBadRequest());
    }

    @Test void mainFiltersRenderSharedSOrderAndNewestSeasonsIncludingTextOnlyExtras() throws Exception {
        List<Map<String, Object>> items = new java.util.ArrayList<>();
        String[] members = {"S1 X S9", "Jiyeon", "Alpha", "HyeRin", "SeoYeon", "S21", "ChaeWon", "김채원"};
        String[] seasons = {"Atom01", "Binary01", "Cream01", "Divine01", "Ever01", "Atom02", "Binary02", "Cream02"};
        for (int i = 0; i < seasons.length; i++) {
            Map<String, Object> item = new java.util.LinkedHashMap<>();
            for (String field : List.of("seasonKey", "classKey", "artist", "collectionNo", "numberValue", "createdAt", "searchText",
                    "thumbnailImage", "frontImage", "backImage", "collectionId", "class")) item.put(field, "");
            item.put("id", "id" + i); item.put("member", members[i % members.length]);
            item.put("season", seasons[i]); item.put("seasonKey", seasons[i]); items.add(item);
        }
        stubCatalog(items);
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        var result = mvc.perform(get("/cosmo/objekts")).andExpect(status().isOk())
                .andExpect(model().attribute("memberOptions", List.of("윤서연", "정혜린", "카에데", "김채원", "지연")))
                .andExpect(model().attribute("seasonOptions", List.of("Cream02", "Binary02", "Atom02", "Ever01", "Divine01", "Cream01", "Binary01", "Atom01")))
                .andExpect(content().string(not(containsString("data-value=\"S1 X S9\""))))
                .andExpect(content().string(not(containsString("data-value=\"Alpha\""))))
                .andExpect(content().string(containsString("data-objekt-group=\"other\"")))
                .andExpect(content().string(containsString("artist-tab-fallback"))).andReturn();
        java.nio.file.Files.writeString(java.nio.file.Path.of("build/objekt-all-preview.html"), result.getResponse().getContentAsString());
        org.assertj.core.api.Assertions.assertThat(result.getResponse().getContentAsString())
                .contains("background:#FF8389").contains("background:#83FF00")
                .doesNotContain("bg-[#00e8cb]")
                .contains("id=\"objekt-kind-input\"").contains("value=\"전체\"")
                .doesNotContain("value=\"ALL\"");
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("season", "Cream02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.items[0].seasonColor").value("#FF8389"));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("member", "S1 X S9"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resultCount").value(2));
        var legacy = mvc.perform(get("/cosmo/objekts").param("member", "S21"))
                .andExpect(status().isOk()).andExpect(model().attribute("objektCount", 3)).andReturn();
        java.nio.file.Files.writeString(java.nio.file.Path.of("build/objekt-filter-order-preview.html"), legacy.getResponse().getContentAsString());
        var other = mvc.perform(get("/cosmo/objekts").param("group", "other"))
                .andExpect(status().isOk()).andExpect(model().attribute("objektCount", 1)).andReturn();
        java.nio.file.Files.writeString(java.nio.file.Path.of("build/objekt-other-preview.html"), other.getResponse().getContentAsString());
        var membersPage = mvc.perform(get("/cosmo/objekts").param("group", "members"))
                .andExpect(status().isOk()).andExpect(model().attribute("objektCount", 7)).andReturn();
        java.nio.file.Files.writeString(java.nio.file.Path.of("build/objekt-members-preview.html"), membersPage.getResponse().getContentAsString());
    }

    @Test void unitObjectsMatchEitherSelectedMemberAndOthersPaginateSeparately() throws Exception {
        List<Map<String, Object>> items = new java.util.ArrayList<>(List.of(
                Map.of("id", "duo", "member", "S5 X S20"), Map.of("id", "five", "member", "Yooyeon"),
                Map.of("id", "twenty", "member", "Shion"), Map.of("id", "one", "member", "S1")));
        for (int i = 0; i < 25; i++) items.add(Map.of("id", "other" + i, "member", "Other" + i));
        stubCatalog(items);
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        for (String member : List.of("김유연", "박시온")) mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("member", member))
                .andExpect(status().isOk()).andExpect(jsonPath("$.resultCount").value(2))
                .andExpect(jsonPath("$.items[0].id").value("duo"));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("member", "김유연", "박시온"))
                .andExpect(jsonPath("$.resultCount").value(3));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("member", "정혜린"))
                .andExpect(jsonPath("$.resultCount").value(0));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("group", "members"))
                .andExpect(jsonPath("$.resultCount").value(4));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0").param("group", "other").param("member", "김유연"))
                .andExpect(jsonPath("$.resultCount").value(25)).andExpect(jsonPath("$.loaded").value(20))
                .andExpect(jsonPath("$.hasMore").value(true)).andExpect(jsonPath("$.items[0].id").value("other0"));
        mvc.perform(get("/cosmo/objekts/more").param("page", "1").param("group", "other"))
                .andExpect(jsonPath("$.loaded").value(5)).andExpect(jsonPath("$.hasMore").value(false))
                .andExpect(jsonPath("$.items[0].id").value("other20"));
    }

    @Test void searchPaginationReusesResultsUntilTheCatalogChanges() throws Exception {
        List<Map<String, Object>> items = new java.util.ArrayList<>();
        for (int i = 0; i < 21; i++) {
            items.add(Map.of("id", "card" + i, "searchText", "match", "member", "SeoYeon"));
        }
        stubCatalog(items);
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));

        mvc.perform(get("/cosmo/objekts/more").param("search", "match").param("page", "0"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.loaded").value(20));
        mvc.perform(get("/cosmo/objekts/more").param("search", "match").param("page", "1"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.loaded").value(1));
        verify(descriptions).findAll();

        when(catalog.findCollections("triples"))
                .thenReturn(List.of(Map.of("id", "new-card", "searchText", "match", "member", "SeoYeon")));
        mvc.perform(get("/cosmo/objekts/more").param("search", "match").param("page", "0"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.items[0].id").value("new-card"));
        verify(descriptions, times(2)).findAll();

        events.publishEvent(new ObjektDescriptionEditor.DescriptionsChanged());
        mvc.perform(get("/cosmo/objekts/more").param("search", "match").param("page", "0"))
                .andExpect(status().isOk());
        verify(descriptions, times(3)).findAll();
    }

    @Test void mintSortInvalidatesWhenSupplyChanges() throws Exception {
        stubCatalog(List.of(Map.of("id", "alpha", "slug", "alpha"), Map.of("id", "beta", "slug", "beta")));
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        when(market.mintsSignature()).thenReturn("initial");
        when(market.mintCount("alpha")).thenReturn(2L);
        when(market.mintCount("beta")).thenReturn(1L);
        mvc.perform(get("/cosmo/objekts/more").param("sort", "mint_high").param("page", "0"))
                .andExpect(jsonPath("$.items[0].id").value("alpha"));

        when(market.mintCount("beta")).thenReturn(3L);
        when(market.mintsSignature()).thenReturn("changed");
        mvc.perform(get("/cosmo/objekts/more").param("sort", "mint_high").param("page", "0"))
                .andExpect(jsonPath("$.items[0].id").value("beta"));
    }

    @Test void mintCountsCopyOnlyTheVisiblePage() throws Exception {
        List<Map<String, Object>> items = new java.util.ArrayList<>();
        for (int i = 0; i < 45; i++) {
            items.add(Map.of("id", "id" + i, "slug", "slug" + i, "member", "SeoYeon"));
        }
        stubCatalog(items);
        when(market.withMintCounts(anyList())).thenAnswer(call -> call.getArgument(0));
        mvc.perform(get("/cosmo/objekts/more").param("page", "0"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.loaded").value(20));
        org.mockito.ArgumentCaptor<List<Map<String, Object>>> copied =
                org.mockito.ArgumentCaptor.forClass(List.class);
        verify(market, atLeastOnce()).withMintCounts(copied.capture());
        for (List<Map<String, Object>> slice : copied.getAllValues()) {
            org.assertj.core.api.Assertions.assertThat(slice).hasSizeLessThanOrEqualTo(20);
        }
        verify(market, never()).withMintCounts(argThat(list -> list != null && list.size() > 20));
        verify(market, never()).withIssuedSupply(anyList());
    }

    @Test void pulseReturnsMemorySnapshotWithoutSerialFetch() throws Exception {
        var item = new LinkedHashMap<String, Object>();
        item.put("id", "uuid");
        item.put("slug", "hayeoncc367z");
        item.put("collectionId", "Cream02 HaYeon 367Z");
        stubCatalog(List.of(item));
        when(catalog.catalogSignature()).thenReturn("1:ab");
        when(catalog.catalogCount()).thenReturn(1);
        when(catalog.getLastSuccessfulRefreshMillis()).thenReturn(50L);
        when(market.mintsSignature()).thenReturn("1:cd");
        when(market.mintsRefreshedAt()).thenReturn(60L);
        when(market.mintCount("hayeoncc367z")).thenReturn(90L);
        when(live.dropWindow()).thenReturn(false);
        when(live.pollMs()).thenReturn(20000L);
        when(live.forceRefreshMs()).thenReturn(600000L);
        when(live.historyTtlMs()).thenReturn(30000L);
        mvc.perform(get("/cosmo/objekts/pulse").param("key", "uuid"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.catalogSig").value("1:ab"))
                .andExpect(jsonPath("$.mintsSig").value("1:cd"))
                .andExpect(jsonPath("$.catalogCount").value(1))
                .andExpect(jsonPath("$.dropWindow").value(false))
                .andExpect(jsonPath("$.pollMs").value(20000))
                .andExpect(jsonPath("$.forceRefreshMs").value(600000))
                .andExpect(jsonPath("$.supplies.uuid.status").value("available"))
                .andExpect(jsonPath("$.supplies.uuid.count").value(90));
        verify(market, never()).issuedSupply(any(), anyInt(), anyInt());
    }

    @Test void detailJsonIncludesLiveMintCountWithoutSerialFetch() throws Exception {
        var item = new LinkedHashMap<String, Object>();
        item.put("id", "uuid");
        item.put("slug", "hayeoncc367z");
        item.put("collectionId", "Cream02 HaYeon 367Z");
        item.put("member", "HaYeon");
        item.put("season", "Cream02");
        item.put("class", "Special");
        item.put("collectionNo", "367Z");
        stubCatalog(List.of(item));
        when(market.mintCount(anyMap())).thenReturn(90L);
        when(favorites.count(any())).thenReturn(3L);
        mvc.perform(get("/cosmo/objekts/hayeoncc367z").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mintCount").value(90))
                .andExpect(jsonPath("$.mintCountKnown").value(true))
                .andExpect(jsonPath("$.descriptionScope").value("group"))
                .andExpect(jsonPath("$.descriptionGroupCount").value(1))
                .andExpect(jsonPath("$.favoriteCount").value(3))
                .andExpect(jsonPath("$.isAdmin").value(false));
        verify(market, never()).issuedSupply(any(), anyInt(), anyInt());
        verify(catalog, never()).findCollections(any());
        verify(catalog).groupCount(any());
    }

    @Test void adminDetailJsonUsesIndexedGroupCount() throws Exception {
        var item = new LinkedHashMap<String, Object>();
        item.put("id", "uuid");
        item.put("slug", "hayeoncc367z");
        item.put("collectionId", "Cream02 HaYeon 367Z");
        item.put("member", "HaYeon");
        item.put("season", "Cream02");
        item.put("class", "Special");
        item.put("collectionNo", "367Z");
        stubCatalog(List.of(item));
        when(admin.isAdmin(any(), any())).thenReturn(true);
        org.mockito.Mockito.doReturn(24).when(catalog).groupCount(any());
        mvc.perform(get("/cosmo/objekts/hayeoncc367z").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isAdmin").value(true))
                .andExpect(jsonPath("$.descriptionGroupCount").value(24))
                .andExpect(jsonPath("$.descriptionShareMembers").isArray())
                .andExpect(jsonPath("$.descriptionSeasonNumbers").isArray());
        verify(catalog).groupCount(any());
        verify(catalog, atLeastOnce()).groupCards(anyString(), anyString());
        verify(catalog, atLeastOnce()).seasonCollectionNumbers(anyString());
    }

    @Test void favoritePutReturnsVisitorCount() throws Exception {
        var item = Map.<String, Object>of("id", "uuid", "slug", "hayeoncc367z");
        stubCatalog(List.of(item));
        when(favorites.contains(any(), any())).thenReturn(true);
        when(favorites.count(any())).thenReturn(4L);
        mvc.perform(put("/cosmo/objekts/hayeoncc367z/favorite").param("favorite", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.favorite").value(true))
                .andExpect(jsonPath("$.isFavorite").value(true))
                .andExpect(jsonPath("$.favoriteCount").value(4));
        verify(favorites).set(anyString(), any(), eq(true));
    }

    @Test void legacyDetailJsonGetStillAnswersWithoutRedirect() throws Exception {
        var item = Map.<String,Object>of("id","uuid","slug","cream02-hayeon-367z","season","Cream02","collectionNo","367Z","member","HaYeon");
        stubCatalog(List.of(item));
        mvc.perform(get("/cosmo/objekt/detail/hayeoncc367z").accept(MediaType.APPLICATION_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.detailUrl").value("/cosmo/objekts/hayeoncc367z"));
    }
}
