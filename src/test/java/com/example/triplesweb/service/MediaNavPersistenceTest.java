package com.example.triplesweb.service;

import com.example.triplesweb.entity.MediaNavSubsection;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.repository.MediaNavSubsectionRepository;
import com.example.triplesweb.repository.MediaNavTabRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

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
}
