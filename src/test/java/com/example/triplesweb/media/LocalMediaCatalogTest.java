package com.example.triplesweb.media;

import com.example.triplesweb.dto.MediaDto;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LocalMediaCatalogTest {
    @TempDir
    Path directory;

    @Test
    void extraCatalogFillsVideosMissingFromTheDatabase() throws Exception {
        Path extra = directory.resolve("extra.json");
        Files.writeString(extra, """
                [{"youtubeId":"Mw6pBsWMepo","tab":"external","title":"삼우TV","duration":"12:00","views":191256,
                  "description":"#김유연","artistNames":"김유연","publishedOn":"2026-10-01","channelId":"UCexampleexample","hidden":false,"overrideTab":false}]
                """);
        var catalog = new LocalMediaCatalog(new ObjectMapper(), "", extra.toString());
        MediaDto stored = MediaDto.builder().youtubeId("aaaaaaaaaaa").tab("mv").title("기존").build();

        List<MediaDto> merged = catalog.appendMissing(List.of(stored));

        assertThat(merged).extracting(MediaDto::getYoutubeId).containsExactly("aaaaaaaaaaa", "Mw6pBsWMepo");
        assertThat(catalog.findOne("Mw6pBsWMepo")).get().extracting(MediaDto::getTab).isEqualTo("external");
    }

    @Test
    void localOverrideReplacesTheSameVideoFromTheExtraCatalog() throws Exception {
        Path extra = directory.resolve("extra.json");
        Path local = directory.resolve("local.json");
        Files.writeString(extra, """
                [{"youtubeId":"bbbbbbbbbbb","tab":"external","title":"추가","duration":"3:00","views":20000,
                  "description":"","artistNames":"","publishedOn":"","channelId":"","hidden":false,"overrideTab":false}]
                """);
        Files.writeString(local, """
                [{"youtubeId":"bbbbbbbbbbb","tab":"music","title":"수정","duration":"3:00","views":20000,
                  "description":"","artistNames":"","publishedOn":"","channelId":"","hidden":false,"overrideTab":true}]
                """);
        var catalog = new LocalMediaCatalog(new ObjectMapper(), local.toString(), extra.toString());

        assertThat(catalog.findOne("bbbbbbbbbbb")).get().extracting(MediaDto::getTitle, MediaDto::getTab)
                .containsExactly("수정", "music");
    }

    @Test
    void shippedHashtagCatalogIncludesTheMissingYooyeonVideo() {
        Path catalogFile = Path.of("data/media/local-hashtag-videos.json");
        assertThat(catalogFile).isRegularFile();
        var catalog = new LocalMediaCatalog(new ObjectMapper(), "", catalogFile.toString());

        MediaDto video = catalog.findOne("Mw6pBsWMepo").orElseThrow();

        assertThat(video.getTab()).isEqualTo("external");
        assertThat(video.getViews()).isGreaterThanOrEqualTo(10_000);
        assertThat(video.getArtistNames()).contains("김유연");
        assertThat(catalog.appendMissing(List.of())).hasSizeGreaterThan(100);
    }
}
