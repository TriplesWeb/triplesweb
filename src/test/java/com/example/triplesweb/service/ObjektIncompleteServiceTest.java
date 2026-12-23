package com.example.triplesweb.service;

import com.example.triplesweb.entity.ObjektCatalog;
import com.example.triplesweb.entity.ObjektDescription;
import com.example.triplesweb.repository.ObjektCatalogRepository;
import com.example.triplesweb.repository.ObjektDescriptionRepository;
import com.example.triplesweb.util.ObjektDescriptionKeys;
import jakarta.persistence.EntityManager;
import org.hibernate.SessionFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

@DataJpaTest(properties = {"spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "spring.jpa.properties.hibernate.generate_statistics=true"})
@ActiveProfiles("test")
@Import({ObjektIncompleteService.class, ObjektDescriptionEditor.class})
class ObjektIncompleteServiceTest {
    @Autowired ObjektIncompleteService incomplete;
    @Autowired ObjektCatalogRepository catalog;
    @Autowired ObjektDescriptionRepository descriptions;
    @Autowired EntityManager em;
    @MockitoBean ObjektService objekts;
    @MockitoBean ObjektBackImageFiles files;

    @BeforeEach void resetCache() {
        org.springframework.test.util.ReflectionTestUtils.setField(incomplete, "cache", null);
    }

    @AfterEach void clearScopes() { ObjektDescriptionKeys.clearRuntime(); }

    @Test void pagesStoredGroupsAndFiltersWithTwoQueriesPerListing() {
        var now = Instant.now();
        var newest = card("SeoYeon", "021Z", now);
        card("YooYeon", "021Z", now);
        for (int i = 1; i <= 20; i++) card("SeoYeon", "%03dZ".formatted(i), now.minus(i, ChronoUnit.DAYS));
        var old = card("SeoYeon", "022Z", now.minus(90, ChronoUnit.DAYS));
        describe(ObjektDescriptionKeys.groupKey("Sample", "021Z"), "공통");
        old.setBackImage("/old.png");
        em.flush();
        var statistics = em.getEntityManagerFactory().unwrap(SessionFactory.class).getStatistics();
        statistics.clear();
        var page = incomplete.page("all", false, 0);
        assertThat(page.groupCount()).isEqualTo(21);
        assertThat(page.cardCount()).isEqualTo(22);
        assertThat(page.groups()).hasSize(20);
        assertThat(page.groups().get(0).anchor()).isEqualTo(newest.getId());
        assertThat(page.groups().get(0).descriptionCards()).isEmpty();
        assertThat(statistics.getQueryExecutionCount()).isEqualTo(2);
        assertThat(incomplete.page("all", false, 1).groups()).hasSize(1);
        assertThat(incomplete.page("description", true, 1).groups()).extracting(ObjektIncompleteService.Group::number)
                .containsExactly("022Z");
        assertThat(incomplete.page("back", true, 0).groupCount()).isEqualTo(21);
        verifyNoInteractions(objekts);
    }

    @Test void fillsCommonDescriptionOrOnlyMissingIndividualMembers() {
        var a = card("SeoYeon", "001Z", Instant.now());
        var b = card("YooYeon", "001Z", Instant.now());
        var ids = List.of(a.getId(), b.getId());
        assertThat(incomplete.fillDescription(a.getId(), ids, "공통")).isEqualTo(new ObjektIncompleteService.Result(2, 0, 0));
        assertThat(descriptions.findByObjektKey(ObjektDescriptionKeys.groupKey("Sample", "001Z")))
                .get().extracting(ObjektDescription::getDescription).isEqualTo("공통");
        assertThat(incomplete.fillDescription(a.getId(), ids, "새 문구").skipped()).isEqualTo(2);

        var c = card("SeoYeon", "002Z", Instant.now());
        var d = card("YooYeon", "002Z", Instant.now());
        ObjektDescriptionKeys.markMemberSpecific("Sample", "002Z");
        String protectedKey = ObjektDescriptionKeys.memberKey("Sample", "002Z", "SeoYeon");
        describe(protectedKey, "먼저 저장");
        var result = incomplete.fillDescription(c.getId(), List.of(c.getId(), d.getId()), "빈 멤버");
        assertThat(result).isEqualTo(new ObjektIncompleteService.Result(1, 1, 0));
        assertThat(descriptions.findByObjektKey(protectedKey)).get()
                .extracting(ObjektDescription::getDescription).isEqualTo("먼저 저장");
        assertThat(descriptions.findByObjektKey(ObjektDescriptionKeys.memberKey("Sample", "002Z", "YooYeon")))
                .get().extracting(ObjektDescription::getDescription).isEqualTo("빈 멤버");
        assertThatThrownBy(() -> incomplete.fillDescription(c.getId(), List.of(c.getId()), " \t"))
                .isInstanceOf(ResponseStatusException.class);
    }

    @Test void fillsJsonExceptionUnknownMemberAndKeepsExistingDetailText() {
        var seo = card("SeoYeon", "335A", Instant.now(), "Cream02");
        var yu = card("YuBin", "335A", Instant.now(), "Cream02");
        var unknown = card("", "335A", Instant.now(), "Cream02");
        unknown.setSlug("loose-card");
        unknown.setCollectionId("Cream02 Unknown 335A");
        describe(ObjektDescriptionKeys.memberKey("Cream02", "335A", "SeoYeon"), "서연 기존");
        var ids = List.of(seo.getId(), yu.getId(), unknown.getId());
        assertThat(incomplete.fillDescription(seo.getId(), ids, "빈 칸"))
                .isEqualTo(new ObjektIncompleteService.Result(2, 1, 0));
        assertThat(descriptions.findByObjektKey(ObjektDescriptionKeys.memberKey("Cream02", "335A", "SeoYeon")))
                .get().extracting(ObjektDescription::getDescription).isEqualTo("서연 기존");
        assertThat(descriptions.findByObjektKey(ObjektDescriptionKeys.memberKey("Cream02", "335A", "YuBin")))
                .get().extracting(ObjektDescription::getDescription).isEqualTo("빈 칸");
        assertThat(descriptions.findByObjektKey(ObjektDescriptionKeys.groupKey("Cream02", "335A")))
                .get().extracting(ObjektDescription::getDescription).isEqualTo("빈 칸");
        em.flush();
        em.clear();
        assertThat(read(yu)).isEqualTo("빈 칸");
        assertThat(read(unknown)).isEqualTo("빈 칸");
        assertThat(read(seo)).isEqualTo("서연 기존");

        var known = card("SeoYeon", "336Z", Instant.now(), "Cream02");
        var hidden = card("", "336Z", Instant.now(), "Cream02");
        hidden.setSlug("loose-336");
        assertThat(incomplete.fillDescription(known.getId(), List.of(known.getId()), "서연만"))
                .isEqualTo(new ObjektIncompleteService.Result(1, 0, 0));
        assertThat(descriptions.findByObjektKey(ObjektDescriptionKeys.memberKey("Cream02", "336Z", "SeoYeon")))
                .get().extracting(ObjektDescription::getDescription).isEqualTo("서연만");
        assertThat(descriptions.findByObjektKey(ObjektDescriptionKeys.groupKey("Cream02", "336Z"))).isEmpty();
    }

    @Test void fillingUnknownCardDoesNotHideSlugDescriptions() {
        var seo = card("SeoYeon", "010Z", Instant.now());
        var yu = card("YooYeon", "010Z", Instant.now());
        var unknown = card("", "010Z", Instant.now());
        unknown.setSlug("loose-010z");
        unknown.setCollectionId("Sample Unknown 010Z");
        describe(seo.getSlug(), "서연 옛 설명");
        describe(yu.getSlug(), "유연 옛 설명");
        em.flush();
        var result = incomplete.fillDescription(unknown.getId(), List.of(unknown.getId()), "새 문구");
        em.flush();
        em.clear();
        seo = catalog.findById(seo.getId()).orElseThrow();
        yu = catalog.findById(yu.getId()).orElseThrow();
        unknown = catalog.findById(unknown.getId()).orElseThrow();
        assertThat(read(seo)).isEqualTo("서연 옛 설명");
        assertThat(read(yu)).isEqualTo("유연 옛 설명");
        assertThat(read(unknown)).isEqualTo("새 문구");
        assertThat(result.saved()).isEqualTo(1);
        assertThat(result.skipped()).isZero();
    }

    @Test void matchesExactCollectionIdAndNeverOverwritesAStoredBack() {
        var a = card("SeoYeon", "001Z", Instant.now());
        var b = card("YooYeon", "001Z", Instant.now());
        b.setOriginalBackImage("/protected.png");
        var first = external("sAMPLE sEOyEON 001z", "https://example.test/exact.png");
        var wrong = external(" Sample SeoYeon 001Z ", "https://example.test/wrong.png");
        var second = external(b.getCollectionId(), "https://example.test/yoo.png");
        when(objekts.fetchExternalCatalog()).thenReturn(List.of(wrong, first, second));
        assertThat(incomplete.findCandidates()).containsExactlyEntriesOf(java.util.Map.of(a.getId(), first.getBackImage()));
        assertThat(incomplete.findCandidates()).hasSize(1);
        verify(objekts).fetchExternalCatalog();
        assertThat(incomplete.applyCandidates(List.of(a.getId(), b.getId())))
                .isEqualTo(new ObjektIncompleteService.Result(1, 1, 0));
        em.clear();
        assertThat(catalog.findById(a.getId()).orElseThrow().getBackImage()).isEqualTo(first.getBackImage());
        assertThat(catalog.findById(b.getId()).orElseThrow().getOriginalBackImage()).isEqualTo("/protected.png");
        assertThat(incomplete.applyCandidates(List.of(a.getId())).skipped()).isOne();
        verify(objekts).reloadStoredCatalog();
    }

    @Test void coalescesConcurrentCandidateFetchesAndReportsUnavailableCatalog() throws Exception {
        var started = new CountDownLatch(1);
        var proceed = new CountDownLatch(1);
        when(objekts.fetchExternalCatalog()).thenAnswer(call -> {
            started.countDown();
            assertThat(proceed.await(5, TimeUnit.SECONDS)).isTrue();
            throw new IllegalStateException("fixture");
        });
        var pool = Executors.newFixedThreadPool(2);
        try {
            var one = pool.submit(() -> catchThrowable(incomplete::findCandidates));
            assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
            var two = pool.submit(() -> catchThrowable(incomplete::findCandidates));
            proceed.countDown();
            assertThat(one.get(5, TimeUnit.SECONDS)).hasMessageContaining("지금은 공개 목록을 읽을 수 없습니다.");
            assertThat(two.get(5, TimeUnit.SECONDS)).hasMessageContaining("지금은 공개 목록을 읽을 수 없습니다.");
            verify(objekts).fetchExternalCatalog();
            ageCache(Duration.ofSeconds(30));
            assertThatThrownBy(incomplete::findCandidates).hasMessageContaining("지금은 공개 목록을 읽을 수 없습니다.");
            verify(objekts).fetchExternalCatalog();
            ageCache(Duration.ofMinutes(2));
            doReturn(List.of()).when(objekts).fetchExternalCatalog();
            assertThat(incomplete.findCandidates()).isEmpty();
            verify(objekts, times(2)).fetchExternalCatalog();
        } finally {
            proceed.countDown();
            pool.shutdownNow();
        }
    }

    @Test void keepsSuccessfulCandidateCacheForTenMinutes() {
        var card = card("SeoYeon", "001Z", Instant.now());
        when(objekts.fetchExternalCatalog()).thenReturn(List.of(external(card.getCollectionId(), "https://example.test/a.png")));
        assertThat(incomplete.findCandidates()).hasSize(1);
        ageCache(Duration.ofMinutes(2));
        assertThat(incomplete.findCandidates()).hasSize(1);
        verify(objekts).fetchExternalCatalog();
        ageCache(Duration.ofMinutes(11));
        incomplete.findCandidates();
        verify(objekts, times(2)).fetchExternalCatalog();
    }

    @Test void discardsUploadWhenAnotherWriteWins() throws Exception {
        var card = card("SeoYeon", "001Z", Instant.now());
        var upload = new MockMultipartFile("files", "SeoYeon.png", "image/png", new byte[]{1});
        when(files.save(upload)).thenAnswer(call -> {
            catalog.fillMissingBackImage(card.getId(), "/first.png");
            return "/uploads/unused.png";
        });
        assertThat(incomplete.upload(card.getId(), List.of(card.getId()), List.of(upload)).skipped()).isOne();
        verify(files).delete("/uploads/unused.png");
        verify(objekts, never()).reloadStoredCatalog();
    }

    @Test void rejectsUploadsForTheWrongGroupCountOrLimit() throws Exception {
        var a = card("SeoYeon", "001Z", Instant.now());
        var other = card("YooYeon", "002Z", Instant.now());
        var file = new MockMultipartFile("files", "SeoYeon.png", "image/png", new byte[]{1});
        assertThatThrownBy(() -> incomplete.upload(a.getId(), List.of(other.getId()), List.of(file)))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> incomplete.upload(a.getId(), List.of(a.getId(), a.getId()), List.of(file, file)))
                .isInstanceOf(ResponseStatusException.class);
        var keys = new ArrayList<Long>();
        var uploads = new ArrayList<org.springframework.web.multipart.MultipartFile>();
        for (int i = 0; i < 31; i++) {
            keys.add((long) i + 1);
            uploads.add(file);
        }
        assertThatThrownBy(() -> incomplete.upload(a.getId(), keys, uploads))
                .isInstanceOf(ResponseStatusException.class);
        verify(files, never()).save(any());
    }

    private ObjektCatalog card(String member, String number, Instant date) {
        return card(member, number, date, "Sample");
    }

    private ObjektCatalog card(String member, String number, Instant date, String season) {
        var row = new ObjektCatalog();
        row.setArtist("triples");
        row.setSeason(season);
        row.setCollectionNo(number);
        row.setMember(member);
        row.setSlug(season.toLowerCase(java.util.Locale.ROOT) + "-" + member.toLowerCase(java.util.Locale.ROOT) + "-" + number.toLowerCase(java.util.Locale.ROOT));
        row.setCollectionId(season + " " + member + " " + number);
        row.setCreatedAt(date.toString());
        return catalog.save(row);
    }

    private void describe(String key, String text) {
        var row = new ObjektDescription();
        row.setObjektKey(key);
        row.setDescription(text);
        descriptions.save(row);
    }

    private String read(ObjektCatalog row) {
        var view = com.example.triplesweb.dto.ObjektCatalogDto.toView(row);
        for (String key : ObjektDescriptionKeys.readKeys(view, "")) {
            var found = descriptions.findByObjektKey(key);
            if (found.isPresent() && found.get().getDescription() != null && !found.get().getDescription().isBlank()) {
                return found.get().getDescription();
            }
        }
        return "";
    }

    private void ageCache(Duration age) {
        Object cache = org.springframework.test.util.ReflectionTestUtils.getField(incomplete, "cache");
        try {
            var type = cache.getClass();
            var loadedAt = type.getDeclaredMethod("loadedAt");
            var images = type.getDeclaredMethod("images");
            var unavailable = type.getDeclaredMethod("unavailable");
            loadedAt.setAccessible(true);
            images.setAccessible(true);
            unavailable.setAccessible(true);
            var ctor = type.getDeclaredConstructors()[0];
            ctor.setAccessible(true);
            Object aged = ctor.newInstance((Long) loadedAt.invoke(cache) - age.toNanos(),
                    images.invoke(cache), unavailable.invoke(cache));
            org.springframework.test.util.ReflectionTestUtils.setField(incomplete, "cache", aged);
        } catch (ReflectiveOperationException ex) {
            throw new IllegalStateException(ex);
        }
    }

    private static ObjektCatalog external(String id, String image) {
        var row = new ObjektCatalog();
        row.setCollectionId(id);
        row.setBackImage(image);
        return row;
    }
}
