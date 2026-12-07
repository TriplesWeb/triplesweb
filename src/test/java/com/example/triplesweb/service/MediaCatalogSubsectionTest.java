package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class MediaCatalogSubsectionTest {
    @Test
    void nullSubsectionStaysUnclassifiedAndBlankMeansWhole() {
        assertThat(MediaService.catalogSubsection(null)).isNull();
        assertThat(MediaService.catalogSubsection("")).isEmpty();
        assertThat(MediaService.catalogSubsection("s2")).isEqualTo("s2");
    }
}
