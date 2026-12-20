package com.example.triplesweb.media;

import com.example.triplesweb.media.MediaKeywordPlacement.Destination;
import com.example.triplesweb.media.MediaKeywordPlacement.Sub;
import com.example.triplesweb.media.MediaKeywordPlacement.Tab;
import com.example.triplesweb.media.MediaUploadPlacement.Upload;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaUploadPlacementScenarioTest {
    private static final LocalDate TODAY = LocalDate.of(2026, 12, 20);
    private static final LocalDate DORMANT = TODAY.minusYears(2).minusDays(1);
    private static final List<Tab> NAV = List.of(
            tab("mv", "MV", "뮤비", "티저", "하라메", "리액션", "스페셜 클립"),
            tab("signal", "SIGNAL", "가평 HAUS", "도쿄 HAUS", "성수/여의도/남산 HAUS", "ASSEMBLE24", "ing~", "WEEKLY"),
            tab("behind", "비하인드", "퍼포먼스", "오브젝트", "음방♪", "행사 · 해외", "시구 · 시타", "스페셜 클립"),
            tab("secret", "시크릿베이스", "시즌1", "시즌2"),
            tab("shorts", "Shorts & 릴스", "챌린지", "챌린지 품앗이", "도우인", "비하인드", "미리보기", "기타"),
            tab("music", "음방", "더쇼", "쇼챔", "엠카", "뮤뱅", "음중", "인가", "기타"),
            tab("cam", "직캠", "단체", "개인"),
            tab("content", "트리플에스 콘텐츠", "주만사", "운명의 미소녀", "ㅇㅇ교실", "aSSSmr", "(  )인의 식탁",
                    "방학", "SONG", "SIGNAL LIVE", "그래비티", "기타"),
            tab("external", "외부 콘텐츠", "13년 차 신인 김채연", "마법소녀 정하연", "나서지유",
                    "모짜렐라", "행사 & 시상식", "기타"),
            tab("badge", "배지전쟁", "시즌1", "시즌2", "시즌3", "시즌4", "비하인드", "티저"),
            tab("cheer", "응원법"), tab("s", "S"));

    private record Target(String tab, String child, boolean childRequired) {}
    private record Example(Upload upload, List<Target> path) {}
    private record Variation(String description, Consumer<Layout> apply) {}

    private static final Target GENERAL = target("content", "기타");
    private static final Target CONTENT_OTHER = required("content", "기타");
    private static final Target EXTERNAL_OTHER = required("external", "기타");
    private static final Target SIGNAL = target("signal", "ing~");
    private static final Target BEHIND = target("behind", null);
    private static final List<Target> SPECIAL = List.of(required("mv", "스페셜 클립"),
            required("behind", "스페셜 클립"), target("mv", null), BEHIND, GENERAL);

    private static final List<Example> CORPUS = List.of(
            example(new Upload("달빛 Teaser", "", "test", true, false, true, 0), target("mv", "뮤비"), GENERAL),
            official("별빛 Official M/V", target("mv", "뮤비"), GENERAL),
            official("별빛 Official MV", target("mv", "뮤비"), GENERAL),
            official("별빛 Official MV Teaser", target("mv", "티저"), GENERAL),
            official("별빛 Highlight Medley", target("mv", "하라메"), GENERAL),
            official("별빛 Official M/V Reaction", target("mv", "리액션"), GENERAL),
            official("별빛 Official MV Lyric", GENERAL),
            official("별빛 Official MV Making Behind", target("behind", "스페셜 클립"), CONTENT_OTHER),
            official("별빛 Official MV Dance Practice", target("behind", "퍼포먼스"), CONTENT_OTHER),
            official("운명의 미소녀 골라 주세요 Behind", target("content", "운명의 미소녀"), GENERAL),
            official("새 유닛을 골라 주세요 | SIGNAL 261200", target("content", "그래비티"), GENERAL),
            official("다음 노래를 직접 선택해요 Behind", target("content", "그래비티"), GENERAL),
            official("새 유닛 선택해 봤어요 | SIGNAL 261200", SIGNAL, BEHIND, CONTENT_OTHER),
            new Example(upload("별빛 Official Audio Behind", true), SPECIAL),
            new Example(upload("별빛 Remix", true), SPECIAL),
            new Example(upload("별빛 Special Clip", true), SPECIAL),
            official("우리의 첫 시구 | SIGNAL 261200", target("behind", "시구 · 시타"), SIGNAL, CONTENT_OTHER),
            official("오늘의 승요와 안타 | SIGNAL 261200", target("behind", "시구 · 시타"), SIGNAL, CONTENT_OTHER),
            official("첫 시타 도전", target("behind", "시구 · 시타"), GENERAL),
            official("두근두근 야구장 | SIGNAL 261200", SIGNAL, BEHIND, CONTENT_OTHER),
            official("파리 콘서트 | SIGNAL 261200", SIGNAL, BEHIND, CONTENT_OTHER),
            official("예명 비하인드 | SIGNAL 261200", SIGNAL, BEHIND, CONTENT_OTHER),
            official("서울 공연 Behind | SIGNAL 261200", target("behind", "행사 · 해외"), SIGNAL, CONTENT_OTHER),
            official("MV in Seoul Behind", BEHIND, CONTENT_OTHER),
            official("비하인드 음방 이야기", target("behind", "음방♪"), CONTENT_OTHER),
            official("촬영 Photo Behind", target("behind", "스페셜 클립"), CONTENT_OTHER),
            official("별빛 Perfomance Video", target("behind", "퍼포먼스"), CONTENT_OTHER),
            official("안무 연습 비하인드", target("behind", "퍼포먼스"), CONTENT_OTHER),
            official("오늘의 오브젝트 촬영", target("behind", "오브젝트"), CONTENT_OTHER),
            official("스튜디오 Behind", BEHIND, CONTENT_OTHER),
            official("Secret Base", target("secret", "시즌2"), GENERAL),
            official("배지전쟁 시즌4", target("badge", "시즌4"), GENERAL),
            official("배지전쟁 티저", target("badge", "티저"), GENERAL),
            official("별빛 응원법", target("cheer", null), GENERAL),
            official("SIGNAL LIVE", target("content", "SIGNAL LIVE"), GENERAL),
            official("주만사 오늘의 대화", target("content", "주만사"), GENERAL),
            official("오늘의 교실", target("content", "ㅇㅇ교실"), GENERAL),
            official("작은 식탁", target("content", "(  )인의 식탁"), GENERAL),
            official("aSSSmr 조용한 밤", target("content", "aSSSmr"), GENERAL),
            official("[SONG] 별빛", target("content", "SONG"), GENERAL),
            official("이번 Gravity", target("content", "그래비티"), GENERAL),
            example(new Upload("일상 기록", "Vote in Gravity and collect Objekt.", "test", true, false, false, 0), GENERAL),
            example(new Upload("별빛 직캠", "", MediaSubsection.MUSIC_CORE_CHANNEL, false, false, false, 1),
                    target("cam", "개인"), required("music", "음중"), target("music", "기타"), EXTERNAL_OTHER),
            example(new Upload("별빛 직캠 | 쇼! 음악중심", "", "test", true, false, false, 2),
                    target("cam", "단체"), required("music", "음중"), target("music", "기타"), CONTENT_OTHER),
            official("뮤직뱅크 무대", required("music", "뮤뱅"), target("music", "기타"), CONTENT_OTHER),
            example(new Upload("별빛 직캠", "", "test", true, false, false, 2), target("cam", "단체"), GENERAL),
            example(new Upload("촬영 비하인드", "", MediaSubsection.CHAEYEON_CHANNEL, false, false, false, 0),
                    target("external", "13년 차 신인 김채연")),
            example(new Upload("별빛 인터뷰", "", MediaSubsection.HAYEON_CHANNEL, false, false, false, 0),
                    target("external", "마법소녀 정하연")),
            example(new Upload("별빛 인터뷰", "", MediaSubsection.NASEOJIYU_CHANNEL, false, false, false, 0),
                    target("external", "나서지유")),
            example(upload("tripleS의 잠을 모짜렐라", false), target("external", "모짜렐라")),
            example(upload("KCON 무대", false), target("external", "행사 & 시상식")),
            example(upload("KCON Backstage", false), target("external", "기타")),
            example(upload("Official MV | 시구 | 직접 골라 주세요 | SIGNAL 261200", false), target("external", "기타")),
            example(new Upload("별빛 Official M/V", "", "test", true, true, false, 1), target("shorts", "챌린지")),
            example(new Upload("친구님과 함께", "", "test", true, true, false, 1), target("shorts", "챌린지 품앗이")),
            example(new Upload("직캠 미리보기", "", "test", false, true, false, 1),
                    required("shorts", "미리보기"), target("shorts", "기타")));
    private static final List<Destination> BASE_EXPECTED = CORPUS.stream()
            .map(e -> new Layout().expected(e.path())).toList();

    @Test
    void fallbacksStayWithinTheirOwnersAcrossNavigationChanges() {
        assertTimeout(Duration.ofSeconds(3), () -> {
            Layout baseline = new Layout();
            var basePlacement = baseline.placement();
            List<Destination> base = CORPUS.stream().map(e -> basePlacement.place(e.upload())).toList();
            verify(baseline, base, "기준");
            List<Variation> variations = variations();
            for (Variation variation : variations) {
                Layout layout = new Layout();
                variation.apply().accept(layout);
                verify(layout, base, variation.description());
            }
            Random random = new Random(20261220);
            for (int i = 0; i < 64; i++) {
                Variation first = variations.get(random.nextInt(variations.size()));
                Variation second = variations.get(random.nextInt(variations.size()));
                Layout layout = new Layout();
                first.apply().accept(layout);
                second.apply().accept(layout);
                verify(layout, base, first.description() + " + " + second.description());
            }
            Layout empty = new Layout();
            empty.tabs.clear();
            verify(empty, base, "전체 탭 없음");
        });
    }

    @Test
    void choosesLargestTitleOverlapAndBreaksTiesInNavigationOrder() {
        var tabs = List.of(tab("mv", "MV", "앨범 티저", "별빛 티저", "티저"));
        var placement = new MediaUploadPlacement(tabs, List.of(), TODAY);
        assertEquals(Destination.of("mv", "별빛 티저"), placement.place(upload("별빛 티저 Teaser", true)));
        assertEquals(Destination.of("mv", "앨범 티저"), placement.place(upload("Teaser", true)));
        assertEquals(Destination.of("mv", "별빛 티저"), placement.place(upload("별빛 신곡 Teaser", true)));
    }

    @Test
    void editingATargetChildDoesNotStealTheTeaserOrDisableLocalTitleInference() {
        Layout layout = new Layout();
        layout.edit("mv", children -> children.replaceAll(s -> s.key().equals("티저")
                ? new Sub(s.key(), "새 이름") : s));
        layout.edit("external", children -> children.add(0, new Sub("duplicate", "티저")));
        layout.tabs.add(tab("special", "특집 방송", "신곡 발표", "다시보기"));
        var placement = layout.placement();
        assertEquals(Destination.of("mv", null), placement.place(upload("별빛 Teaser", true)));
        assertEquals(Destination.of("special", "신곡 발표"),
                placement.place(upload("특집 방송 신곡 발표", true)));
    }

    private static void verify(Layout layout, List<Destination> base, String scenario) {
        var placement = layout.placement();
        for (int i = 0; i < CORPUS.size(); i++) {
            Example example = CORPUS.get(i);
            Upload upload = example.upload();
            Destination expected = layout.expected(example.path());
            Destination actual = placement.place(upload);
            assertEquals(expected, actual, () -> scenario + ": " + upload.title());
            if (expected.equals(BASE_EXPECTED.get(i))) {
                assertEquals(base.get(i), actual, () -> "무관한 변형: " + scenario + ": " + upload.title());
            }
            if (actual.tab() == null) continue;
            assertTrue(layout.active(actual.tab(), actual.subsection()));
            assertTrue(example.path().stream().anyMatch(target -> target.tab().equals(actual.tab())));
            if (upload.shorts()) assertEquals("shorts", actual.tab());
            if (!upload.official()) assertTrue(!Set.of("signal", "behind", "content").contains(actual.tab()));
        }
    }

    private static List<Variation> variations() {
        List<Variation> result = new ArrayList<>();
        for (Tab tab : NAV) {
            String key = tab.key();
            result.add(new Variation("상위 삭제 " + key, layout -> layout.tabs.removeIf(t -> t.key().equals(key))));
            result.add(new Variation("상위 휴면 " + key, layout -> layout.dormantTabs.add(key)));
            for (Sub child : tab.subsections()) {
                String id = child.key();
                result.add(new Variation("하위 삭제 " + key + "/" + id, layout -> layout.edit(key,
                        children -> children.remove(child))));
                result.add(new Variation("하위 이름 변경 " + key + "/" + id, layout -> layout.edit(key,
                        children -> children.replaceAll(s -> s.equals(child) ? new Sub(id, "새 이름") : s))));
                result.add(new Variation("하위 휴면 " + key + "/" + id,
                        layout -> layout.dormantChildren.add(List.of(key, id))));
                String other = key.equals("s") ? "external" : "s";
                result.add(new Variation("타 탭 하위 추가 " + other + "/" + id, layout -> layout.edit(other,
                        children -> children.add(0, new Sub("duplicate-" + key + "-" + id, child.label())))));
            }
        }
        // 대체 경로의 두 단계가 함께 사라지는 경우도 항상 검사한다.
        result.add(new Variation("SIGNAL과 비하인드 없음", layout -> layout.dormantTabs.addAll(Set.of("signal", "behind"))));
        result.add(new Variation("MV와 콘텐츠 기타 없음", layout -> {
            layout.dormantTabs.add("mv");
            layout.dormantChildren.add(List.of("content", "기타"));
        }));
        result.add(new Variation("직캠과 음방 없음", layout -> layout.dormantTabs.addAll(Set.of("cam", "music"))));
        return result;
    }

    private static final class Layout {
        private final List<Tab> tabs = new ArrayList<>(NAV);
        private final Set<String> dormantTabs = new HashSet<>();
        private final Set<List<String>> dormantChildren = new HashSet<>();

        void edit(String key, Consumer<List<Sub>> change) {
            tabs.replaceAll(tab -> {
                if (!tab.key().equals(key)) return tab;
                List<Sub> children = new ArrayList<>(tab.subsections());
                change.accept(children);
                return new Tab(key, tab.label(), children);
            });
        }

        MediaUploadPlacement placement() {
            List<Object[]> dates = new ArrayList<>();
            for (Tab tab : tabs) {
                String key = tab.key();
                dates.add(new Object[]{key, null, dormantTabs.contains(key) ? DORMANT : TODAY});
                for (Sub child : tab.subsections()) {
                    if (dormantChildren.contains(List.of(key, child.key()))) {
                        dates.add(new Object[]{key, child.key(), DORMANT});
                    }
                }
            }
            return new MediaUploadPlacement(tabs, dates, TODAY);
        }

        Destination expected(List<Target> path) {
            for (Target target : path) {
                if (!active(target.tab(), null)) continue;
                if (target.child() != null) {
                    Tab tab = tabs.stream().filter(t -> t.key().equals(target.tab())).findFirst().orElseThrow();
                    for (Sub child : tab.subsections()) {
                        if (child.label().equals(target.child())
                                && !dormantChildren.contains(List.of(tab.key(), child.key()))) {
                            return Destination.of(tab.key(), child.key());
                        }
                    }
                }
                if (!target.childRequired()) return Destination.of(target.tab(), null);
            }
            return Destination.manual();
        }

        boolean active(String key, String child) {
            if (dormantTabs.contains(key)) return false;
            return tabs.stream().anyMatch(t -> t.key().equals(key) && (child == null
                    || (!dormantChildren.contains(List.of(key, child))
                    && t.subsections().stream().anyMatch(s -> s.key().equals(child)))));
        }
    }

    private static Tab tab(String key, String label, String... children) {
        return new Tab(key, label, Arrays.stream(children).map(s -> new Sub(s, s)).toList());
    }

    private static Target target(String tab, String child) {
        return new Target(tab, child, false);
    }

    private static Target required(String tab, String child) {
        return new Target(tab, child, true);
    }

    private static Example example(Upload upload, Target... path) {
        return new Example(upload, List.of(path));
    }

    private static Upload upload(String title, boolean official) {
        return new Upload(title, "", "test", official, false, false, 0);
    }

    private static Example official(String title, Target... path) {
        return example(upload(title, true), path);
    }
}
