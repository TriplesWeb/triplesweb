package com.example.triplesweb.repository;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import com.example.triplesweb.util.MediaOrdering;

import java.time.LocalDate;
import java.util.LinkedHashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@ActiveProfiles("test")
class MediaCatalogQueryTest {
    @Autowired MediaRepository media;
    @Autowired EntityManager em;

    @Test
    void catalogRowsOmitStoredDescriptionsAndStillFindAdminText() {
        Artist artist = new Artist();
        artist.setName("코토네");
        artist.setEngName("Kotone");
        artist.setNationality("KR");
        artist.setBirthDate("2000-01-01");
        artist.setBirthPlace("Seoul");
        artist.setRevealDate("2022-01-01");
        artist.setDormEntryDate("2022-01-02");
        artist.setColor("#ffde00");
        em.persist(artist);

        Media video = Media.builder()
                .youtubeId("abcdefghijk")
                .tab("contents")
                .mediaTitle("코토네 영상")
                .mediaDur("3:11")
                .viewCount(10L)
                .description("유튜브에서 받은 긴 설명")
                .publishedOn(LocalDate.of(2024, 5, 6))
                .channelId("channel")
                .subsection("live")
                .build();
        video.setArtists(new LinkedHashSet<>(List.of(artist)));
        Media admin = Media.builder()
                .youtubeId("lmnopqrstuv")
                .tab("mv")
                .mediaTitle("관리자 설명")
                .mediaDur("4:00")
                .description("\u200b관리자만 보이는 설명")
                .build();
        em.persist(video);
        em.persist(admin);
        em.flush();
        em.clear();

        List<Object[]> rows = media.findCatalogRows();
        assertThat(rows).hasSize(2);
        assertThat(rows).allSatisfy(row -> assertThat(row).hasSize(16));
        assertThat(rows).extracting(row -> row[1]).containsExactlyInAnyOrder("abcdefghijk", "lmnopqrstuv");
        assertThat(rows).filteredOn(row -> "abcdefghijk".equals(row[1]))
                .singleElement()
                .satisfies(row -> {
                    assertThat(row[9]).isEqualTo("코토네");
                    assertThat(row[6]).isInstanceOf(LocalDate.class);
                    assertThat(MediaOrdering.localDate(row[6]))
                            .as("published type %s", row[6].getClass().getName())
                            .isEqualTo(LocalDate.of(2024, 5, 6));
                    assertThat(row[7]).isEqualTo("channel");
                    assertThat(row[8]).isEqualTo("live");
                    assertThat(row[14]).isNull();
                    assertThat(row[15]).isNull();
                });
        assertThat(rows).filteredOn(row -> "lmnopqrstuv".equals(row[1]))
                .singleElement()
                .satisfies(row -> {
                    assertThat(row[6]).isNull();
                    assertThat(row[7]).isNull();
                    assertThat(row[8]).isNull();
                });

        List<Object[]> adminRows = media.findAdminDescriptions("\u200b");
        assertThat(adminRows).singleElement().satisfies(row -> {
            assertThat(row[0]).isEqualTo("lmnopqrstuv");
            assertThat(row[1].toString()).contains("관리자만 보이는 설명").doesNotContain("유튜브에서");
        });
    }
}
