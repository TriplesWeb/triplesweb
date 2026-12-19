package com.example.triplesweb.service;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.entity.MediaNavSubsection;
import com.example.triplesweb.entity.MediaNavSubsectionId;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.repository.MediaNavSubsectionRepository;
import com.example.triplesweb.repository.MediaNavTabRepository;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

@DataJpaTest(properties = {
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

    @BeforeEach
    void resetNavCache() {
        service.forgetCache();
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
    void deletingATabMovesOnlyThatTabsVideosToThePool() {
        Media auto = saveVideo("navdel1", "fancam", "solo", "Rising MV", false);
        Media admin = saveVideo("navdel2", "fancam", "group", "관리자 직캠", true);
        Media other = saveVideo("navdel3", "mv", null, "다른 탭 영상", false);

        service.deleteTab("fancam");
        media.flush();

        assertVideo(auto.getId(), MediaNavService.POOL, null);
        assertVideo(admin.getId(), MediaNavService.POOL, null);
        assertVideo(other.getId(), "mv", null);
    }

    @Test
    void deletingASubsectionClearsOnlyThatSubsection() {
        Media solo = saveVideo("navsub1", "fancam", "solo", "개인 직캠", false);
        Media adminSolo = saveVideo("navsub2", "fancam", "solo", "관리자 개인", true);
        Media both = saveVideo("navsub3", "fancam", "solo,group", "복수 속탭", false);
        Media group = saveVideo("navsub4", "fancam", "group", "단체 직캠", false);
        Media other = saveVideo("navsub5", "mv", null, "다른 탭", false);

        service.deleteSubsection("fancam", "solo");
        media.flush();

        assertVideo(solo.getId(), "fancam", "");
        assertVideo(adminSolo.getId(), "fancam", "");
        assertVideo(both.getId(), "fancam", "group");
        assertVideo(group.getId(), "fancam", "group");
        assertVideo(other.getId(), "mv", null);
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
