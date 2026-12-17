package com.example.triplesweb.service;

import com.example.triplesweb.entity.Archive;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.entity.SavedMeta;
import com.example.triplesweb.repository.ArchiveRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

@DataJpaTest(properties = {
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.datasource.url=jdbc:h2:mem:archive_links;MODE=MySQL;DB_CLOSE_DELAY=-1"
})
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
@ActiveProfiles("test")
@Sql(scripts = "/db/migration/V202612171000__archive_media_link.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class ArchiveLinkRepositoryTest {
    @Autowired ArchiveRepository archives;
    @Autowired JdbcTemplate jdbc;
    @Autowired EntityManager entities;

    @Test
    void linksOnlyMatchingPostsAndCountsBothDirectionsWithoutDuplicates() {
        var links = new ArchiveLinkService(archives, new ObjectMapper());
        Archive photo = save(MediaType.IMAGE, "https://www.twitter.com/member/status/00123?s=20\nhttps://x.com/member/status/555");
        Archive video = save(MediaType.VIDEO, "설명 https://x.com/i/web/status/123#video\nhttps://x.com/member/status/777");
        Archive unrelated = save(MediaType.VIDEO, "https://x.com/member/status/555");
        photo.setImagesJson("[\"/uploads/one.jpg\",\"/uploads/two.jpg\"]");
        archives.saveAndFlush(photo);

        assertThat(links.options(photo.getId()).cards()).containsExactly(
                new ArchiveLinkService.Candidate(unrelated.getId(), unrelated.getDescription(), "555", false, false, false),
                new ArchiveLinkService.Candidate(video.getId(), video.getDescription(), "123", false, true, false));
        assertThat(links.related(photo.getId())).isEmpty();
        assertThatThrownBy(() -> links.link(photo.getId(), unrelated.getId(), true))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> links.link(photo.getId(), photo.getId(), true))
                .isInstanceOf(ResponseStatusException.class);

        links.link(photo.getId(), video.getId(), false);
        links.link(video.getId(), photo.getId(), false);
        assertThat(jdbc.queryForList("SELECT x_post_id FROM archive_media_link", String.class)).containsExactly("123");
        assertThat(links.mediaCounts(List.of(photo.getId(), video.getId())))
                .isEqualTo(Map.of(photo.getId(), 1, video.getId(), 2));
        assertThat(links.related(video.getId())).extracting(Archive::getId).containsExactly(photo.getId());
        assertThat(links.related(photo.getId())).extracting(Archive::getId).containsExactly(video.getId());

        links.unlink(video.getId(), photo.getId());
        assertThat(links.related(photo.getId())).isEmpty();
        assertThatThrownBy(() -> jdbc.update("INSERT INTO archive_media_link VALUES (?, ?, '123')",
                video.getId(), photo.getId())).isInstanceOf(DataIntegrityViolationException.class);
        links.link(photo.getId(), video.getId(), false);
        archives.delete(video);
        archives.flush();
        assertThat(links.related(photo.getId())).isEmpty();
    }

    @Test
    void editingEitherDescriptionDropsLinksOnlyWhenTheParentChanges() throws Exception {
        var mapper = new ObjectMapper();
        var links = new ArchiveLinkService(archives, mapper);
        var service = new ArchiveService(archives, mock(FileStorageService.class), mapper, entities);
        String post = "https://x.com/member/status/123";
        Archive photo = save(MediaType.IMAGE, post);
        Archive video = save(MediaType.VIDEO, post);
        long photoId = photo.getId();
        long videoId = video.getId();
        links.link(photoId, videoId, false);

        service.update(videoId, null, List.of(), null, null, false, null, null,
                "수정한 설명 https://twitter.com/member/status/00123?s=20");
        assertThat(links.mediaCounts(List.of(photoId, videoId))).isEqualTo(Map.of(photoId, 1, videoId, 1));

        service.update(photoId, null, List.of(), null, null, false, null, null,
                "https://x.com/member/status/999");
        assertThat(links.mediaCounts(List.of(photoId, videoId))).isEmpty();
        assertThat(links.related(photoId)).isEmpty();
        assertThat(links.related(videoId)).isEmpty();

        service.update(photoId, null, List.of(), null, null, false, null, null, post);
        assertThat(links.related(photoId)).isEmpty();
        links.link(photoId, videoId, false);
        service.update(videoId, null, List.of(), null, null, false, null, null, "");
        assertThat(links.mediaCounts(List.of(photoId, videoId))).isEmpty();
        assertThat(links.related(photoId)).isEmpty();
        assertThat(links.related(videoId)).isEmpty();
    }

    @Test
    void missingParentRequiresConfirmationAndMatchingDateAndMemberSet() {
        var links = new ArchiveLinkService(archives, new ObjectMapper());
        String post = "https://x.com/member/status/123";
        Archive photo = save(MediaType.IMAGE, "");
        Archive video = save(MediaType.VIDEO, post);
        Archive anotherDate = save(MediaType.VIDEO, post);
        Archive anotherMember = save(MediaType.VIDEO, post);
        photo.setArtistNames("윤서연, 김유연");
        video.setArtistNames("김유연, 윤서연, 김유연");
        anotherDate.setRegisteredOn(anotherDate.getRegisteredOn().plusDays(1));
        anotherDate.setArtistNames(video.getArtistNames());
        archives.flush();
        long photoId = photo.getId();
        long videoId = video.getId();

        assertThat(links.options(photoId).cards()).containsExactly(
                new ArchiveLinkService.Candidate(videoId, post, "123", false, true, true));
        assertThatThrownBy(() -> links.link(photoId, videoId, false)).hasMessageContaining("명시적으로");
        assertThatThrownBy(() -> links.link(photoId, anotherDate.getId(), true)).hasMessageContaining("날짜");
        assertThatThrownBy(() -> links.link(photoId, anotherMember.getId(), true)).hasMessageContaining("출연 멤버");

        photo.setDescription(post);
        archives.flush();
        assertThatThrownBy(() -> links.link(photoId, anotherDate.getId(), true)).hasMessageContaining("날짜");
        assertThatThrownBy(() -> links.link(photoId, anotherMember.getId(), true)).hasMessageContaining("출연 멤버");

        photo.setDescription("");
        archives.flush();
        links.link(videoId, photoId, true);
        assertThat(jdbc.queryForList("SELECT x_post_id FROM archive_media_link", String.class)).containsExactly("");
        assertThat(links.mediaCounts(List.of(photoId, videoId))).isEqualTo(Map.of(photoId, 1, videoId, 1));
    }

    @Test
    void confirmedLinksSurviveParentEditsUntilTheEvidenceConflicts() throws Exception {
        var mapper = new ObjectMapper();
        var links = new ArchiveLinkService(archives, mapper);
        var service = new ArchiveService(archives, mock(FileStorageService.class), mapper, entities);
        Archive photo = save(MediaType.IMAGE, null);
        Archive video = save(MediaType.VIDEO, null);
        long photoId = photo.getId();
        long videoId = video.getId();
        links.link(photoId, videoId, true);

        service.update(videoId, null, List.of(), null, null, false, null, null, "https://x.com/member/status/123");
        service.update(videoId, null, List.of(), null, null, false, null, null, "https://x.com/member/status/234");
        service.update(photoId, null, List.of(), null, null, false, null, null, "https://x.com/member/status/234");
        links.link(photoId, videoId, false);
        assertThat(jdbc.queryForList("SELECT x_post_id FROM archive_media_link", String.class)).containsExactly("");
        assertThat(links.mediaCounts(List.of(photoId, videoId))).isEqualTo(Map.of(photoId, 1, videoId, 1));

        service.update(photoId, null, List.of(), null, null, false, null, null, "https://x.com/member/status/345");
        assertThat(links.mediaCounts(List.of(photoId, videoId))).isEmpty();
        assertThat(links.related(photoId)).isEmpty();
        assertThat(links.related(videoId)).isEmpty();

        service.update(photoId, null, List.of(), null, null, false, null, null, "");
        links.link(photoId, videoId, true);
        service.update(photoId, null, List.of(), "다른 멤버", null, false, null, null, "");
        assertThat(links.mediaCounts(List.of(photoId, videoId))).isEmpty();

        service.update(photoId, null, List.of(), "윤서연", null, false, null, null, "");
        links.link(photoId, videoId, true);
        service.update(videoId, null, List.of(), null, null, false,
                video.getRegisteredOn().plusDays(1), null, null);
        assertThat(links.mediaCounts(List.of(photoId, videoId))).isEmpty();
    }

    private Archive save(MediaType type, String description) {
        var file = new SavedMeta("media", "media", "/uploads/media", 1L, "application/octet-stream", type);
        var archive = new Archive(description, file);
        archive.setArtistNames("윤서연");
        archive.setRegisteredOn(LocalDate.of(2026, 12, 17));
        return archives.saveAndFlush(archive);
    }
}
