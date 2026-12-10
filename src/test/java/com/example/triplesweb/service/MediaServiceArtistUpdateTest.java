package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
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

    @Test
    void blocksAddingOrMovingToShortsWhenTheOriginalFailsThePolicy() {
        String youtubeId = "aaaaaaaaaaa";
        Media existing = Media.builder().youtubeId(youtubeId).tab("external").description("기존 설명").build();
        when(mediaRepository.findByYoutubeIdIgnoreCase(youtubeId)).thenReturn(Optional.of(existing));
        YoutubeDataApiClient youtube = mock(YoutubeDataApiClient.class);
        when(youtube.fetchChannelVideos(List.of(youtubeId))).thenReturn(List.of(new YoutubeDataApiClient.ChannelVideo(
                youtubeId, "티아라 지연", "2026-12-09", "0:30", "PT30S", 50L, "none", "external", "채널", "#트리플에스")));
        ReflectionTestUtils.setField(media, "shortsPolicy", new MediaShortsPolicy(youtube));
        MediaDto editedForm = MediaDto.builder().youtubeId(youtubeId).title("트리플에스 지연").build();

        assertThatThrownBy(() -> media.addMedia("shorts", editedForm, false))
                .isInstanceOf(MediaShortsPolicy.Rejected.class);
        assertThatThrownBy(() -> media.updateDetails(youtubeId, "수정 설명", null, null, "shorts", null))
                .isInstanceOf(MediaShortsPolicy.Rejected.class);
        assertThat(existing.getTab()).isEqualTo("external");
        assertThat(existing.getDescription()).isEqualTo("기존 설명");
        verify(mediaRepository, never()).save(existing);
    }

    private static Artist artist(long id, String name) {
        Artist artist = new Artist();
        artist.setArtistId(id);
        artist.setName(name);
        return artist;
    }
}
