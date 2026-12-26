package com.example.triplesweb.service;

import com.example.triplesweb.dto.MediaDto;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class HomeVideoSectionTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 26);
    private static final String TITLE = "tripleS(트리플에스) Aura ‘Dream Drip’ Official MV";
    private final MediaService media = mock(MediaService.class);
    private final MediaNavService navigation = mock(MediaNavService.class);
    private final MediaShortsPolicy shortsPolicy = new MediaShortsPolicy(null);
    private final HomeVideoSection home = new HomeVideoSection(media, navigation, shortsPolicy);

    HomeVideoSectionTest() {
        ReflectionTestUtils.setField(shortsPolicy, "officialChannelId", "official");
        when(navigation.state()).thenReturn(new MediaNavService.NavState(true, MediaNavService.defaults()));
    }

    @Test
    void selectsFullOfficialMvFromCatalogAndUsesRegistrationIdForSameDate() {
        var contenders = new ArrayList<>(List.of(
                video(1, "eznv4iznl_w", TITLE, "4:16", "official", "mv", "2026-12-11"),
                video(2, "uDUhycF79ck", TITLE, "0:27", "official", "mv", "2026-12-12"),
                video(3, "0ASslmlYXBc", TITLE, "0:35", "official", "mv", "2026-12-12"),
                video(4, "be3v2Cx0xgI", TITLE, "0:46", "official", "mv", "2026-12-12"),
                video(5, "00000000005", "Aura 'Dream Drip' MV Reaction", "7:12", "official", "mv", "2026-12-16"),
                video(6, "00000000006", "'Andless’ Official Lyric Video", "4:00", "official", "mv", "2026-12-20"),
                video(7, "00000000007", "Official Dance Practice", "4:00", "official", "mv", "2026-12-20"),
                video(8, "00000000008", "잔망루피 X tripleS Official MV", "4:00", "other", "mv", "2026-12-20"),
                video(9, "00000000009", TITLE, "4:00", "official", "mv", "2026-12-27"),
                video(10, "00000000010", "MV집", "4:00", "official", "mv", "2026-12-20"),
                video(11, "00000000011", TITLE, "", "official", "mv", "2026-12-20"),
                video(12, "00000000012", TITLE, "4:00", "official", "shorts", "2026-12-20")
        ));
        var social = video(13, "00000000013", TITLE, "4:00", "official", "mv", "2026-12-20");
        social.setProviderPostId("post");
        contenders.add(social);
        contenders.add(video(14, "nIARXrok9mE", "tripleS Girls Never Die 뮤비 같이 봐요! | EN JP CN | tripleS ASSEMBLE24",
                "8:05", "official", "mv", "2026-12-24"));
        when(media.listAll()).thenReturn(List.copyOf(contenders));
        assertThat(home.forVisit(TODAY).hero()).isEqualTo(
                new HomeVideoSection.Hero("eznv4iznl_w", "Aura ‘Dream Drip’", LocalDate.of(2026, 12, 11)));

        contenders.add(video(15, "00000000015", "다른 유닛 M/V", "1:00", "official", "mv", "2026-12-11"));
        when(media.listAllWithoutWaiting()).thenReturn(List.copyOf(contenders));
        assertThat(home.forVisit(TODAY).hero().id()).isEqualTo("00000000015");
    }

    @ParameterizedTest
    @ValueSource(strings = {"티저", "TEASER", "Reaction", "리액션", "Behind", "비하인드", "Making", "메이킹",
            "Lyric", "Dance", "Performance", "Medley", "Commentary", "Visualizer", "#shorts", "같이 봐요", "같이 보기"})
    void rejectsAlternateEditEvenWhenTitleIncludesMv(String suffix) {
        when(media.listAll()).thenReturn(List.of(video(1, "eznv4iznl_w", TITLE + " (" + suffix + ")",
                "4:16", "official", "mv", TODAY.toString())));
        assertThat(home.forVisit(TODAY).hero().id()).isEqualTo("uqJ6GDJSyfY");
    }

    @ParameterizedTest
    @ValueSource(strings = {"MV", "M/V", "Music Video", "뮤직비디오", "뮤비"})
    void acceptsMvMarkersOnKoreanToday(String marker) {
        when(media.listAll()).thenReturn(List.of(video(1, "eznv4iznl_w", "제목 " + marker,
                "1:00", "official", "mv", TODAY.toString())));
        assertThat(home.forVisit(TODAY).hero().id()).isEqualTo("eznv4iznl_w");
    }

    @ParameterizedTest
    @ValueSource(strings = {"트리플에스(tripleS AAA) ‘Generation’ MV",
            "tripleS(트리플에스) '깨어' (Are You Alive) Official MV", "tripleS Aria ‘Door’ MV",
            "제목 MV (설명)", "제목 MV [설명] | 자막"})
    void acceptsMvAtTheEndOrBeforeAnAnnotation(String title) {
        when(media.listAll()).thenReturn(List.of(video(1, "eznv4iznl_w", title,
                "4:16", "official", "mv", TODAY.toString())));
        assertThat(home.forVisit(TODAY).hero().id()).isEqualTo("eznv4iznl_w");
    }

    @Test
    void keepsLastContentUntilRefreshSucceedsAndReusesTheSameListForTheSameDay() {
        var original = List.of(video(1, "eznv4iznl_w", TITLE, "4:16", "official", "mv", TODAY.toString()),
                video(2, "00000000002", "다른 영상", "3:00", "official", "mv", TODAY.toString()));
        var refreshed = List.of(video(3, "00000000003", "다음 날 MV", "4:00", "official", "mv", TODAY.plusDays(1).toString()));
        when(media.listAll()).thenReturn(original);
        when(media.listAllWithoutWaiting()).thenReturn(original, List.of())
                .thenThrow(new IllegalStateException("refresh failed")).thenReturn(refreshed);

        var content = home.forVisit(TODAY);
        assertThat(content.cards()).hasSize(1);
        assertThat(home.forVisit(TODAY)).isSameAs(content);
        assertThat(home.forVisit(TODAY)).isSameAs(content);
        assertThat(home.forVisit(TODAY)).isSameAs(content);
        verify(navigation).state();
        assertThat(home.forVisit(TODAY).hero().id()).isEqualTo("uqJ6GDJSyfY");
        assertThat(home.forVisit(TODAY.plusDays(1)).hero().id()).isEqualTo("00000000003");
        verify(media).listAll();
        verify(media, times(5)).listAllWithoutWaiting();
    }

    @Test
    void recomputesWhenDateChangesWithSameListAndDoesNotReturnOldDayOnConcurrentRollover() throws Exception {
        var catalog = List.of(
                video(1, "eznv4iznl_w", TITLE, "4:16", "official", "mv", TODAY.toString()),
                video(2, "00000000002", "내일 공개 MV", "3:30", "official", "mv", TODAY.plusDays(1).toString()));
        var firstEntered = new java.util.concurrent.CountDownLatch(1);
        var releaseFirst = new java.util.concurrent.CountDownLatch(1);
        var secondFetched = new java.util.concurrent.CountDownLatch(1);
        when(media.listAll()).thenAnswer(inv -> {
            if (firstEntered.getCount() == 0) {
                secondFetched.countDown();
            }
            return catalog;
        });
        when(navigation.state()).thenAnswer(inv -> {
            firstEntered.countDown();
            releaseFirst.await(5, java.util.concurrent.TimeUnit.SECONDS);
            return new MediaNavService.NavState(true, MediaNavService.defaults());
        });
        var executor = java.util.concurrent.Executors.newFixedThreadPool(2);
        try {
            var dayOne = executor.submit(() -> home.forVisit(TODAY));
            assertThat(firstEntered.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            var dayTwo = executor.submit(() -> home.forVisit(TODAY.plusDays(1)));
            assertThat(secondFetched.await(5, java.util.concurrent.TimeUnit.SECONDS)).isTrue();
            releaseFirst.countDown();
            assertThat(dayOne.get(5, java.util.concurrent.TimeUnit.SECONDS).hero().id()).isEqualTo("eznv4iznl_w");
            assertThat(dayTwo.get(5, java.util.concurrent.TimeUnit.SECONDS).hero().id()).isEqualTo("00000000002");
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void fallsBackToDefaultTabsWhenNavigationStateIsNull() {
        when(media.listAll()).thenReturn(List.of(
                video(1, "eznv4iznl_w", TITLE, "4:16", "official", "mv", TODAY.toString()),
                video(2, "00000000002", "비하인드", "3:00", "official", "behind", TODAY.toString())));
        when(navigation.state()).thenReturn(null);
        var content = home.forVisit(TODAY);
        assertThat(content.hero().id()).isEqualTo("eznv4iznl_w");
        assertThat(content.cards()).hasSize(1);
    }

    @Test
    void fallsBackWhenCatalogIsEmptyOrCannotBeRead() {
        when(media.listAll()).thenReturn(List.of()).thenThrow(new IllegalStateException("test"));
        assertThat(home.forVisit(TODAY)).isEqualTo(HomeVideoSection.empty());
        assertThat(home.forVisit(TODAY)).isEqualTo(HomeVideoSection.empty());
        verifyNoInteractions(navigation);
    }

    @Test
    void makesCardsAndTabLinksFromVisiblePopulatedTabs() {
        var cards = new ArrayList<>(IntStream.range(1, 11)
                .mapToObj(n -> video(n, "card" + String.format("%07d", n), "영상 " + n,
                        "4:00", "official", "custom", TODAY.minusDays(n).toString())).toList());
        cards.add(video(11, "eznv4iznl_w", TITLE, "4:16", "official", "mv", TODAY.toString()));
        cards.add(video(12, "00000000012", "숨긴 영상", "4:00", "official", "hidden", TODAY.toString()));
        cards.add(video(13, "00000000013", "쇼츠", "0:40", "official", "shorts", TODAY.toString()));
        when(media.listAll()).thenReturn(cards);
        when(navigation.state()).thenReturn(new MediaNavService.NavState(true,
                List.of(tab("empty", "비어 있음"), tab("custom", "새 이름"), tab("shorts", "짧은 영상"), tab("mv", "뮤직비디오"))));

        var content = home.forVisit(TODAY);
        assertThat(content.tabs()).extracting(HomeVideoSection.TabLink::href)
                .containsExactly("/media/official?tab=custom", "/media/official?tab=shorts", "/media/official?tab=mv");
        assertThat(content.cards()).extracting(HomeVideoSection.Card::title)
                .containsExactly("영상 1", "영상 2", "영상 3", "영상 4", "영상 5", "영상 6", "영상 7", "영상 8");
        assertThat(content.cards()).extracting(HomeVideoSection.Card::tabLabel).containsOnly("새 이름");
    }

    private static MediaNavService.TabDef tab(String key, String label) {
        return new MediaNavService.TabDef(key, label, "", "", "", List.of());
    }

    private static MediaDto video(long id, String youtubeId, String title, String duration,
                                  String channel, String tab, String date) {
        return MediaDto.builder().id(id).youtubeId(youtubeId).title(title).duration(duration).channelId(channel)
                .tab(tab).publishedOn(date).build();
    }
}
