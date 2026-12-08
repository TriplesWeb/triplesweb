package com.example.triplesweb.repository;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.test.context.ActiveProfiles;

import java.util.LinkedHashSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest(properties = "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect")
@ActiveProfiles("test")
class MediaArtistClearTest {
    @Autowired MediaRepository media;
    @Autowired EntityManager em;

    @Test
    void clearingTheSameArtistSetDropsTheRemovedMember() {
        savedPair("clearpair");
        em.clear();

        Media row = media.findByYoutubeIdIgnoreCase("clearpair").orElseThrow();
        Artist kept = row.getArtists().stream().filter(artist -> "김채연".equals(artist.getName())).findFirst().orElseThrow();
        row.getArtists().clear();
        row.getArtists().add(kept);
        em.flush();
        em.clear();

        Media again = media.findByYoutubeIdIgnoreCase("clearpair").orElseThrow();
        assertThat(again.getArtistNames()).isEqualTo("김채연");
    }

    private void savedPair(String youtubeId) {
        Artist chaeyeon = artist("김채연", "KimChaeYeon");
        Artist kaede = artist("카에데", "Kaede");
        em.persist(chaeyeon);
        em.persist(kaede);
        Media row = Media.builder()
                .youtubeId(youtubeId)
                .tab("fancam")
                .mediaTitle("프로즌")
                .mediaDur("3:00")
                .build();
        row.setArtists(new LinkedHashSet<>(Set.of(chaeyeon, kaede)));
        em.persist(row);
        em.flush();
    }

    private static Artist artist(String name, String engName) {
        Artist artist = new Artist();
        artist.setName(name);
        artist.setEngName(engName);
        artist.setNationality("KR");
        artist.setBirthDate("2000-01-01");
        artist.setRevealDate("2022-01-01");
        artist.setDormEntryDate("2022-01-02");
        artist.setColor("#00f5d4");
        return artist;
    }
}
