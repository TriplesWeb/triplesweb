package com.example.triplesweb.service;

import com.example.triplesweb.dto.AlbumAdminDto;
import com.example.triplesweb.dto.AlbumSectionDto;
import com.example.triplesweb.entity.Album;
import com.example.triplesweb.entity.AlbumSection;
import com.example.triplesweb.entity.AlbumType;
import com.example.triplesweb.entity.Artist;
import com.example.triplesweb.entity.SavedMeta;
import com.example.triplesweb.entity.Track;
import com.example.triplesweb.entity.Unit;
import com.example.triplesweb.repository.AlbumRepository;
import com.example.triplesweb.repository.AlbumSectionRepository;
import com.example.triplesweb.repository.ArtistRepository;
import com.example.triplesweb.repository.UnitRepository;
import com.example.triplesweb.util.YoutubeIdExtractor;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class AlbumAdminService {

    private static final int MAX_LYRICS_LENGTH = 20_000;

    private final AlbumRepository albumRepository;
    private final AlbumSectionRepository albumSectionRepository;
    private final UnitRepository unitRepository;
    private final ArtistRepository artistRepository;
    private final FileStorageService fileStorageService;
    private final ObjectMapper objectMapper;
    private final AlbumService albumService;
    private final org.springframework.beans.factory.ObjectProvider<UnitService> unitService;

    private void invalidateAlbumCaches() {
        albumService.invalidateListCacheAfterCommit();
        UnitService units = unitService.getIfAvailable();
        if (units != null) units.invalidateCacheAfterCommit();
    }

    @Transactional(readOnly = true)
    public AlbumAdminDto get(long albumId) {
        Album album = albumRepository.findById(albumId)
                .orElseThrow(() -> new IllegalArgumentException("해당 앨범이 존재하지 않습니다. id=" + albumId));
        if (album.getTracks() != null) album.getTracks().size();
        if (album.getUnit() != null) album.getUnit().getUnitName();
        if (album.getSection() != null) album.getSection().getName();
        if (album.getArtists() != null) album.getArtists().size();
        return toDto(album);
    }

    @Transactional(readOnly = true)
    public List<AlbumAdminDto.UnitOption> listUnitOptions() {
        return unitRepository.findAll().stream()
                .sorted((a, b) -> Long.compare(
                        a.getUnitId() != null ? a.getUnitId() : 0L,
                        b.getUnitId() != null ? b.getUnitId() : 0L))
                .map(u -> AlbumAdminDto.UnitOption.builder()
                        .unitId(u.getUnitId())
                        .unitName(u.getUnitName())
                        .build())
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<AlbumAdminDto.ArtistOption> listArtistOptions() {
        return artistRepository.findAll(Sort.by(Sort.Direction.ASC, "artistId")).stream()
                .map(a -> AlbumAdminDto.ArtistOption.builder()
                        .artistId(a.getArtistId())
                        .name(a.getName())
                        .build())
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public List<AlbumSectionDto> listSections() {
        return albumSectionRepository.findAllByOrderBySortOrderAscSectionIdAsc().stream()
                .map(this::toSectionDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public AlbumSectionDto createSection(String name) {
        String trimmed = requireText(name, "구분명은 필수입니다.");
        albumSectionRepository.findByNameIgnoreCase(trimmed).ifPresent(other -> {
            throw new IllegalArgumentException("이미 사용 중인 구분명입니다: " + trimmed);
        });
        int nextOrder = albumSectionRepository.findAll().stream()
                .mapToInt(AlbumSection::getSortOrder)
                .max()
                .orElse(-1) + 1;
        AlbumSection section = new AlbumSection(null, trimmed, nextOrder);
        AlbumSectionDto dto = toSectionDto(albumSectionRepository.save(section));
        albumService.invalidateListCache();
        return dto;
    }

    @Transactional
    public AlbumSectionDto updateSection(long sectionId, String name, Integer sortOrder) {
        AlbumSection section = albumSectionRepository.findById(sectionId)
                .orElseThrow(() -> new IllegalArgumentException("해당 구분이 존재하지 않습니다. id=" + sectionId));
        if (StringUtils.hasText(name)) {
            String trimmed = name.trim();
            albumSectionRepository.findByNameIgnoreCase(trimmed).ifPresent(other -> {
                if (!Objects.equals(other.getSectionId(), sectionId)) {
                    throw new IllegalArgumentException("이미 사용 중인 구분명입니다: " + trimmed);
                }
            });
            section.setName(trimmed);
        }
        if (sortOrder != null) {
            section.setSortOrder(sortOrder);
        }
        AlbumSectionDto dto = toSectionDto(albumSectionRepository.save(section));
        albumService.invalidateListCache();
        return dto;
    }

    @Transactional
    public void deleteSection(long sectionId) {
        AlbumSection section = albumSectionRepository.findById(sectionId)
                .orElseThrow(() -> new IllegalArgumentException("해당 구분이 존재하지 않습니다. id=" + sectionId));
        for (Album album : albumRepository.findAll()) {
            if (album.getSection() != null && Objects.equals(album.getSection().getSectionId(), sectionId)) {
                album.setSection(null);
            }
        }
        albumSectionRepository.delete(section);
        albumService.invalidateListCache();
    }

    @Transactional
    public List<AlbumSectionDto> moveSection(long sectionId, int direction) {
        List<AlbumSection> sections = new ArrayList<>(
                albumSectionRepository.findAllByOrderBySortOrderAscSectionIdAsc());
        int index = -1;
        for (int i = 0; i < sections.size(); i++) {
            if (Objects.equals(sections.get(i).getSectionId(), sectionId)) {
                index = i;
                break;
            }
        }
        if (index < 0) {
            throw new IllegalArgumentException("해당 구분이 존재하지 않습니다. id=" + sectionId);
        }
        int swapWith = index + (direction < 0 ? -1 : 1);
        if (swapWith < 0 || swapWith >= sections.size()) {
            return sections.stream().map(this::toSectionDto).collect(Collectors.toList());
        }
        AlbumSection a = sections.get(index);
        AlbumSection b = sections.get(swapWith);
        int tmp = a.getSortOrder();
        a.setSortOrder(b.getSortOrder());
        b.setSortOrder(tmp);
        // keep stable if equal orders
        if (a.getSortOrder() == b.getSortOrder()) {
            a.setSortOrder(swapWith);
            b.setSortOrder(index);
        }
        albumSectionRepository.save(a);
        albumSectionRepository.save(b);
        List<AlbumSectionDto> result = albumSectionRepository.findAllByOrderBySortOrderAscSectionIdAsc().stream()
                .map(this::toSectionDto)
                .collect(Collectors.toList());
        albumService.invalidateListCache();
        return result;
    }

    @Transactional
    public AlbumAdminDto create(
            String albumName,
            String releaseDate,
            String albumInfo,
            String albumType,
            String albumFormat,
            String musicVideoYoutubeId,
            Long unitId,
            Long sectionId,
            List<Long> artistIds,
            String tracksJson,
            MultipartFile image,
            String imageUrl
    ) {
        Album album = new Album();
        applyFields(album, null, albumName, releaseDate, albumInfo, albumType, albumFormat, musicVideoYoutubeId,
                unitId, sectionId, artistIds, tracksJson, image, imageUrl, false);
        AlbumAdminDto dto = toDto(albumRepository.save(album));
        invalidateAlbumCaches();
        return dto;
    }

    @Transactional
    public AlbumAdminDto update(
            long albumId,
            String albumName,
            String releaseDate,
            String albumInfo,
            String albumType,
            String albumFormat,
            String musicVideoYoutubeId,
            Long unitId,
            Long sectionId,
            List<Long> artistIds,
            String tracksJson,
            MultipartFile image,
            String imageUrl,
            boolean clearImage
    ) {
        Album album = albumRepository.findById(albumId)
                .orElseThrow(() -> new IllegalArgumentException("해당 앨범이 존재하지 않습니다. id=" + albumId));
        applyFields(album, albumId, albumName, releaseDate, albumInfo, albumType, albumFormat, musicVideoYoutubeId,
                unitId, sectionId, artistIds, tracksJson, image, imageUrl, clearImage);
        AlbumAdminDto dto = toDto(albumRepository.save(album));
        invalidateAlbumCaches();
        return dto;
    }

    @Transactional
    public void delete(long albumId) {
        Album album = albumRepository.findById(albumId)
                .orElseThrow(() -> new IllegalArgumentException("해당 앨범이 존재하지 않습니다. id=" + albumId));
        deleteManagedImage(album.getAlbumImage());
        albumRepository.delete(album);
        invalidateAlbumCaches();
    }

    private void applyFields(
            Album album,
            Long albumId,
            String albumName,
            String releaseDate,
            String albumInfo,
            String albumType,
            String albumFormat,
            String musicVideoYoutubeId,
            Long unitId,
            Long sectionId,
            List<Long> artistIds,
            String tracksJson,
            MultipartFile image,
            String imageUrl,
            boolean clearImage
    ) {
        String name = requireText(albumName, "앨범명은 필수입니다.");
        String date = requireText(releaseDate, "발매일은 필수입니다.");
        String info = albumInfo != null ? albumInfo.trim() : "";

        albumRepository.findByAlbumName(name).ifPresent(other -> {
            if (!Objects.equals(other.getAlbumId(), albumId)) {
                throw new IllegalArgumentException("이미 사용 중인 앨범명입니다: " + name);
            }
        });

        AlbumType parsedType = parseAlbumType(albumType);
        boolean hasUnit = unitId != null && unitId > 0;
        boolean hasArtists = artistIds != null && artistIds.stream()
                .anyMatch(id -> id != null && id > 0);
        if (hasUnit && hasArtists) {
            throw new IllegalArgumentException("참여 유닛과 참여 멤버는 동시에 선택할 수 없습니다.");
        }
        // 멤버 지정 앨범은 유형을 기타로 저장. (유닛 select의 「완전체」와는 별개)
        if (hasArtists) {
            parsedType = AlbumType.OTHER;
        }
        album.setAlbumName(name);
        album.setReleaseDate(date);
        album.setAlbumInfo(info);
        album.setAlbumType(parsedType);
        album.setAlbumFormat(normalizeAlbumFormat(albumFormat));
        album.setMusicVideoYoutubeId(normalizeYoutubeVideoId(musicVideoYoutubeId));

        // 멤버 선택 시 유닛은 반드시 비움. 유닛 select의 「완전체」와는 별개 상태.
        if (hasArtists) {
            album.setUnit(null);
        } else if (hasUnit) {
            Unit unit = unitRepository.findById(unitId)
                    .orElseThrow(() -> new IllegalArgumentException("유닛이 없습니다. id=" + unitId));
            album.setUnit(unit);
        } else {
            album.setUnit(null);
        }

        if (sectionId != null && sectionId > 0) {
            AlbumSection section = albumSectionRepository.findById(sectionId)
                    .orElseThrow(() -> new IllegalArgumentException("구분이 없습니다. id=" + sectionId));
            album.setSection(section);
        } else {
            album.setSection(null);
        }

        syncArtists(album, hasArtists ? artistIds : List.of());
        replaceTracks(album, parseTracks(tracksJson));

        if (image != null && !image.isEmpty()) {
            try {
                String previous = album.getAlbumImage();
                SavedMeta meta = fileStorageService.saveWithMeta(image, "album");
                album.setAlbumImage(meta.getUrl());
                deleteManagedImage(previous);
            } catch (IOException e) {
                throw new IllegalStateException("앨범 이미지 저장에 실패했습니다.", e);
            }
        } else if (clearImage) {
            deleteManagedImage(album.getAlbumImage());
            album.setAlbumImage(null);
        } else if (StringUtils.hasText(imageUrl)) {
            String url = normalizeExternalImageUrl(imageUrl);
            String previous = album.getAlbumImage();
            album.setAlbumImage(url);
            if (!Objects.equals(previous, url)) {
                deleteManagedImage(previous);
            }
        }
    }

    private void syncArtists(Album album, List<Long> artistIds) {
        Set<Long> wanted = new LinkedHashSet<>();
        if (artistIds != null) {
            for (Long id : artistIds) {
                if (id != null && id > 0) wanted.add(id);
            }
        }
        if (album.getArtists() == null) {
            album.setArtists(new LinkedHashSet<>());
        } else {
            album.getArtists().clear();
        }
        for (Long artistId : wanted) {
            Artist artist = artistRepository.findById(artistId)
                    .orElseThrow(() -> new IllegalArgumentException("멤버가 없습니다. id=" + artistId));
            album.getArtists().add(artist);
        }
    }

    private static String normalizeExternalImageUrl(String raw) {
        String url = raw.trim();
        if (!(url.startsWith("https://") || url.startsWith("http://"))) {
            throw new IllegalArgumentException("이미지 URL은 http(s)로 시작해야 합니다.");
        }
        if (url.length() > 1000) {
            throw new IllegalArgumentException("이미지 URL이 너무 깁니다.");
        }
        return url;
    }

    private void replaceTracks(Album album, List<AlbumAdminDto.TrackItem> items) {
        if (album.getTracks() == null) {
            album.setTracks(new ArrayList<>());
        } else {
            album.getTracks().clear();
        }
        int i = 1;
        for (AlbumAdminDto.TrackItem item : items) {
            if (item == null || !StringUtils.hasText(item.getTitle())) continue;
            Track track = new Track();
            track.setAlbum(album);
            track.setTrackNum(item.getTrackNum() != null && item.getTrackNum() > 0 ? item.getTrackNum() : i);
            track.setTitle(item.getTitle().trim());
            track.setDuration(StringUtils.hasText(item.getDuration()) ? item.getDuration().trim() : null);
            track.setIsTitle(Boolean.TRUE.equals(item.getIsTitle()));
            track.setMelonSongId(normalizeMelonSongId(item.getMelonSongId()));
            track.setYoutubeVideoId(normalizeYoutubeVideoId(item.getYoutubeVideoId()));
            track.setLyrics(normalizeLyrics(item.getLyrics()));
            album.getTracks().add(track);
            i++;
        }
    }

    private static String normalizeLyrics(String lyrics) {
        if (lyrics == null || lyrics.isBlank()) return null;
        if (lyrics.length() > MAX_LYRICS_LENGTH) {
            throw new IllegalArgumentException("가사는 트랙당 최대 20,000자까지 입력할 수 있습니다.");
        }
        return lyrics;
    }

    private List<AlbumAdminDto.TrackItem> parseTracks(String tracksJson) {
        if (!StringUtils.hasText(tracksJson)) return List.of();
        try {
            return objectMapper.readValue(tracksJson, new TypeReference<>() {});
        } catch (IOException e) {
            throw new IllegalArgumentException("트랙 목록 JSON이 올바르지 않습니다.");
        }
    }

    private AlbumType parseAlbumType(String raw) {
        if (!StringUtils.hasText(raw)) return AlbumType.SUBUNIT;
        try {
            return AlbumType.valueOf(raw.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("앨범 유형이 올바르지 않습니다: " + raw);
        }
    }

    private String normalizeAlbumFormat(String raw) {
        if (!StringUtils.hasText(raw)) return null;
        String trimmed = raw.trim();
        if (trimmed.length() > 120) {
            throw new IllegalArgumentException("앨범 규격은 120자 이하여야 합니다.");
        }
        return trimmed;
    }

    private AlbumAdminDto toDto(Album album) {
        List<AlbumAdminDto.TrackItem> tracks = new ArrayList<>();
        if (album.getTracks() != null) {
            for (Track t : album.getTracks()) {
                tracks.add(AlbumAdminDto.TrackItem.builder()
                        .trackNum(t.getTrackNum())
                        .title(t.getTitle())
                        .duration(t.getDuration())
                        .isTitle(Boolean.TRUE.equals(t.getIsTitle()))
                        .melonSongId(t.getMelonSongId())
                        .youtubeVideoId(t.getYoutubeVideoId())
                        .lyrics(t.getLyrics())
                        .build());
            }
        }
        Unit unit = album.getUnit();
        AlbumSection section = album.getSection();
        List<Long> artistIds = new ArrayList<>();
        List<AlbumAdminDto.ArtistOption> artists = new ArrayList<>();
        if (album.getArtists() != null) {
            album.getArtists().stream()
                    .filter(Objects::nonNull)
                    .sorted(Comparator.comparingLong(a -> a.getArtistId() != null ? a.getArtistId() : 0L))
                    .forEach(a -> {
                        artistIds.add(a.getArtistId());
                        artists.add(AlbumAdminDto.ArtistOption.builder()
                                .artistId(a.getArtistId())
                                .name(a.getName())
                                .build());
                    });
        }
        return AlbumAdminDto.builder()
                .albumId(album.getAlbumId())
                .albumName(album.getAlbumName())
                .albumImage(album.getAlbumImage())
                .releaseDate(album.getReleaseDate())
                .albumInfo(album.getAlbumInfo())
                .albumType(album.getAlbumType() != null ? album.getAlbumType().name() : AlbumType.SUBUNIT.name())
                .albumFormat(album.getAlbumFormat())
                .musicVideoYoutubeId(album.getMusicVideoYoutubeId())
                .unitId(unit != null ? unit.getUnitId() : null)
                .unitName(unit != null ? unit.getUnitName() : null)
                .sectionId(section != null ? section.getSectionId() : null)
                .sectionName(section != null ? section.getName() : null)
                .artistIds(artistIds)
                .artists(artists)
                .tracks(tracks)
                .build();
    }

    private AlbumSectionDto toSectionDto(AlbumSection section) {
        return AlbumSectionDto.builder()
                .sectionId(section.getSectionId())
                .name(section.getName())
                .sortOrder(section.getSortOrder())
                .build();
    }

    private String normalizeMelonSongId(String raw) {
        if (!StringUtils.hasText(raw)) return null;
        String value = raw.trim();
        if (value.matches("https?://www\\.melon\\.com/song/detail\\.htm\\?songId=([0-9]+).*")) {
            java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("[?&]songId=([0-9]+)").matcher(value);
            return matcher.find() ? matcher.group(1) : null;
        }
        if (!value.matches("[0-9]{1,20}")) {
            throw new IllegalArgumentException("멜론 곡 ID는 숫자만 입력하거나 곡 상세 URL을 입력하세요.");
        }
        return value;
    }

    private String normalizeYoutubeVideoId(String raw) {
        if (!StringUtils.hasText(raw)) return null;
        String id = YoutubeIdExtractor.extract(raw.trim());
        if (!StringUtils.hasText(id) || id.length() != 11) {
            throw new IllegalArgumentException("유튜브 영상 ID(11자) 또는 watch/youtu.be URL을 입력하세요.");
        }
        return id;
    }

    private void deleteManagedImage(String imageUrl) {
        if (!StringUtils.hasText(imageUrl)) return;
        String relative = fileStorageService.toRelativePath(imageUrl);
        if (relative == null || !relative.startsWith("images/album/")) return;
        try {
            fileStorageService.deleteFile(imageUrl);
        } catch (RuntimeException ignored) {
        }
    }

    private static String requireText(String value, String message) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }
}
