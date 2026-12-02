package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class CosmoProfileServiceTest {
    @Test @SuppressWarnings("unchecked") void ownershipSubsetCombinesSeasonsByClassWithoutProgressRows() {
        given(List.of(card("a","HaYeon","Double"),card("a","HaYeon","Double"),card("b","HaYeon","Double")),
                List.of(Map.of("slug","a","member","HaYeon","class","Double","season","Cream02","collectionNo","001Z"),
                        Map.of("slug","b","member","HaYeon","class","Double","season","Binary01","collectionNo","002Z"),
                        Map.of("slug","c","member","HaYeon","class","First","season","Atom01","collectionNo","003A")));
        var owned=profiles.profile("테스트","HaYeon","members","members","owned");
        var classes=(List<Map<String,Object>>)owned.get("checklistClasses");
        assertThat(classes).hasSize(1);
        assertThat(classes.get(0)).containsEntry("klass","Double").containsEntry("count",2).doesNotContainKeys("percent","complete");
        assertThat((List<Map<String,Object>>)classes.get(0).get("cards")).hasSize(2);
        var missing=profiles.profile("테스트","HaYeon","members","members","missing");
        assertThat((List<Map<String,Object>>)missing.get("checklistClasses")).hasSize(1)
                .first().satisfies(row->assertThat(row).containsEntry("klass","First").containsEntry("count",1));
    }
    private final CosmoCollectionService collections = mock(CosmoCollectionService.class);
    private final ObjektService catalog = mock(ObjektService.class);
    private final ArtistSnapshotService artists = mock(ArtistSnapshotService.class);
    private final CosmoProfileService profiles = new CosmoProfileService(collections, catalog, artists);

    private static Map<String, Object> card(String slug, String member, String klass) {
        return Map.of("slug", slug, "member", member, "objektClass", klass, "season", "Cream02", "artist", "triples");
    }
    private void given(List<Map<String, Object>> held, List<Map<String, Object>> all) {
        when(collections.search("테스트", 0)).thenReturn(Map.of("allCards", held, "ownedCount", held.size(),
                "nickname", "테스트", "profileUrl", "/cosmo/profiles/%ED%85%8C%EC%8A%A4%ED%8A%B8"));
        when(catalog.findCollections("triples")).thenReturn(all);
        when(artists.findAll()).thenReturn(List.of());
    }
    @Test @SuppressWarnings("unchecked") void duplicateCopiesDoNotInflateCompletionAndWelcomeIsExcluded() {
        given(List.of(card("a", "HaYeon", "Double"), card("a", "HaYeon", "Double"), card("welcome", "HaYeon", "Welcome")),
                List.of(Map.of("slug", "a", "member", "HaYeon", "class", "Double", "season", "Cream02"),
                        Map.of("slug", "b", "member", "HaYeon", "class", "First", "season", "Cream02"),
                        Map.of("slug", "welcome", "member", "HaYeon", "class", "Welcome", "season", "Cream02")));
        var view = profiles.profile("테스트", "");
        assertThat(view).containsEntry("uniqueCount", 2L).containsEntry("ownedCount", 3)
                .containsEntry("overallOwned", 1).containsEntry("overallMissing", 1)
                .containsEntry("overallTotal", 2).containsEntry("overallPercent", 50)
                .containsEntry("hasOverallProgress", true)
                .containsEntry("hasMemberProgress", true)
                .containsEntry("hasTopMemberProgress", true)
                .doesNotContainKeys("memberCount");
        assertThat((List<Map<String, Object>>) view.get("memberProgress")).isNotEmpty()
                .first().satisfies(row -> assertThat(row)
                        .containsEntry("member", "정하연")
                        .containsEntry("owned", 1L)
                        .containsEntry("total", 2)
                        .containsEntry("percent", 50));
        assertThat((List<Map<String, Object>>) view.get("topMemberProgress")).isNotEmpty()
                .first().satisfies(row -> assertThat(row)
                        .containsEntry("rank", 1)
                        .containsEntry("member", "정하연"));
        var classStats = (List<Map<String, Object>>) view.get("classStats");
        assertThat(classStats).extracting(r -> r.get("label")).containsExactlyInAnyOrder("Double", "First");
        assertThat(classStats).filteredOn(r -> "Double".equals(r.get("label")))
                .first().satisfies(r -> assertThat(r).containsEntry("owned", 1).containsEntry("total", 1).containsEntry("percent", 100));
        assertThat(classStats).filteredOn(r -> "First".equals(r.get("label")))
                .first().satisfies(r -> assertThat(r).containsEntry("owned", 0).containsEntry("total", 1).containsEntry("percent", 0));
    }
    @Test void missingCatalogDoesNotFabricateOverallProgress() {
        given(List.of(card("a", "HaYeon", "Double")), List.of());
        var view = profiles.profile("테스트", "");
        assertThat(view).containsEntry("hasOverallProgress", false).containsEntry("overallTotal", 0);
    }
    @Test void emptyProfileHasNoInventedStatistics() {
        given(List.of(), List.of());
        assertThat(profiles.profile("테스트", "")).containsEntry("hasStats", false)
                .containsEntry("uniqueCount", 0L).containsEntry("hasOverallProgress", false)
                .containsEntry("hasOtherProgress", false)
                .containsEntry("hasMemberProgress", false)
                .containsEntry("hasTopMemberProgress", false)
                .doesNotContainKeys("memberCount");
    }

    private static Map<String, Object> kind(String slug, String member, String season, String klass, String number) {
        return Map.of("slug", slug, "member", member, "season", season, "class", klass,
                "collectionNo", number, "collectionId", season + " " + member + " " + number,
                "thumbnailImage", "https://example.com/" + slug + ".webp");
    }

    @Test @SuppressWarnings("unchecked") void checklistIncludesMissingKindsAndSortsNumbersNumericallyWithinEachClass() {
        given(List.of(card("owned", "HaYeon", "First"), card("owned", "HaYeon", "First")), List.of(
                kind("n101", "HaYeon", "Cream02", "First", "101Z"),
                kind("owned", "HaYeon", "Cream02", "First", "20Z"),
                kind("n3", "HaYeon", "Cream02", "First", "003Z"),
                kind("n201", "HaYeon", "Cream02", "Special", "201Z"),
                kind("welcome", "HaYeon", "Cream02", "Welcome", "000Z"),
                kind("other", "YuBin", "Cream02", "First", "001Z")));
        var view = profiles.profile("테스트", "hayeon");
        assertThat(view).containsEntry("checklistOwned", 1).containsEntry("checklistTotal", 5)
                .containsEntry("checklistMissing", 4).containsEntry("checklistPercent", 20)
                .containsEntry("hasProgressMember", true);
        var seasons = (List<Map<String, Object>>) view.get("checklistSeasons");
        assertThat(seasons).hasSize(1);
        var groups = (List<Map<String, Object>>) seasons.get(0).get("groups");
        assertThat(groups).extracting(row -> row.get("klass")).containsExactly("First", "Special", "Welcome");
        var cards = (List<Map<String, Object>>) groups.get(0).get("cards");
        assertThat(cards).extracting(row -> row.get("number")).containsExactly("003Z", "20Z", "101Z");
        assertThat(cards.get(0)).containsEntry("owned", false).containsEntry("copies", 0L);
        assertThat(cards.get(1)).containsEntry("owned", true).containsEntry("copies", 2L);
        assertThat(groups.get(0)).containsEntry("complete", false).containsEntry("missing", 2);
    }

    @Test @SuppressWarnings("unchecked") void membersWithNoHoldingsCanStillOpenTheirEntireCatalog() {
        given(List.of(), List.of(kind("a", "YuBin", "Atom01", "First", "101Z"),
                kind("b", "YuBin", "Cream02", "Special", "201Z")));
        var view = profiles.profile("테스트", "YuBin");
        assertThat(view).containsEntry("checklistOwned", 0).containsEntry("checklistTotal", 2)
                .containsEntry("selectedMember", "공유빈");
        assertThat((List<Map<String, Object>>) view.get("checklistSeasons")).extracting(row -> row.get("season"))
                .containsExactly("Cream02", "Atom01");
        var overview = profiles.profile("테스트", "");
        assertThat(overview).containsEntry("overallOwned", 0).containsEntry("overallTotal", 2)
                .containsEntry("overallPercent", 0).containsEntry("hasOverallProgress", true);
    }

    @Test @SuppressWarnings("unchecked") void seasonCompletionUsesDistinctCatalogKindsNotCopyCount() {
        var kind = kind("a", "HaYeon", "Cream02", "First", "101Z");
        given(List.of(card("a", "HaYeon", "First"), card("a", "HaYeon", "First")), List.of(kind, kind));
        var view = profiles.profile("테스트", "HaYeon");
        assertThat(view).containsEntry("checklistTotal", 1).containsEntry("checklistOwned", 1);
        assertThat(((List<Map<String, Object>>) view.get("checklistSeasons")).get(0))
                .containsEntry("complete", true).containsEntry("percent", 100);
    }

    @Test void profileMergesAliasesAndLegacyMemberUrlsSelectTheUnifiedName() {
        given(List.of(card("a", "S21", "First"), card("b", "ChaeWon", "First")), List.of(
                kind("a", "S21", "Cream02", "First", "101Z"),
                kind("b", "ChaeWon", "Cream02", "First", "102Z"),
                kind("c", "김채원", "Cream02", "First", "103Z")));
        var view = profiles.profile("테스트", "S21");
        assertThat(view).containsEntry("selectedMember", "김채원").containsEntry("checklistTotal", 3)
                .containsEntry("checklistOwned", 2);
        var overview = profiles.profile("테스트", "");
        assertThat(overview).containsEntry("overallOwned", 2).containsEntry("overallTotal", 3)
                .containsEntry("overallPercent", 66);
    }

    @Test @SuppressWarnings("unchecked") void unitObjektsCountTowardEachSoloMemberChecklist() {
        given(List.of(card("unit", "S19 X S24", "Unit")), List.of(
                kind("solo19", "HaYeon", "Cream02", "First", "101Z"),
                kind("solo24", "Jiyeon", "Cream02", "First", "102Z"),
                kind("unit", "S19 X S24", "Cream02", "Unit", "201Z")));
        var hayeon = profiles.profile("테스트", "정하연");
        assertThat(hayeon).containsEntry("checklistTotal", 2).containsEntry("checklistOwned", 1);
        var jiyeon = profiles.profile("테스트", "지연");
        assertThat(jiyeon).containsEntry("checklistTotal", 2).containsEntry("checklistOwned", 1);
        var overview = profiles.profile("테스트", "");
        assertThat(overview).containsEntry("overallOwned", 1).containsEntry("overallTotal", 3)
                .containsEntry("overallPercent", 33);
    }

    @Test @SuppressWarnings("unchecked") void otherObjektsLikeZenithAreMergedIntoOtherProgress() {
        given(List.of(card("z1", "zenith", "Special")), List.of(
                kind("z1", "zenith", "Cream02", "Special", "001Z"),
                kind("z2", "zenith", "Cream02", "Special", "002Z"),
                kind("alpha", "Alpha", "Cream02", "Special", "003Z")));
        var view = profiles.profile("테스트", "");
        assertThat(view).containsEntry("hasOtherProgress", true)
                .containsEntry("overallOwned", 1).containsEntry("overallTotal", 3);
        var other = ((List<Map<String, Object>>) view.get("otherProgress")).get(0);
        assertThat(other).containsEntry("member", "기타 옵젝").containsEntry("owned", 1L).containsEntry("total", 3)
                .containsEntry("percent", 33).containsEntry("progressUrl",
                        "/cosmo/profiles/%ED%85%8C%EC%8A%A4%ED%8A%B8?tab=members&group=other");
        var detail = profiles.profile("테스트", "", "other", "members");
        assertThat(detail).containsEntry("isOtherGroup", true).containsEntry("checklistTotal", 3)
                .containsEntry("checklistOwned", 1).containsEntry("checklistMissing", 2);
    }

    @Test @SuppressWarnings("unchecked") void otherChecklistIncludesAtom01ZeroClassKinds() {
        given(List.of(card("aaa", "AAA", "Zero")), List.of(
                kind("aaa", "AAA", "Atom01", "Zero", "000Z"),
                kind("tok", "TokyoHaus", "Atom01", "Zero", "000Z"),
                kind("kre", "+(KR)E", "Atom01", "Zero", "000Z"),
                kind("ts", "tripleS", "Atom01", "Zero", "000Z"),
                kind("z", "zenith", "Cream02", "Double", "082Z")));
        var view = profiles.profile("테스트", "", "other", "members", "all");
        assertThat(view).containsEntry("checklistTotal", 5).containsEntry("checklistOwned", 1);
        assertThat((List<Map<String, Object>>) view.get("checklistSeasons"))
                .extracting(row -> row.get("season")).contains("Atom01", "Cream02");
    }

    @Test @SuppressWarnings("unchecked") void ownershipFilterWorksForMemberAndOtherChecklists() {
        given(List.of(card("owned", "HaYeon", "First")), List.of(
                kind("owned", "HaYeon", "Cream02", "First", "20Z"),
                kind("miss", "HaYeon", "Cream02", "First", "003Z"),
                kind("miss2", "HaYeon", "Cream02", "First", "004Z")));
        var ownedOnly = profiles.profile("테스트", "HaYeon", "members", "members", "owned");
        assertThat(ownedOnly).containsEntry("isOwnershipOwned", true).containsEntry("checklistVisible", 1)
                .containsEntry("checklistTotal", 3).containsEntry("checklistOwned", 1);
        assertThat(((List<Map<String, Object>>) ownedOnly.get("checklistSeasons")).get(0))
                .containsEntry("owned", 1).containsEntry("missing", 2).containsEntry("shown", 1).containsEntry("total", 3);
        var cards = ((List<Map<String, Object>>) ((List<Map<String, Object>>)
                ((List<Map<String, Object>>) ownedOnly.get("checklistSeasons")).get(0).get("groups")).get(0).get("cards"));
        assertThat(cards).hasSize(1);
        assertThat(cards.get(0)).containsEntry("owned", true);
        var missingOnly = profiles.profile("테스트", "HaYeon", "members", "members", "missing");
        assertThat(missingOnly).containsEntry("checklistVisible", 2).containsEntry("checklistMissing", 2);
        assertThat(((List<Map<String, Object>>) missingOnly.get("checklistSeasons")).get(0))
                .containsEntry("owned", 1).containsEntry("missing", 2).containsEntry("shown", 2).containsEntry("total", 3);

        given(List.of(card("z1", "zenith", "Special")), List.of(
                kind("z1", "zenith", "Cream02", "Special", "001Z"),
                kind("z2", "zenith", "Cream02", "Special", "002Z")));
        var missingOther = profiles.profile("테스트", "", "other", "members", "missing");
        assertThat(missingOther).containsEntry("isOwnershipMissing", true).containsEntry("checklistVisible", 1)
                .containsEntry("ownershipOwnedUrl",
                        "/cosmo/profiles/%ED%85%8C%EC%8A%A4%ED%8A%B8?tab=members&group=other&ownership=owned");
    }
}
