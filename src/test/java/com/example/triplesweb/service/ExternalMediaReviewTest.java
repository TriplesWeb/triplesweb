package com.example.triplesweb.service;

import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaHashtags;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@DataJpaTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:external_review;MODE=MySQL;DATABASE_TO_LOWER=TRUE",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class ExternalMediaReviewTest {
    @Autowired MediaRepository media;
    @Autowired DataSource source;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void removesOnlyVerifiedExistingExternalVideosAndRetriesMissingMetadata() {
        var title = video("title000001", "external", "TripleS 출연", "");
        var tagged = video("tagged00001", "external", "채널 인터뷰", "");
        var unrelated = video("remove00001", "external", "다른 그룹", "");
        var unavailable = video("retry000001", "external", "설명 확인 전", "");
        var broadcast = video("music000001", "music", "방송 영상", "");
        media.saveAllAndFlush(List.of(title, tagged, unrelated, unavailable, broadcast));
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/V202612091200__media_catalog_updates_and_external_review.sql")).execute(source);
        var laterManual = media.saveAndFlush(video("manual00001", "external", "나중 등록", ""));

        var jdbc = new JdbcTemplate(source);
        var artists = mock(ArtistRepository.class);
        var kotone = new Artist();
        kotone.setName("코토네");
        kotone.setRealName("카미모토 코토네");
        when(artists.findAll()).thenReturn(List.of(kotone));
        var youtube = mock(YoutubeDataApiClient.class);
        when(youtube.fetchChannelVideos(any())).thenReturn(
                List.of(api(tagged, "#카미모토코토네"), api(unrelated, "#코토네팬 #S1")),
                List.of(api(unavailable, "")));
        var cache = new MediaCatalogCache();
        String initialRevision = cache.revision();
        var review = new ExternalMediaReview(jdbc, media, artists, youtube, transactions, cache);

        review.reviewBatch();
        assertThat(cache.revision()).isNotEqualTo(initialRevision);
        assertThat(media.findAllYoutubeIds()).containsExactlyInAnyOrder(
                title.getYoutubeId(), tagged.getYoutubeId(), unavailable.getYoutubeId(),
                broadcast.getYoutubeId(), laterManual.getYoutubeId());
        assertThat(jdbc.queryForList("SELECT media_id FROM media_external_review", Long.class))
                .containsExactly(unavailable.getId());

        jdbc.update("UPDATE media_external_review SET retry_at = CURRENT_TIMESTAMP");
        review.reviewBatch();
        assertThat(media.findAllYoutubeIds()).doesNotContain(unavailable.getYoutubeId());
        assertThat(jdbc.queryForList("SELECT media_id FROM media_external_review", Long.class)).isEmpty();
    }

    @Test
    void acceptsExactNamesInDescriptionAndGroupNameInTitle() {
        var tags = MediaHashtags.externalMemberTags(List.of());
        assertThat(MediaHashtags.qualifiesExternal("컴백 tRiPlEs", null, tags)).isTrue();
        assertThat(MediaHashtags.qualifiesExternal("tripleSAAA 무대", null, tags)).isTrue();
        assertThat(MediaHashtags.qualifiesExternal("", "#TripleS #S1", tags)).isTrue();
        assertThat(MediaHashtags.qualifiesExternal("", "#Yooyeon #린", tags)).isTrue();
        assertThat(MediaHashtags.qualifiesExternal("", "#트리플에스", tags)).isTrue();
        assertThat(MediaHashtags.qualifiesExternal("김유연 브이로그", "그룹 tripleS #김유연팬 #s1", tags)).isFalse();
    }

    private static Media video(String id, String tab, String title, String description) {
        return Media.builder().youtubeId(id).tab(tab).mediaTitle(title).mediaDur("3:00").description(description).build();
    }

    private static YoutubeDataApiClient.ChannelVideo api(Media row, String description) {
        return new YoutubeDataApiClient.ChannelVideo(row.getYoutubeId(), row.getMediaTitle(), "2026-12-08",
                "3:00", "PT3M", 12L, "none", "channel", "publisher", description);
    }
}
