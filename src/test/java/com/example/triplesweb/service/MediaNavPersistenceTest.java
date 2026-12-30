package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.entity.MediaNavMeta;
import com.example.triplesweb.entity.MediaNavSubsection;
import com.example.triplesweb.entity.MediaNavSubsectionId;
import com.example.triplesweb.entity.MediaNavTab;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaNavRelocation.Destination;
import com.example.triplesweb.repository.MediaNavMetaRepository;
import com.example.triplesweb.repository.MediaNavSubsectionRepository;
import com.example.triplesweb.repository.MediaNavTabRepository;
import com.example.triplesweb.repository.MediaRepository;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.junit.jupiter.api.Assertions.assertTimeout;

@DataJpaTest(showSql = false, properties = {
        "spring.datasource.url=jdbc:h2:mem:media_nav_seed;MODE=MySQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.database-platform=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Import({MediaNavService.class, MediaCatalogCache.class})
class MediaNavPersistenceTest {
    @Autowired MediaNavService service;
    @Autowired MediaNavTabRepository tabs;
    @Autowired MediaNavSubsectionRepository subsections;
    @Autowired MediaRepository media;
    @Autowired MediaNavMetaRepository meta;
    @Autowired EntityManager entityManager;

    private record FixtureTab(String key, String label, List<String> subs, List<String> expectedSubDestinations) {}
    private record Deletion(String tab, String sub, Destination target) {
        @Override public String toString() {
            return sub == null ? tab : tab + "/" + sub;
        }
    }

    private static final List<FixtureTab> LIVE_LAYOUT = List.of(
            layout("mv", "MV", "뮤비|티저|하라메|리액션|스페셜 클립", "1,0,0,0,0"),
            layout("signal", "SIGNAL", "가평 HAUS|도쿄 HAUS|성수/여의도/남산 HAUS|ASSEMBLE24|ing~|WEEKLY", "1,0,0,0,0,0"),
            layout("behind", "비하인드", "퍼포먼스|오브젝트|음방♪|행사 · 해외|시구 · 시타|스페셜 클립", "1,0,music/6,0,0,0"),
            layout("secret", "시크릿베이스", "시즌1|시즌2", "1,0"),
            layout("shorts", "Shorts & 릴스", "챌린지|챌린지 품앗이|도우인|비하인드|미리보기|기타", "1,0,5,behind/~,5,0"),
            layout("music", "음방", "더쇼|쇼챔|엠카|뮤뱅|음중|인가|기타", "6,6,6,6,6,6,0"),
            layout("cam", "직캠", "단체|개인", "1,0"),
            layout("content", "트리플에스 콘텐츠", "주만사|운명의 미소녀|ㅇㅇ교실|aSSSmr|(  )인의 식탁|방학|SONG|SIGNAL LIVE|그래비티|기타",
                    "9,9,9,9,9,9,9,signal/~,9,0"),
            layout("external", "외부 콘텐츠", "13년 차 신인 김채연|마법소녀 정하연|나서지유|모짜렐라|행사 & 시상식|기타",
                    "5,5,5,5,5,0"),
            layout("badge", "배지전쟁", "시즌1|시즌2|시즌3|시즌4|비하인드|티저", "1,0,1,2,behind/~,0"),
            layout("cheer", "응원법", "", ""),
            layout("s", "S", "", ""));

    private static final Destination CONTENT_OTHER = new Destination("content", "9");
    private static final Destination POOL = new Destination("pool", null);

    @BeforeEach
    void resetNavCache() {
        service.forgetCache();
    }

    @Test
    void onlySocialRowsInShortsBlockDeletingTheShortsTab() {
        service.state();
        media.saveAndFlush(Media.builder().youtubeId("abcdefghijk")
                .provider(com.example.triplesweb.media.MediaProvider.INSTAGRAM)
                .tab("shorts").subsection("challenge").mediaTitle("레거시 쇼츠").mediaDur("0:15")
                .adminClassified(true).build());
        media.saveAndFlush(Media.builder().youtubeId("tt:123456")
                .provider(com.example.triplesweb.media.MediaProvider.TIKTOK)
                .providerPostId("123456").sourceUrl("https://www.tiktok.com/@account/video/123456")
                .tab("shorts").subsection("challenge").mediaTitle("틱톡").mediaDur("").adminClassified(true).build());

        assertThatIllegalArgumentException().isThrownBy(() -> service.deleteTab("shorts"));
        assertThat(media.findByYoutubeIdIgnoreCase("tt:123456")).get()
                .extracting(Media::getTab, Media::getSubsection).containsExactly("shorts", "challenge");
        assertThat(media.findByYoutubeIdIgnoreCase("abcdefghijk")).get()
                .extracting(Media::getProvider).isEqualTo(com.example.triplesweb.media.MediaProvider.INSTAGRAM);

        Media moved = media.findByYoutubeIdIgnoreCase("tt:123456").orElseThrow();
        moved.setTab("mv");
        moved.setSubsection("");
        entityManager.flush();
        service.deleteTab("shorts");
        assertThat(media.findByYoutubeIdIgnoreCase("tt:123456")).get()
                .extracting(Media::getTab, Media::getSubsection).containsExactly("mv", "");
        assertThat(media.findByYoutubeIdIgnoreCase("abcdefghijk")).get()
                .extracting(Media::getTab).isNotEqualTo("shorts");
    }

    @Test
    void deletingAnotherTabRelocatesItsSocialRowsAndKeepsUploadFiles() {
        service.state();
        Media social = media.saveAndFlush(Media.builder().youtubeId("tt:abcdef0123456789abcd")
                .provider(com.example.triplesweb.media.MediaProvider.TIKTOK)
                .providerPostId("abcdef0123456789abcd")
                .sourceUrl("https://www.tiktok.com/@account/video/123456")
                .videoUrl("/uploads/videos/media-social/2026-12-21/" + "a".repeat(32) + ".mp4")
                .coverUrl("/uploads/images/media-social/2026-12-21/" + "b".repeat(32) + ".jpg")
                .tab("mv").subsection("").mediaTitle("뮤비 틱톡").mediaDur("").adminClassified(true).build());

        service.deleteTab("mv");
        entityManager.flush();
        entityManager.clear();

        Media moved = media.findById(social.getId()).orElseThrow();
        assertThat(moved.getTab()).isNotEqualTo("mv");
        assertThat(moved.getVideoUrl()).isEqualTo(social.getVideoUrl());
        assertThat(moved.getCoverUrl()).isEqualTo(social.getCoverUrl());
        assertThat(moved.getProviderPostId()).isEqualTo("abcdef0123456789abcd");
    }

    @Test
    void addingASubsectionStoresTheDefaultTabFirst() {
        MediaNavService.SubDef created = service.createSubsection("signal", "새 시기");

        assertThat(created.label()).isEqualTo("새 시기");
        assertThat(tabs.findById("signal")).get().extracting(tab -> tab.getLabel()).isEqualTo("SIGNAL");
        assertThat(subsections.findByIdTabKeyOrderBySortOrderAsc("signal"))
                .extracting(MediaNavSubsection::getLabel)
                .contains("가평 HAUS", "새 시기");
        assertThat(service.state().ready()).isTrue();

        service.createSubsection("signal", "한 번 더");
        assertThat(subsections.findByIdTabKeyOrderBySortOrderAsc("signal"))
                .filteredOn(row -> "가평 HAUS".equals(row.getLabel()))
                .hasSize(1);
    }

    @Test
    void addingATabOnAnEmptyCatalogKeepsTheDefaults() {
        service.createTab("새 탭");

        assertThat(service.state().ready()).isTrue();
        assertThat(service.state().tabs()).extracting(MediaNavService.TabDef::key)
                .contains("signal", "mv");
        assertThat(service.state().tabs()).extracting(MediaNavService.TabDef::label)
                .contains("SIGNAL", "새 탭");
    }

    @Test
    void missingClassificationSubsectionIsCreatedFromTheDefaultName() {
        service.createTab("자리");
        subsections.deleteById(new MediaNavSubsectionId("music", "other"));
        service.forgetCache();

        assertThat(service.ensureClassificationSubsection("music", "other")).isEqualTo("other");
        assertThat(subsections.findById(new MediaNavSubsectionId("music", "other")))
                .get().extracting(MediaNavSubsection::getLabel).isEqualTo("기타");
        assertThat(service.ensureClassificationSubsection("music", "other")).isEqualTo("other");
        assertThat(service.ensureClassificationSubsection("music", "없는키")).isNull();
        assertThat(service.ensureClassificationSubsection("없는탭", "other")).isNull();
    }

    @Test
    void uploadsReuseBadgeAliasesAndOnlyAddCanonicalNewSeasonsOnce() {
        String badge = service.createTab("배지 전쟁").key();
        String alias = service.createSubsection(badge, "배지전쟁5").key();
        assertThat(service.ensureUploadSeason(badge, "시즌5")).isEqualTo(alias);
        String season = service.ensureUploadSeason(badge, "시즌6");
        assertThat(service.ensureUploadSeason(badge, "시즌6")).isEqualTo(season);
        assertThatIllegalArgumentException().isThrownBy(() -> service.ensureUploadSeason(badge, "배지전쟁6"));
        assertThatIllegalArgumentException().isThrownBy(() -> service.ensureUploadSeason(badge, "시즌4"));
        assertThatIllegalArgumentException().isThrownBy(() -> service.ensureUploadSeason("secret", "시즌5"));
        assertThat(subsections.findByIdTabKeyOrderBySortOrderAsc(badge))
                .extracting(MediaNavSubsection::getLabel).containsExactly("배지전쟁5", "시즌6");
        String secret3 = service.ensureUploadSeason("secret", "시즌3");
        assertThat(service.ensureUploadSeason("secret", "시즌3")).isEqualTo(secret3);
        String secret4 = service.ensureUploadSeason("secret", "시즌4");
        assertThat(service.ensureUploadSeason("secret", "시즌4")).isEqualTo(secret4);
        assertThat(subsections.findByIdTabKeyOrderBySortOrderAsc("secret"))
                .extracting(MediaNavSubsection::getLabel).contains("시즌1", "시즌2", "시즌3", "시즌4");
    }

    @Test
    void movesAndRecolorsTabsAndSubsectionsIndependently() {
        var first = service.createTab("방송", "#123abc");
        var second = service.createTab("뮤직", "#FEDCBA");
        var firstSub = service.createSubsection(first.key(), "A", "#777777");
        var secondSub = service.createSubsection(first.key(), "B", "#000000");
        service.createSubsection(second.key(), "다른 탭", "#00FF00");

        service.moveTab(second.key(), -1);
        service.moveSubsection(first.key(), secondSub.key(), -1);
        service.updateTab(first.key(), null, "#ABCDEF");
        service.updateSubsection(first.key(), firstSub.key(), "새 이름", "#ABC123");
        service.forgetCache();

        var list = service.state().tabs();
        assertThat(list.subList(list.size() - 2, list.size())).extracting(MediaNavService.TabDef::key)
                .containsExactly(second.key(), first.key());
        var moved = list.get(list.size() - 1);
        assertThat(moved.label()).isEqualTo("방송");
        assertThat(moved.color()).isEqualTo("#ABCDEF");
        assertThat(moved.subsections()).containsExactly(
                new MediaNavService.SubDef(secondSub.key(), "B", "#000000"),
                new MediaNavService.SubDef(firstSub.key(), "새 이름", "#ABC123"));
        assertThat(list.get(list.size() - 2).subsections()).extracting(MediaNavService.SubDef::label)
                .containsExactly("다른 탭");
    }

    @Test
    void creatingAndRenamingTabsLeavesExistingVideosWhereTheyAre() {
        Media fancam = saveVideo("navkeep1", "fancam", "solo", "직캠 영상", false);
        Media mv = saveVideo("navkeep2", "mv", null, "Rising MV", true);

        service.createTab("새 탭");
        service.createSubsection("fancam", "새 분류");
        service.renameTab("fancam", "팬캠");
        service.renameSubsection("fancam", "solo", "솔로");
        media.flush();

        assertVideo(fancam.getId(), "fancam", "solo");
        assertVideo(mv.getId(), "mv", null);
    }

    @Test
    void deletingATabMovesOnlyThatTabsVideosToOtherContent() {
        Media auto = saveVideo("navdel1", "fancam", "solo", "Rising MV", false);
        Media admin = saveVideo("navdel2", "fancam", "group", "관리자 직캠", true);
        Media other = saveVideo("navdel3", "mv", null, "다른 탭 영상", false);

        service.deleteTab("fancam");
        media.flush();

        assertVideo(auto.getId(), "contents", "other");
        assertVideo(admin.getId(), "contents", "other");
        assertVideo(other.getId(), "mv", null);
    }

    @Test
    void deletingASubsectionUsesFirstRemainingSubsection() {
        Media solo = saveVideo("navsub1", "fancam", "solo", "개인 직캠", false);
        Media adminSolo = saveVideo("navsub2", "fancam", "solo", "관리자 개인", true);
        Media both = saveVideo("navsub3", "fancam", "solo,group", "복수 속탭", false);
        Media group = saveVideo("navsub4", "fancam", "group", "단체 직캠", false);
        Media other = saveVideo("navsub5", "mv", null, "다른 탭", false);

        service.deleteSubsection("fancam", "solo");
        media.flush();

        assertVideo(solo.getId(), "fancam", "group");
        assertVideo(adminSolo.getId(), "fancam", "group");
        assertVideo(both.getId(), "fancam", "group");
        assertVideo(group.getId(), "fancam", "group");
        assertVideo(other.getId(), "mv", null);
    }

    @ParameterizedTest(name = "delete {0}")
    @MethodSource("allDeletions")
    void deletingEveryTopLevelAndChildTabMatchesTheExpectedTable(Deletion deletion) {
        seedLayout(LIVE_LAYOUT);
        assertDeletion(deletion);
    }

    @ParameterizedTest(name = "chain of {0} deletions")
    @ValueSource(ints = {2, 3})
    void chainedDeletesRelocatePreviouslyMovedVideosAgain(int length) {
        seedLayout(LIVE_LAYOUT);
        var sourceTabs = List.of("shorts", "signal", "badge", "external");
        var first = sourceTabs.get(new Random(20261220 + length).nextInt(sourceTabs.size()));
        assertTimeout(Duration.ofSeconds(3), () -> {
            assertDeletion(new Deletion(first, null, CONTENT_OTHER));
            if (length == 3) assertDeletion(new Deletion("content", "9", new Destination("content", "0")));
            assertDeletion(new Deletion("content", null, POOL));
        });
    }

    @Test
    void deletingAllTabsInSeededOrderEventuallyMovesEveryVideoToPool() {
        seedLayout(LIVE_LAYOUT);
        var order = new ArrayList<>(LIVE_LAYOUT.stream().map(FixtureTab::key).toList());
        Collections.shuffle(order, new Random(20261220));
        for (String key : order) {
            Destination expected = order.indexOf(key) < order.indexOf("content") ? CONTENT_OTHER : POOL;
            assertDeletion(new Deletion(key, null, expected));
        }
        assertThat(media.findAll()).allSatisfy(row -> {
            assertThat(row.getTab()).isEqualTo("pool");
            assertThat(row.getSubsection()).isNull();
        });
    }

    @Test
    void deletingOnlySubsectionLeavesVideosInTheParent() {
        seedLayout(List.of(layout("single", "공식", "무대", "~")));
        assertDeletion(new Deletion("single", "0", new Destination("single", "")));
    }

    private static Stream<Deletion> allDeletions() {
        return LIVE_LAYOUT.stream().flatMap(tab -> Stream.concat(
                Stream.of(new Deletion(tab.key(), null, "content".equals(tab.key()) ? POOL : CONTENT_OTHER)),
                IntStream.range(0, tab.subs().size()).mapToObj(index -> {
                    String expected = tab.expectedSubDestinations().get(index);
                    String[] parts = expected.split("/");
                    return new Deletion(tab.key(), String.valueOf(index), parts.length == 2
                            ? new Destination(parts[0], child(parts[1]))
                            : new Destination(tab.key(), child(expected)));
                })));
    }

    private static String child(String cell) {
        return "~".equals(cell) ? "" : cell;
    }

    private static FixtureTab layout(String key, String label, String subs, String expected) {
        return new FixtureTab(key, label, subs.isEmpty() ? List.of() : List.of(subs.split("\\|")),
                expected.isEmpty() ? List.of() : List.of(expected.split(",")));
    }

    private void seedLayout(List<FixtureTab> layout) {
        var ready = new MediaNavMeta();
        ready.setId(1);
        ready.setReady(true);
        meta.save(ready);
        var artist = new Artist();
        artist.setName("테스트 출연");
        artist.setEngName("Test Cast");
        artist.setNationality("KR");
        artist.setBirthDate("2000-01-01");
        artist.setRevealDate("2020-01-01");
        artist.setDormEntryDate("2020-01-01");
        artist.setColor("#FFFFFF");
        entityManager.persist(artist);
        var videos = new ArrayList<Media>();
        for (FixtureTab fixture : layout) {
            var tab = new MediaNavTab();
            tab.setTabKey(fixture.key());
            tab.setLabel(fixture.label());
            tab.setSortOrder(layout.indexOf(fixture));
            tabs.save(tab);
            for (int i = 0; i < fixture.subs().size(); i++) {
                String key = String.valueOf(i);
                var sub = new MediaNavSubsection();
                sub.setId(new MediaNavSubsectionId(fixture.key(), key));
                sub.setLabel(fixture.subs().get(i));
                sub.setSortOrder(i);
                subsections.save(sub);
                addVideo(videos, fixture.key(), key, artist);
                addVideo(videos, fixture.key(), key, artist);
            }
            addVideo(videos, fixture.key(), null, artist);
            addVideo(videos, fixture.key(), "", artist);
            if (fixture.key().equals("shorts")) addVideo(videos, fixture.key(), "0,1", artist);
        }
        media.saveAllAndFlush(videos);
        entityManager.clear();
    }

    private static void addVideo(List<Media> videos, String tab, String sub, Artist artist) {
        int index = videos.size();
        videos.add(Media.builder().youtubeId("nav-fixture-" + index).mediaTitle("영상 " + index)
                .description("설명 " + index).mediaDur("3:00").viewCount((long) index).sortOrder(index + 100L)
                .publishedOn(LocalDate.of(2026, 1, 1).plusDays(index)).channelId("fixture-channel")
                .tab(tab).subsection(sub).curatedTab(index % 2 == 0).adminClassified(index % 3 == 0)
                .artists(Set.of(artist)).build());
    }

    private void assertDeletion(Deletion deletion) {
        Map<Long, Media> before = media.findAll().stream()
                .collect(Collectors.toMap(Media::getId, row -> row));
        before.values().forEach(Media::getArtistNames);
        entityManager.clear();
        if (deletion.sub() == null) service.deleteTab(deletion.tab());
        else service.deleteSubsection(deletion.tab(), deletion.sub());
        entityManager.flush();
        entityManager.clear();

        Set<String> remainingTabs = tabs.findAll().stream().map(MediaNavTab::getTabKey).collect(Collectors.toSet());
        Set<MediaNavSubsectionId> remainingSubs = subsections.findAll().stream()
                .map(MediaNavSubsection::getId).collect(Collectors.toSet());
        if (deletion.sub() == null) assertThat(remainingTabs).doesNotContain(deletion.tab());
        else assertThat(remainingSubs).doesNotContain(new MediaNavSubsectionId(deletion.tab(), deletion.sub()));

        assertThat(media.findAll()).hasSize(before.size()).allSatisfy(row -> {
            var previous = before.get(row.getId());
            Destination destination = expectedDestination(deletion, previous);
            assertThat(row.getTab()).as("%s tab", row.getYoutubeId())
                    .isEqualTo(destination == null ? previous.getTab() : destination.tab());
            assertThat(row.getSubsection()).as("%s subsection", row.getYoutubeId())
                    .isEqualTo(destination == null ? previous.getSubsection() : destination.subsection());
            assertThat(row.getVersion()).isEqualTo(previous.getVersion() + (destination == null ? 0 : 1));
            assertThat(row).usingRecursiveComparison().ignoringFields("tab", "subsection", "version", "artists", "unitIds")
                    .isEqualTo(previous);
            assertThat(row.getArtists()).extracting(Artist::getArtistId)
                    .containsExactlyInAnyOrderElementsOf(previous.getArtists().stream().map(Artist::getArtistId).toList());
            if ("pool".equals(row.getTab())) assertThat(row.getSubsection()).isNull();
            else assertThat(remainingTabs).contains(row.getTab());
            if (row.getSubsection() != null && !row.getSubsection().isEmpty()) {
                for (String sub : row.getSubsection().split(",")) {
                    assertThat(remainingSubs).contains(new MediaNavSubsectionId(row.getTab(), sub));
                }
            }
        });
    }

    private static Destination expectedDestination(Deletion deletion, Media previous) {
        if (!previous.getTab().equals(deletion.tab())) return null;
        if (deletion.sub() == null) return deletion.target();
        if (previous.getSubsection() == null) return null;
        List<String> keys = Arrays.asList(previous.getSubsection().split(","));
        if (!keys.contains(deletion.sub())) return null;
        if (keys.size() == 1) return deletion.target();
        return new Destination(deletion.tab(), keys.stream().filter(key -> !key.equals(deletion.sub()))
                .collect(Collectors.joining(",")));
    }

    private Media saveVideo(String youtubeId, String tab, String subsection, String title, boolean admin) {
        return media.saveAndFlush(Media.builder()
                .youtubeId(youtubeId)
                .tab(tab)
                .subsection(subsection)
                .mediaTitle(title)
                .mediaDur("3:00")
                .adminClassified(admin)
                .build());
    }

    private void assertVideo(Long id, String tab, String subsection) {
        Media row = media.findById(id).orElseThrow();
        assertThat(row.getTab()).isEqualTo(tab);
        if (subsection == null) assertThat(row.getSubsection()).isNull();
        else assertThat(row.getSubsection()).isEqualTo(subsection);
    }
}
