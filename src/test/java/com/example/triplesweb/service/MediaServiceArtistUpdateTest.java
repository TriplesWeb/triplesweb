package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class MediaServiceArtistUpdateTest {
    private MediaRepository mediaRepository;
    private ArtistRepository artistRepository;
    private MediaService media;

    @BeforeEach
    void setUp() {
        mediaRepository = mock(MediaRepository.class);
        artistRepository = mock(ArtistRepository.class);
        media = new MediaService(mediaRepository, artistRepository, null, null, null, new MediaCatalogCache());
    }

    @Test
    void removingASavedMemberDropsOnlyThatMember() {
        Artist chaeyeon = artist(4L, "김채연");
        Artist kaede = artist(9L, "카에데");
        Set<Artist> cast = new LinkedHashSet<>();
        cast.add(chaeyeon);
        cast.add(kaede);
        Media row = new Media();
        row.setYoutubeId("aaaaaaaaaaa");
        row.setArtists(cast);
        when(mediaRepository.findByYoutubeIdIgnoreCase("aaaaaaaaaaa")).thenReturn(Optional.of(row));
        when(artistRepository.findByName("김채연")).thenReturn(Optional.of(chaeyeon));

        assertThat(media.updateDetails("aaaaaaaaaaa", "", "", "김채연", "fancam", null)).isTrue();

        assertThat(row.getArtists()).containsExactly(chaeyeon);
        assertThat(row.getArtists()).isSameAs(cast);
    }

    @Test
    void clearingEveryMemberRemovesTheSavedCast() {
        Artist chaeyeon = artist(4L, "김채연");
        Set<Artist> cast = new LinkedHashSet<>();
        cast.add(chaeyeon);
        Media row = new Media();
        row.setYoutubeId("aaaaaaaaaaa");
        row.setArtists(cast);
        when(mediaRepository.findByYoutubeIdIgnoreCase("aaaaaaaaaaa")).thenReturn(Optional.of(row));

        assertThat(media.updateDetails("aaaaaaaaaaa", "", "", "", "fancam", null)).isTrue();

        assertThat(row.getArtists()).isEmpty();
        assertThat(row.getArtists()).isSameAs(cast);
    }

    @Test
    void blankSubsectionIsStoredAsTheWholeTab() {
        Media row = new Media();
        row.setYoutubeId("aaaaaaaaaaa");
        row.setSubsection("hayeon");
        when(mediaRepository.findByYoutubeIdIgnoreCase("aaaaaaaaaaa")).thenReturn(Optional.of(row));

        assertThat(media.updateDetails("aaaaaaaaaaa", "", "", "", "external", "")).isTrue();
        assertThat(row.getSubsection()).isEmpty();

        assertThat(media.updateDetails("aaaaaaaaaaa", "", "", "", "external", null)).isTrue();
        assertThat(row.getSubsection()).isNull();
    }

    private static Artist artist(long id, String name) {
        Artist artist = new Artist();
        artist.setArtistId(id);
        artist.setName(name);
        return artist;
    }
}
