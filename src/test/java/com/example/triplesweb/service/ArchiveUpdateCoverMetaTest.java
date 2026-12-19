package com.example.triplesweb.service;

import com.example.triplesweb.entity.Archive;
import com.example.triplesweb.entity.MediaType;
import com.example.triplesweb.entity.SavedMeta;
import com.example.triplesweb.repository.ArchiveRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.mock.web.MockMultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ArchiveUpdateCoverMetaTest {

    @Mock ArchiveRepository archiveRepository;
    @Mock FileStorageService fileStorageService;
    @Mock EntityManager entityManager;
    ObjectMapper objectMapper = new ObjectMapper();
    ArchiveService archiveService;

    @BeforeEach
    void setUp() {
        archiveService = new ArchiveService(archiveRepository, fileStorageService, objectMapper, entityManager);
    }

    @Test
    void updateKeepsFileTypeWhenRemovingSecondaryImage() throws Exception {
        Archive existing = imagePost(
                "/uploads/images/a.jpg",
                "[\"/uploads/images/a.jpg\",\"/uploads/images/b.jpg\"]");
        when(archiveRepository.findByIdForUpdate(179L)).thenReturn(Optional.of(existing));
        when(archiveRepository.save(any(Archive.class))).thenAnswer(invocation -> invocation.getArgument(0));

        archiveService.update(
                179L,
                "",
                List.of(),
                "윤서연",
                null,
                false,
                LocalDate.of(2023, 4, 24),
                "MAGAZINE",
                "Vanity Teen",
                "[\"/uploads/images/a.jpg\"]",
                null);

        ArgumentCaptor<Archive> saved = ArgumentCaptor.forClass(Archive.class);
        verify(archiveRepository).save(saved.capture());
        SavedMeta file = saved.getValue().getFile();
        assertThat(file.getUrl()).isEqualTo("/uploads/images/a.jpg");
        assertThat(file.getFileType()).isEqualTo("image/jpeg");
        assertThat(file.getOriginalName()).isEqualTo("cover.jpg");
        assertThat(file.getSavedName()).isEqualTo("images/a.jpg");
    }

    @Test
    void updateChangesCoverWithoutReorderingImages() throws Exception {
        Archive existing = imagePost(
                "/uploads/images/a.jpg",
                "[\"/uploads/images/a.jpg\",\"/uploads/images/b.png\"]");
        when(archiveRepository.findByIdForUpdate(180L)).thenReturn(Optional.of(existing));
        when(archiveRepository.save(any(Archive.class))).thenAnswer(invocation -> invocation.getArgument(0));

        archiveService.update(
                180L,
                "",
                List.of(),
                "윤서연",
                null,
                false,
                LocalDate.of(2023, 4, 24),
                "MAGAZINE",
                "Vanity Teen",
                existing.getImagesJson(),
                existing.getImagesJson(),
                1);

        ArgumentCaptor<Archive> saved = ArgumentCaptor.forClass(Archive.class);
        verify(archiveRepository).save(saved.capture());
        SavedMeta file = saved.getValue().getFile();
        assertThat(saved.getValue().getImagesJson()).isEqualTo("[\"/uploads/images/a.jpg\",\"/uploads/images/b.png\"]");
        assertThat(file.getUrl()).isEqualTo("/uploads/images/b.png");
        assertThat(file.getFileType()).isEqualTo("image/png");
        assertThat(file.getSavedName()).isEqualTo("images/b.png");
        assertThat(file.getOriginalName()).isEqualTo("b.png");
        assertThat(file.getMediaType()).isEqualTo(MediaType.IMAGE);
    }

    @Test
    void updateClearsPhotoDescription() throws Exception {
        Archive existing = imagePost("/uploads/images/a.jpg", "[\"/uploads/images/a.jpg\"]");
        existing.setDescription("기존 설명");
        when(archiveRepository.findByIdForUpdate(179L)).thenReturn(Optional.of(existing));
        when(archiveRepository.save(any(Archive.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Archive updated = archiveService.update(179L, "", List.of(), "윤서연", null, false,
                LocalDate.of(2023, 4, 24), "MAGAZINE", "", existing.getImagesJson(), null);

        assertThat(updated.getDescription()).isNull();
    }

    @Test
    void linkAddedDuringLockPlanningStopsTheEditBeforeFileChanges() {
        Archive existing = imagePost("/uploads/images/a.jpg", "[\"/uploads/images/a.jpg\"]");
        var newLink = mock(ArchiveRepository.MediaLink.class);
        when(newLink.getTargetId()).thenReturn(100L);
        when(archiveRepository.findMediaLinks(List.of(179L))).thenReturn(List.of(), List.of(newLink));
        when(archiveRepository.findByIdForUpdate(179L)).thenReturn(Optional.of(existing));
        var replacement = new MockMultipartFile("file", "replacement.jpg", "image/jpeg", new byte[]{1});

        assertThatThrownBy(() -> archiveService.update(179L, "", List.of(replacement), "윤서연", null, false,
                LocalDate.of(2023, 4, 24), "MAGAZINE", "수정한 설명"))
                .isInstanceOf(OptimisticLockingFailureException.class);

        verify(archiveRepository, never()).findByIdForUpdate(100L);
        verify(archiveRepository, never()).save(any(Archive.class));
        verifyNoInteractions(fileStorageService);
    }

    private static Archive imagePost(String coverUrl, String imagesJson) {
        Archive archive = new Archive();
        archive.setId(179L);
        archive.setArtistNames("윤서연");
        archive.setImagesJson(imagesJson);
        archive.setFile(SavedMeta.builder()
                .url(coverUrl)
                .originalName("cover.jpg")
                .savedName(coverUrl.startsWith("/uploads/") ? coverUrl.substring("/uploads/".length()) : coverUrl)
                .size(12L)
                .fileType("image/jpeg")
                .mediaType(MediaType.IMAGE)
                .build());
        return archive;
    }
}
