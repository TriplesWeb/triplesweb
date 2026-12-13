package com.example.triplesweb.service;

import com.example.triplesweb.entity.Media;
import com.example.triplesweb.entity.MediaNavMeta;
import com.example.triplesweb.entity.MediaNavSubsection;
import com.example.triplesweb.entity.MediaNavSubsectionId;
import com.example.triplesweb.entity.MediaNavTab;
import com.example.triplesweb.media.MediaCatalogCache;
import com.example.triplesweb.media.MediaKeywordPlacement;
import com.example.triplesweb.media.MediaTab;
import com.example.triplesweb.repository.MediaNavMetaRepository;
import com.example.triplesweb.repository.MediaNavSubsectionRepository;
import com.example.triplesweb.repository.MediaNavTabRepository;
import com.example.triplesweb.repository.MediaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.text.Normalizer;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;

/**
 * 공식 미디어 탭과 속탭 이름. 속탭 '전체'는 행이 아니라 탭을 연 상태다.
 * 탭이나 속탭 제목이 바뀌거나 사라지면 자동 수집 영상은 키워드로 다시 나눈다.
 * 맞는 탭이 없으면 pool에 두고, 관리자가 직접 분류한 영상은 그대로 둔다.
 */
@Service
@RequiredArgsConstructor
public class MediaNavService {
    public static final String POOL = "pool";
    public static final String DEFAULT_COLOR = "#00F5D4";
    private static final int META_ID = 1;
    private static final int LABEL_MAX = 40;

    public record SubDef(String key, String label, String color) {
        public SubDef(String key, String label) {
            this(key, label, DEFAULT_COLOR);
        }
    }

    public record TabDef(
            String key,
            String label,
            String color,
            String subParam,
            String spanClass,
            String groupLabel,
            List<SubDef> subsections
    ) {
        public TabDef(String key, String label, String subParam, String spanClass, String groupLabel,
                      List<SubDef> subsections) {
            this(key, label, DEFAULT_COLOR, subParam, spanClass, groupLabel, subsections);
        }
    }

    /** ready가 아니면 화면 기본값이다. ready인데 탭이 없으면 관리자가 전부 지운 것이다. */
    public record NavState(boolean ready, List<TabDef> tabs) {}

    private final MediaNavTabRepository tabs;
    private final MediaNavSubsectionRepository subsections;
    private final MediaNavMetaRepository meta;
    private final MediaRepository mediaRepository;
    private final MediaCatalogCache catalogCache;

    @Value("${youtube.channel.id:UCJnL-TBcsYrF2SLs7tmiC8Q}")
    private String officialChannelId = "UCJnL-TBcsYrF2SLs7tmiC8Q";
    private static final class CachedNav {
        private volatile NavState state;
    }
    private volatile CachedNav cache = new CachedNav();

    void forgetCache() {
        cache = new CachedNav();
        if (!TransactionSynchronizationManager.isSynchronizationActive()) return;
        CachedNav local = (CachedNav) TransactionSynchronizationManager.getResource(this);
        if (local != null) local.state = null;
    }

    private void navigationChanged() {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            forgetCache();
            catalogCache.evictAndWarm();
            return;
        }
        CachedNav local = (CachedNav) TransactionSynchronizationManager.getResource(this);
        if (local != null) {
            local.state = null;
            return;
        }
        TransactionSynchronizationManager.bindResource(this, new CachedNav());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                forgetCache();
                catalogCache.evictAndWarm();
            }

            @Override
            public void afterCompletion(int status) {
                TransactionSynchronizationManager.unbindResourceIfPossible(MediaNavService.this);
            }
        });
    }

    @Transactional(readOnly = true)
    public NavState state() {
        CachedNav local = (CachedNav) TransactionSynchronizationManager.getResource(this);
        CachedNav snapshot = local == null ? cache : local;
        NavState current = snapshot.state;
        if (current != null) return current;
        boolean ready = meta.findById(META_ID).map(MediaNavMeta::isReady).orElse(false);
        current = new NavState(ready, ready ? load() : List.copyOf(defaults()));
        snapshot.state = current;
        return current;
    }

    public boolean hasTab(String key) {
        if (key == null || key.isBlank() || POOL.equals(key)) return false;
        for (TabDef tab : state().tabs()) {
            if (tab.key().equals(key)) return true;
        }
        return false;
    }

    /** 지운 탭으로 분류된 영상은 전체 목록에만 남긴다. 정의가 아직 없으면 분류를 그대로 둔다. */
    public String place(String classified) {
        NavState current = state();
        if (!current.ready()) return classified == null || classified.isBlank() ? POOL : classified;
        if (classified == null || classified.isBlank() || POOL.equals(classified)) return POOL;
        return hasTab(classified) ? classified : POOL;
    }

    public boolean subsectionsClassified() {
        return meta.findById(META_ID).map(MediaNavMeta::isSubsectionsClassified).orElse(false);
    }

    @Transactional
    public void markSubsectionsClassified() {
        MediaNavMeta row = meta.findById(META_ID).orElseGet(MediaNavMeta::new);
        row.setId(META_ID);
        row.setSubsectionsClassified(true);
        meta.save(row);
    }

    /**
     * 분류 기준의 속탭이 없으면 기본 이름으로 만든다.
     * 탭이 없거나 기준에 없는 키면 null.
     */
    @Transactional
    public String ensureClassificationSubsection(String tabKey, String subKey) {
        if (tabKey == null || tabKey.isBlank() || subKey == null || subKey.isBlank() || !state().ready()) return null;
        if (!hasTab(tabKey)) return null;
        String existing = storedSubsection(tabKey, subKey);
        if (existing != null) return existing;
        var id = new MediaNavSubsectionId(tabKey, subKey);
        if (subsections.existsById(id)) return subKey;
        String label = defaultSubLabel(tabKey, subKey);
        if (label == null) return null;
        MediaNavSubsection row = new MediaNavSubsection();
        row.setId(id);
        row.setLabel(label);
        row.setSortOrder(nextSubOrder(tabKey));
        subsections.save(row);
        navigationChanged();
        return subKey;
    }

    /** 저장할 속탭. 전체·자동·없는 키는 비운다. */
    public String storedSubsection(String tab, String raw) {
        if (raw == null || raw.isBlank()) return null;
        String key = raw.trim();
        if ("all".equalsIgnoreCase(key)) return null;
        for (TabDef def : state().tabs()) {
            if (!def.key().equals(tab)) continue;
            for (SubDef sub : def.subsections()) {
                if (sub.key().equals(key)) return sub.key();
            }
            return null;
        }
        return null;
    }

    @Transactional
    public TabDef createTab(String label) {
        return createTab(label, null);
    }

    @Transactional
    public TabDef createTab(String label, String color) {
        String name = requireLabel(label);
        String badgeColor = color == null ? DEFAULT_COLOR : requireColor(color);
        ensureReady();
        rejectDuplicateLabel(name, null, null);
        String key = nextKey(slug(name), usedTabKeys());
        MediaNavTab row = new MediaNavTab();
        row.setTabKey(key);
        row.setLabel(name);
        row.setColor(badgeColor);
        row.setSortOrder(nextTabOrder());
        tabs.save(row);
        navigationChanged();
        rehomeAutomatic();
        return new TabDef(key, name, badgeColor, null, null, null, List.of());
    }

    @Transactional
    public void renameTab(String key, String label) {
        updateTab(key, requireLabel(label), null);
    }

    @Transactional
    public void updateTab(String key, String label, String color) {
        ensureReady();
        MediaNavTab row = requireTab(key);
        boolean renamed = false;
        if (label != null) {
            String name = requireLabel(label);
            if (!fold(row.getLabel()).equals(fold(name))) {
                rejectDuplicateLabel(name, key, null);
                row.setLabel(name);
                renamed = true;
            }
        }
        if (color != null) row.setColor(requireColor(color));
        tabs.save(row);
        navigationChanged();
        if (renamed) rehomeAutomatic();
    }

    @Transactional
    public void deleteTab(String key) {
        ensureReady();
        requireTab(key);
        subsections.deleteByIdTabKey(key);
        tabs.deleteById(key);
        navigationChanged();
        rehomeAutomatic();
    }

    @Transactional
    public SubDef createSubsection(String tabKey, String label) {
        return createSubsection(tabKey, label, null);
    }

    @Transactional
    public SubDef createSubsection(String tabKey, String label, String color) {
        String name = requireLabel(label);
        String badgeColor = color == null ? DEFAULT_COLOR : requireColor(color);
        ensureReady();
        rejectDuplicateLabel(name, null, null);
        MediaNavTab tab = requireTab(tabKey);
        if (tab.getSubParam() == null || tab.getSubParam().isBlank()) {
            tab.setSubParam("sub");
            tab.setSpanClass("media-subtabs");
            tab.setGroupLabel(tab.getLabel());
            tabs.save(tab);
        }
        String key = nextKey(slug(name), usedSubKeys(tabKey));
        MediaNavSubsection row = new MediaNavSubsection();
        row.setId(new MediaNavSubsectionId(tabKey, key));
        row.setLabel(name);
        row.setColor(badgeColor);
        row.setSortOrder(nextSubOrder(tabKey));
        subsections.save(row);
        navigationChanged();
        rehomeAutomatic();
        return new SubDef(key, name, badgeColor);
    }

    /** 배지전쟁 회차처럼 영상 제목에서 나온 속탭이 없으면 만든다. */
    @Transactional
    public String ensureSubsectionLabel(String tabKey, String label) {
        String name = requireLabel(label);
        ensureReady();
        requireTab(tabKey);
        String folded = fold(name);
        for (MediaNavSubsection sub : orderedSubsections(tabKey)) {
            if (sub.getLabel() != null && fold(sub.getLabel()).equals(folded)) return sub.getId().getSubKey();
        }
        rejectDuplicateLabel(name, null, null);
        MediaNavTab tab = requireTab(tabKey);
        if (tab.getSubParam() == null || tab.getSubParam().isBlank()) {
            tab.setSubParam("sub");
            tab.setSpanClass("media-subtabs");
            tab.setGroupLabel(tab.getLabel());
            tabs.save(tab);
        }
        String key = nextKey(badgeKey(name), usedSubKeys(tabKey));
        MediaNavSubsection row = new MediaNavSubsection();
        row.setId(new MediaNavSubsectionId(tabKey, key));
        row.setLabel(name);
        row.setColor(DEFAULT_COLOR);
        row.setSortOrder(nextSubOrder(tabKey));
        subsections.save(row);
        navigationChanged();
        return key;
    }

    @Transactional
    public void renameSubsection(String tabKey, String subKey, String label) {
        updateSubsection(tabKey, subKey, requireLabel(label), null);
    }

    @Transactional
    public void updateSubsection(String tabKey, String subKey, String label, String color) {
        rejectWhole(subKey);
        ensureReady();
        MediaNavSubsection row = requireSub(tabKey, subKey);
        boolean renamed = false;
        if (label != null) {
            String name = requireLabel(label);
            if (!fold(row.getLabel()).equals(fold(name))) {
                rejectDuplicateLabel(name, tabKey, subKey);
                row.setLabel(name);
                renamed = true;
            }
        }
        if (color != null) row.setColor(requireColor(color));
        subsections.save(row);
        navigationChanged();
        if (renamed) rehomeAutomatic();
    }

    @Transactional
    public void moveTab(String key, int direction) {
        ensureReady();
        MediaNavTab row = requireTab(key);
        List<MediaNavTab> siblings = orderedTabs();
        if (move(siblings, siblings.indexOf(row), direction)) {
            for (int i = 0; i < siblings.size(); i++) siblings.get(i).setSortOrder(i + 1);
            tabs.saveAll(siblings);
            navigationChanged();
        }
    }

    @Transactional
    public void moveSubsection(String key, String sub, int direction) {
        rejectWhole(sub);
        ensureReady();
        MediaNavSubsection row = requireSub(key, sub);
        List<MediaNavSubsection> siblings = orderedSubsections(key);
        if (move(siblings, siblings.indexOf(row), direction)) {
            for (int i = 0; i < siblings.size(); i++) siblings.get(i).setSortOrder(i + 1);
            subsections.saveAll(siblings);
            navigationChanged();
        }
    }

    private static boolean move(List<?> siblings, int index, int direction) {
        if (direction != -1 && direction != 1) throw new IllegalArgumentException("이동 방향이 올바르지 않습니다.");
        int target = index + direction;
        if (index < 0 || target < 0 || target >= siblings.size()) return false;
        Collections.swap(siblings, index, target);
        return true;
    }

    @Transactional
    public void deleteSubsection(String tabKey, String subKey) {
        rejectWhole(subKey);
        ensureReady();
        requireSub(tabKey, subKey);
        subsections.deleteById(new MediaNavSubsectionId(tabKey, subKey));
        navigationChanged();
        rehomeAutomatic();
    }

    public static List<TabDef> defaults() {
        List<TabDef> rows = new ArrayList<>();
        rows.add(tab("mv", "MV", null, null, null));
        rows.add(tab("signal", "SIGNAL", "era", "media-era-tabs media-subtabs", "SIGNAL 시기",
                sub("gapyeong", "가평 HAUS"),
                sub("tokyo", "도쿄 HAUS"),
                sub("seongsu", "성수/여의도/남산"),
                sub("allHaus", "모두 HAUS"),
                sub("debut24", "24명 데뷔 이후")));
        rows.add(tab("behind", "비하인드", null, null, null));
        rows.add(tab("secret", "시크릿베이스", "sub", "media-subtabs", "시크릿베이스 시즌",
                sub("s1", "시즌1"), sub("s2", "시즌2")));
        rows.add(tab("shorts", "Shorts & 릴스", "shortsCategory", "media-shorts-tabs media-subtabs", "Shorts 분류",
                sub("collaboration", "챌린지 품앗이"),
                sub("challenge", "챌린지"),
                sub("signal-preview", "시그널 미리보기")));
        rows.add(tab("music", "음방", "sub", "media-subtabs", "음방 방송",
                sub("theshow", "더쇼"), sub("showchamp", "쇼챔"), sub("mcountdown", "엠카"),
                sub("musicbank", "뮤뱅"), sub("musiccore", "음중"), sub("inkigayo", "인가"),
                sub("other", "기타")));
        rows.add(tab("fancam", "직캠", "sub", "media-subtabs", "직캠 분류",
                sub("group", "단체"), sub("solo", "개인")));
        rows.add(tab("contents", "기타 콘텐츠", "sub", "media-subtabs", "기타 콘텐츠 분류",
                sub("teaser", "티저"), sub("clip", "클립"), sub("live", "라이브"),
                sub("cover", "커버곡"), sub("other", "기타")));
        rows.add(tab("external", "외부 콘텐츠", "sub", "media-subtabs", "외부 콘텐츠 분류",
                sub("chaeyeon", "채연 유튜브"), sub("badge", "배지전쟁"),
                sub("hayeon", "하연 유튜브"), sub("guest", "게스트")));
        return List.copyOf(rows);
    }

    private List<TabDef> load() {
        List<TabDef> rows = new ArrayList<>();
        for (MediaNavTab tab : orderedTabs()) {
            List<SubDef> subs = new ArrayList<>();
            for (MediaNavSubsection sub : orderedSubsections(tab.getTabKey())) {
                subs.add(new SubDef(sub.getId().getSubKey(), sub.getLabel(), sub.getColor()));
            }
            rows.add(new TabDef(tab.getTabKey(), tab.getLabel(), tab.getColor(), blankToNull(tab.getSubParam()),
                    blankToNull(tab.getSpanClass()), blankToNull(tab.getGroupLabel()), List.copyOf(subs)));
        }
        return List.copyOf(rows);
    }

    private void rejectDuplicateLabel(String label, String ignoreTabKey, String ignoreSubKey) {
        String folded = fold(label);
        for (MediaNavTab tab : tabs.findAll()) {
            if (ignoreSubKey == null && tab.getTabKey().equals(ignoreTabKey)) continue;
            if (tab.getLabel() != null && fold(tab.getLabel()).equals(folded)) {
                throw new IllegalArgumentException("같은 이름의 탭이나 속탭이 이미 있습니다.");
            }
        }
        for (MediaNavSubsection sub : subsections.findAll()) {
            if (sub.getId() == null) continue;
            if (ignoreSubKey != null && ignoreTabKey.equals(sub.getId().getTabKey())
                    && ignoreSubKey.equals(sub.getId().getSubKey())) continue;
            if (sub.getLabel() != null && fold(sub.getLabel()).equals(folded)) {
                throw new IllegalArgumentException("같은 이름의 탭이나 속탭이 이미 있습니다.");
            }
        }
    }

    private void rehomeAutomatic() {
        NavState current = state();
        if (!current.ready()) return;
        List<MediaKeywordPlacement.Tab> view = new ArrayList<>();
        for (TabDef tab : current.tabs()) {
            List<MediaKeywordPlacement.Sub> subs = new ArrayList<>();
            for (SubDef sub : tab.subsections()) subs.add(new MediaKeywordPlacement.Sub(sub.key(), sub.label()));
            view.add(new MediaKeywordPlacement.Tab(tab.key(), tab.label(), List.copyOf(subs)));
        }
        List<Media> changed = new ArrayList<>();
        for (Media media : mediaRepository.findAll()) {
            if (media.isAdminClassified()) continue;
            boolean official = officialChannelId != null && officialChannelId.equals(media.getChannelId());
            boolean shorts = MediaTab.SHORTS.getKey().equals(media.getTab());
            MediaKeywordPlacement.Destination dest = MediaKeywordPlacement.place(
                    new MediaKeywordPlacement.Facts(media.getMediaTitle(), media.getChannelId(), official, shorts,
                            media.getPublishedOn()), view);
            if (dest.newSubsectionLabel() != null && dest.tab() != null) {
                String created = ensureSubsectionLabel(dest.tab(), dest.newSubsectionLabel());
                dest = MediaKeywordPlacement.Destination.of(dest.tab(), created);
                forgetCache();
            }
            String tab = dest.tab() == null ? POOL : dest.tab();
            String subsection = POOL.equals(tab) ? null : dest.storedSubsection();
            if (tab.equals(media.getTab()) && sameSubsection(subsection, media.getSubsection())) continue;
            media.setTab(tab);
            media.setSubsection(subsection);
            changed.add(media);
        }
        if (changed.isEmpty()) return;
        mediaRepository.saveAll(changed);
        catalogCache.evictAndWarm();
    }

    private static boolean sameSubsection(String left, String right) {
        return Objects.equals(blankToNull(left), blankToNull(right));
    }

    private static String badgeKey(String label) {
        java.util.regex.Matcher matcher = java.util.regex.Pattern.compile("배지전쟁\\s*(\\d+)").matcher(label);
        if (matcher.find()) return "badge" + matcher.group(1);
        return slug(label);
    }

    private static String fold(String label) {
        return Normalizer.normalize(label, Normalizer.Form.NFC).trim().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
    }

    private List<MediaNavTab> orderedTabs() {
        List<MediaNavTab> rows = new ArrayList<>(tabs.findAllByOrderBySortOrderAsc());
        rows.sort(Comparator.comparingInt(MediaNavTab::getSortOrder).thenComparing(MediaNavTab::getTabKey));
        return rows;
    }

    private List<MediaNavSubsection> orderedSubsections(String key) {
        List<MediaNavSubsection> rows = new ArrayList<>(subsections.findByIdTabKeyOrderBySortOrderAsc(key));
        rows.removeIf(row -> row.getId() == null || "all".equals(row.getId().getSubKey()));
        rows.sort(Comparator.comparingInt(MediaNavSubsection::getSortOrder).thenComparing(row -> row.getId().getSubKey()));
        return rows;
    }

    /**
     * 화면은 준비가 안 됐으면 기본 탭을 보여 준다. 그 상태에서 저장하면 탭 행이 없어 400이 된다.
     * 처음 고칠 때 기본 탭과 속탭을 넣고 준비된 것으로 표시한다.
     */
    private void ensureReady() {
        if (state().ready()) return;
        Set<String> present = usedTabKeys();
        int order = nextTabOrder();
        for (TabDef def : defaults()) {
            if (present.contains(def.key())) continue;
            MediaNavTab row = new MediaNavTab();
            row.setTabKey(def.key());
            row.setLabel(def.label());
            row.setSortOrder(order++);
            row.setSubParam(def.subParam());
            row.setSpanClass(def.spanClass());
            row.setGroupLabel(def.groupLabel());
            tabs.save(row);
            int subOrder = 1;
            for (SubDef sub : def.subsections()) {
                MediaNavSubsection child = new MediaNavSubsection();
                child.setId(new MediaNavSubsectionId(def.key(), sub.key()));
                child.setLabel(sub.label());
                child.setSortOrder(subOrder++);
                subsections.save(child);
            }
        }
        MediaNavMeta row = meta.findById(META_ID).orElseGet(MediaNavMeta::new);
        row.setId(META_ID);
        row.setReady(true);
        meta.save(row);
    }

    private MediaNavTab requireTab(String key) {
        if (key == null || key.isBlank() || POOL.equals(key) || "all".equals(key)) {
            throw new IllegalArgumentException("탭을 찾을 수 없습니다.");
        }
        return tabs.findById(key).orElseThrow(() -> new IllegalArgumentException("탭을 찾을 수 없습니다."));
    }

    private MediaNavSubsection requireSub(String tabKey, String subKey) {
        requireTab(tabKey);
        return subsections.findById(new MediaNavSubsectionId(tabKey, subKey))
                .orElseThrow(() -> new IllegalArgumentException("속탭을 찾을 수 없습니다."));
    }

    private static void rejectWhole(String subKey) {
        if (subKey == null || subKey.isBlank() || "all".equalsIgnoreCase(subKey)) {
            throw new IllegalArgumentException("전체는 탭과 같아서 수정하거나 지울 수 없습니다.");
        }
    }

    private static String requireLabel(String label) {
        String name = label == null ? "" : label.trim();
        if (name.isEmpty() || name.length() > LABEL_MAX) {
            throw new IllegalArgumentException("이름은 1자에서 40자까지 입력해 주세요.");
        }
        return name;
    }

    private static String requireColor(String color) {
        if (!color.matches("#[0-9a-fA-F]{6}")) throw new IllegalArgumentException("배지 색은 #RRGGBB 형식으로 입력해 주세요.");
        return color.toUpperCase(Locale.ROOT);
    }

    private Set<String> usedTabKeys() {
        Set<String> used = new LinkedHashSet<>();
        used.add(POOL);
        used.add("all");
        for (MediaNavTab tab : tabs.findAll()) used.add(tab.getTabKey());
        return used;
    }

    private Set<String> usedSubKeys(String tabKey) {
        Set<String> used = new LinkedHashSet<>();
        used.add("all");
        for (MediaNavSubsection sub : subsections.findByIdTabKeyOrderBySortOrderAsc(tabKey)) {
            if (sub.getId() != null) used.add(sub.getId().getSubKey());
        }
        return used;
    }

    private int nextTabOrder() {
        int order = 0;
        for (MediaNavTab tab : tabs.findAll()) order = Math.max(order, tab.getSortOrder());
        return order + 1;
    }

    private int nextSubOrder(String tabKey) {
        int order = 0;
        for (MediaNavSubsection sub : subsections.findByIdTabKeyOrderBySortOrderAsc(tabKey)) {
            order = Math.max(order, sub.getSortOrder());
        }
        return order + 1;
    }

    private static String nextKey(String base, Set<String> used) {
        String key = base;
        int n = 2;
        while (used.contains(key) || key.length() > 32) {
            String suffix = Integer.toString(n++);
            key = base.substring(0, Math.min(base.length(), 32 - suffix.length())) + suffix;
        }
        return key;
    }

    private static String slug(String label) {
        String ascii = label.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "");
        if (ascii.isEmpty()) return "tab";
        return ascii.substring(0, Math.min(24, ascii.length()));
    }

    private static String defaultSubLabel(String tabKey, String subKey) {
        for (TabDef def : defaults()) {
            if (!def.key().equals(tabKey)) continue;
            for (SubDef sub : def.subsections()) {
                if (sub.key().equals(subKey)) return sub.label();
            }
        }
        return null;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }

    private static SubDef sub(String key, String label) {
        return new SubDef(key, label);
    }

    private static TabDef tab(String key, String label, String param, String span, String group, SubDef... subs) {
        return new TabDef(key, label, param, span, group, List.of(subs));
    }
}
