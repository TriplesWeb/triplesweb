package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.Media;
import com.example.triplesweb.infra.YoutubeDataApiClient;
import com.example.triplesweb.media.LocalMediaCatalog;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaHashtags;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.MediaFancamChannelRepository;
import com.example.triplesweb.repository.MediaRepository;
import com.example.triplesweb.repository.MediaRemovalRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.List;
import java.util.Optional;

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
    @Autowired MediaRemovalRepository removals;
    @Autowired DataSource source;
    @Autowired PlatformTransactionManager transactions;

    @Test
    void removesOnlyVerifiedExistingExternalVideosAndRetriesMissingMetadata() {
        var title = video("title000001", "external", "TripleS 출연", "");
        title.setChannelId("channel");
        var tagged = video("tagged00001", "external", "채널 인터뷰", "");
        var unrelated = video("remove00001", "external", "다른 그룹", "");
        var unavailable = video("retry000001", "external", "설명 확인 전", "");
        var broadcast = video("music000001", "music", "방송 영상", "");
        broadcast.setChannelId("channel");
        var officialShort = video("official001", "shorts", "하이라이트", "");
        officialShort.setChannelId("official");
        var shortTagged = video("shorttag001", "shorts", "코토네 신곡 챌린지", "");
        var shortWrong = video("shortbad001", "shorts", "IVE 단독", "#tripleS");
        var shortNoGroup = video("shortno0001", "shorts", "그룹 미표기", "");
        var shortMissing = video("shortmiss01", "shorts", "확인 전", "");
        var shortSmall = video("shortsmall1", "shorts", "코토네 챌린지", "");
        var shortKorean = video("shortkor001", "shorts", "코토네 챌린지", "");
        var smallLong = video("longsmall01", "music", "트리플에스 무대", "");
        var unknownLong = video("longhid0001", "contents", "트리플에스 콘텐츠", "");
        media.saveAllAndFlush(List.of(title, tagged, unrelated, unavailable, broadcast, officialShort,
                shortTagged, shortWrong, shortNoGroup, shortMissing, shortSmall, shortKorean, smallLong, unknownLong));
        new ResourceDatabasePopulator(
                new ClassPathResource("db/migration/V202612091200__media_catalog_updates_and_external_review.sql"),
                new ClassPathResource("db/migration/V202612101000__media_tab_colors_and_shorts_review.sql")).execute(source);
        var laterManual = video("manual00001", "external", "나중 등록", "");
        laterManual.setAdminClassified(true);
        laterManual = media.saveAndFlush(laterManual);

        var jdbc = new JdbcTemplate(source);
        jdbc.update("DELETE FROM media_external_review WHERE target_tab = 'shorts'");
        new ResourceDatabasePopulator(new ClassPathResource(
                "db/migration/V202612101100__recheck_shorts_upload_rules.sql"),
                new ClassPathResource("db/migration/V202612111200__recheck_automatic_media_upload_audience.sql")).execute(source);
        assertThat(jdbc.queryForList("SELECT media_id FROM media_external_review", Long.class))
                .contains(smallLong.getId(), unknownLong.getId()).doesNotContain(laterManual.getId());
        var artists = mock(ArtistRepository.class);
        var kotone = new Artist();
        kotone.setName("코토네");
        kotone.setRealName("카미모토 코토네");
        when(artists.findAll()).thenReturn(List.of(kotone));
        var youtube = mock(YoutubeDataApiClient.class);
        when(youtube.fetchChannelAudiences(any())).thenReturn(java.util.Map.of(
                "channel", new YoutubeDataApiClient.ChannelAudience(15_000, ""),
                "UCqq-ovGE01ErlXakPihhKDA", new YoutubeDataApiClient.ChannelAudience(15_000, ""),
                "official", new YoutubeDataApiClient.ChannelAudience(20_000, ""),
                "small", new YoutubeDataApiClient.ChannelAudience(10_000, ""),
                "hidden", new YoutubeDataApiClient.ChannelAudience(100_000, "", false)));
        when(youtube.fetchChannelVideos(any())).thenReturn(
                List.of(api(tagged, "#카미모토코토네"), api(unrelated, "#코토네팬 #S1"),
                        api(broadcast, "#트리플에스 #tripleS"),
                        original(shortTagged, "UCqq-ovGE01ErlXakPihhKDA", "#트리플에스 #tripleS"),
                        api(shortWrong, "IVE Official", "#tripleS"), api(shortNoGroup, ""),
                        original(shortSmall, "small", "#tripleS"), original(shortKorean, "small", "#트리플에스"),
                        original(smallLong, "small", "tripleS official", "#트리플에스"), original(unknownLong, "hidden", "")),
                List.of(api(unavailable, ""), api(shortMissing, ""), original(unknownLong, "hidden", "")));
        var cache = new MediaCatalogCache();
        String initialRevision = cache.revision();
        var policy = new MediaShortsPolicy(youtube);
        ReflectionTestUtils.setField(policy, "officialChannelId", "official");
        var localCatalog = mock(LocalMediaCatalog.class);
        when(localCatalog.findOne(smallLong.getYoutubeId())).thenReturn(Optional.of(MediaDto.builder().build()));
        var fancam = mock(MediaFancamChannelRepository.class);
        when(fancam.findAll()).thenReturn(List.of());
        var review = new ExternalMediaReview(jdbc, media, artists, youtube, transactions, cache, policy, localCatalog, removals, fancam);
        String makeReviewDue = "UPDATE media_external_review SET retry_at = TIMESTAMP '2000-01-01 00:00:00'";

        jdbc.update(makeReviewDue);
        review.reviewBatch();
        assertThat(cache.revision()).isNotEqualTo(initialRevision);
        assertThat(media.findAllYoutubeIds()).containsExactlyInAnyOrder(
                title.getYoutubeId(), unavailable.getYoutubeId(),
                broadcast.getYoutubeId(), laterManual.getYoutubeId(), officialShort.getYoutubeId(),
                shortTagged.getYoutubeId(), shortMissing.getYoutubeId(), unknownLong.getYoutubeId());
        assertThat(jdbc.queryForList("SELECT media_id FROM media_external_review", Long.class))
                .containsExactlyInAnyOrder(title.getId(), unavailable.getId(), shortMissing.getId(), unknownLong.getId());
        assertThat(removals.findRemovedYoutubeIds()).containsExactly(smallLong.getYoutubeId());

        jdbc.update(makeReviewDue);
        review.reviewBatch();
        assertThat(media.findAllYoutubeIds()).doesNotContain(unavailable.getYoutubeId(), shortMissing.getYoutubeId());
        assertThat(jdbc.queryForList("SELECT media_id FROM media_external_review", Long.class))
                .containsExactlyInAnyOrder(title.getId(), unknownLong.getId());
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
        return api(row, "publisher", description);
    }

    private static YoutubeDataApiClient.ChannelVideo api(Media row, String channelTitle, String description) {
        return original(row, "channel", channelTitle, description);
    }

    private static YoutubeDataApiClient.ChannelVideo original(Media row, String channel, String description) {
        return original(row, channel, "게시 채널", description);
    }

    private static YoutubeDataApiClient.ChannelVideo original(Media row, String channel, String channelTitle, String description) {
        return new YoutubeDataApiClient.ChannelVideo(row.getYoutubeId(), row.getMediaTitle(), "2026-12-08",
                "3:00", "PT3M", 12L, "none", channel, channelTitle, description);
    }
}
