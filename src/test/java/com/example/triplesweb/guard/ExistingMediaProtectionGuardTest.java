package com.example.triplesweb.guard;

import com.example.triplesweb.guard.MediaProtectionSourceScanner.JavaSource;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static com.example.triplesweb.guard.MediaProtectionSourceScanner.guardedMigration;
import static com.example.triplesweb.guard.MediaProtectionSourceScanner.javaSource;
import static com.example.triplesweb.guard.MediaProtectionSourceScanner.migrationRisks;
import static com.example.triplesweb.guard.MediaProtectionSourceScanner.referencesMediaTable;
import static com.example.triplesweb.guard.MediaProtectionSourceScanner.sqlWrites;
import static org.assertj.core.api.Assertions.assertThat;

class ExistingMediaProtectionGuardTest {
    private static final Path ROOT = findRoot();
    private static final Path JAVA_ROOT = ROOT.resolve("src/main/java");
    private static final Path MIGRATION_ROOT = ROOT.resolve("src/main/resources/db/migration");
    private static final String PROJECT_PACKAGE = "com/example/triplesweb/";
    private static final String SYNC = "service/MediaChannelSyncService";
    private static final String VIEWS = "service/MediaViewCountService";
    private static final String SERVICE = "service/MediaService";
    private static final String ARCHIVE = "controller/MediaArchiveController";
    private static final String NAV = "service/MediaNavService";
    private static final String NAV_CONTROLLER = "controller/MediaNavController";
    private static final String NAV_RELOCATION = "media/MediaNavRelocation";
    private static final String REPOSITORY = "repository/MediaRepository";
    private static final String CATALOG = "media/LocalMediaCatalog";
    private static final String CAST = "service/MediaCastSuggestionService";
    private static final String DTO_ONLY = "DTO만 변경, 저장 안 함";
    private static final String SYNC_REASON =
            "「자동 업로드는 사이트에 없는 새 영상만 넣습니다」. MediaInsertOnlyTest가 기존 행의 불변을 단언합니다.";
    private static final Map<String, String> ALLOWED_MEDIA_ENTRY_POINTS = Map.of(
            "MediaChannelSyncService", SYNC_REASON,
            "MediaViewCountService", "「MediaViewCountService의 정기 갱신은 조회수에 한해 예외」");
    private static final Map<String, Set<String>> UNRELATED_BACKFILLS = Map.of(
            "config/SchemaImproveRunner", Set.of("backfillMediaType"), // 아카이브 media_type 컬럼
            "config/ArchiveUnitIdBackfillRunner", Set.of("backfillUnitIdsFromExactCast")); // 아카이브 유닛 ID
    private static final String APPROVAL_MESSAGE = """
            AGENTS.md 「기존 영상의 탭 분류·출연 불가침 규칙」상 사용자 명시 요청 없이는 기존 영상의 탭·하위 탭·출연을 바꿀 수 없습니다.
            읽기 전용이거나 새 영상 삽입뿐인 진입점, 또는 허용된 관리자 호출자를 추가하려면 사용자 승인을 받은 뒤 허용 목록에 이유와 함께 추가하세요.
            """;
    private static final Set<String> MEDIA_SERVICE_WRITE_METHODS = Set.of(
            "addMedia", "registerMedia", "updateDetails", "assignTabs");
    private static final Map<String, String> ALLOWED_MEDIA_SQL_WRITERS = Map.of(
            REPOSITORY, "관리자 탭 삭제 이동 JPQL(relocate)",
            CAST, "관리자 멤버 다중 수정 적용");

    private static final Pattern ENTRY_POINT = Pattern.compile(
            "@(?:[\\w]+\\.)*(?:Scheduled|PostConstruct)\\b|\\b(?:ApplicationRunner|CommandLineRunner"
                    + "|ApplicationReadyEvent|ApplicationStartedEvent|ContextRefreshedEvent"
                    + "|ApplicationPreparedEvent|ContextStartedEvent|SmartInitializingSingleton|InitializingBean)\\b");
    // 지정 목록 밖이지만 이 저장소에서 실제로 쓰는 기동 경로. 읽기만 하는 예열은 허용 목록을 늘리지 않고,
    // 영상 행을 바꾸는 쓰기가 있을 때만 실패시킨다.
    private static final Pattern EXTRA_STARTUP = Pattern.compile(
            "@(?:[\\w]+\\.)*(?:EventListener|TransactionalEventListener)\\b"
                    + "|\\b(?:WebServerInitializedEvent|ApplicationListener|SmartLifecycle)\\b");
    private static final Pattern IMPORT = Pattern.compile("(?m)^\\s*import\\s+[^;]+;");
    private static final Pattern MEDIA_REFERENCE = Pattern.compile("\\bMedia\\w*\\b");
    // The home archive enum and HTTP content type do not refer to official media rows.
    private static final Pattern UNRELATED_MEDIA_TYPES = Pattern.compile(
            "\\b(?:org\\.springframework\\.http\\.)?MediaType\\s*\\.\\s*APPLICATION_JSON\\b"
                    + "|\\b(?:com\\.example\\.triplesweb\\.entity\\.)?MediaType\\s*\\.\\s*(?:IMAGE|VIDEO)\\b");
    private static final Pattern ACCIDENT_CALL = Pattern.compile(
            "(?i)\\b(\\w*(?:reclassify|promoteThumbnail|classifyInitialized)\\w*)\\s*\\(");
    private static final Pattern FORBIDDEN_TOKEN = Pattern.compile(
            "\\b(?:updateDetails|assignTabs|relocate|relocateNullSubsection|replaceArtists"
                    + "|deleteTab|deleteSubsection|setAdminClassified|addMedia|registerMedia)\\b");
    private static final Pattern FORBIDDEN_CALL = Pattern.compile(
            "(?i)\\b(\\w*(?:reclassify|backfill|promoteThumbnail|classifyInitialized|reassign|relocat)\\w*)\\s*\\(");
    private static final Pattern ARTIST_ACCESS = Pattern.compile("\\b(?:artists|getArtists|setArtists)\\b");
    private static final Pattern ARTIST_WRITE = Pattern.compile(
            "\\bsetArtists\\s*\\(|\\bgetArtists\\s*\\(\\s*\\)\\s*\\.\\s*(?:add(?:All)?|clear|remove\\w*|retainAll)\\s*\\(");
    private static final Pattern PLACEMENT_CALL = Pattern.compile(
            "\\b(?:setTab|setSubsection)\\s*\\(|::\\s*(?:setTab|setSubsection)\\b");
    private static final Pattern MEDIA_WRITE = Pattern.compile(
            "\\b(?:setTab|setSubsection|setArtists|updateDetails|assignTabs|replaceArtists|addMedia|registerMedia"
                    + "|relocate|relocateNullSubsection|setAdminClassified)\\s*\\(");
    // Only allow placement setters immediately following construction, on the local variable itself.
    private static final Pattern CREATED_RECEIVER = Pattern.compile(
            "\\bMedia\\s+created\\s*=\\s*newMedia\\s*\\([^;{}]*\\)\\s*;\\s*"
                    + "(?:created\\s*\\.\\s*(?:setTab|setSubsection|setArtists)\\s*\\([^;{}]*\\)\\s*;\\s*)*"
                    + "created\\s*\\.\\s*\\z");
    private static final Pattern PUBLIC_METHOD = Pattern.compile(
            "public\\s+(?:static\\s+)?[\\w.<>,\\[\\]]+(?:\\s+[\\w.<>,\\[\\]]+)*\\s+(\\w+)\\s*\\(");
    private static final Pattern METHOD_WRITE = Pattern.compile(
            "\\b(?:setTab|setSubsection|setArtists|replaceArtists|addMedia|registerMedia|updateDetails|assignTabs)\\s*\\(");

    private static final List<CallerRule> CALLERS = List.of(
            call("updateDetails", Map.of(SERVICE, "관리자 수정 구현", ARCHIVE, "관리자 영상 수정 저장")),
            call("assignTabs", Map.of(SERVICE, "관리자 이동 구현", ARCHIVE, "관리자 탭 이동 저장")),
            call("addMedia", Map.of(SERVICE, "관리자 영상 추가 구현")),
            call("registerMedia", Map.of(SERVICE, "관리자 영상 등록 구현", ARCHIVE, "관리자 영상 추가 저장")),
            call("replaceArtists", Map.of(SERVICE, "관리자 영상 저장의 출연 교체 구현")),
            call("setAdminClassified", Map.of(SERVICE, "관리자 영상 저장·이동 표시")),
            call("relocate", Map.of(REPOSITORY, "이동 쿼리 정의", NAV, "관리자 탭·하위 탭 삭제 시 이동")),
            call("relocateNullSubsection", Map.of(REPOSITORY, "이동 쿼리 정의", NAV, "관리자 탭·하위 탭 삭제 시 이동")),
            call("deleteTab", Map.of(NAV, "관리자 삭제 구현", NAV_CONTROLLER, "관리자 탭 삭제 요청",
                    NAV_RELOCATION, "삭제 시 이동 계획 계산")),
            call("deleteSubsection", Map.of(NAV, "관리자 삭제 구현", NAV_CONTROLLER, "관리자 하위 탭 삭제 요청",
                    NAV_RELOCATION, "삭제 시 이동 계획 계산")),
            call("setTab", Map.of(SERVICE, "관리자 저장·이동 또는 표시 DTO", ARCHIVE, DTO_ONLY, CATALOG, DTO_ONLY)),
            call("setSubsection", Map.of(SERVICE, "관리자 영상 저장·이동", SYNC, SYNC_REASON)),
            new CallerRule("media_artist 쓰기 SQL", null, Map.of(CAST, "관리자 멤버 다중 수정 적용")));
    private static final long GUARDED_FROM = 202612201200L;
    private static final Map<String, String> ALLOWED_MIGRATIONS = Map.of();

    @Test
    void startupAndScheduledCodeCannotChangeStoredMediaPlacementOrCast() throws IOException {
        List<String> violations = new ArrayList<>();
        for (Path file : files(JAVA_ROOT, ".java")) {
            String name = sourceName(file);
            for (String violation : entryPointViolations(name, read(file))) {
                violations.add(name + ".java: " + violation);
            }
        }
        assertThat(violations).as(APPROVAL_MESSAGE).isEmpty();
    }

    @Test
    void existingMediaWriteApisHaveOnlyApprovedCallers() throws IOException {
        Set<String> observed = new HashSet<>();
        List<String> violations = new ArrayList<>();
        for (Path file : files(JAVA_ROOT, ".java")) {
            String name = sourceName(file);
            JavaSource source = javaSource(read(file));
            for (CallerRule rule : CALLERS) {
                if (rule.usedBy(source)) observed.add(name + ": " + rule.token());
            }
            for (String violation : callerViolations(name, source)) {
                violations.add(name + ".java: " + violation);
            }
            for (String violation : sqlWriteViolations(name, source)) {
                violations.add(name + ".java: " + violation);
            }
            String simple = name.substring(name.lastIndexOf('/') + 1);
            ACCIDENT_CALL.matcher(source.code()).results()
                    .filter(m -> !m.group(1).equals(simple))
                    .forEach(m -> violations.add(name + ".java: 금지 메서드 " + m.group(1)));
        }
        for (CallerRule rule : CALLERS) {
            for (String name : rule.allowed().keySet()) {
                String expected = name + ": " + rule.token();
                if (!observed.contains(expected)) violations.add("사용되지 않는 허용 목록 항목: " + expected);
            }
        }
        for (String name : ALLOWED_MEDIA_SQL_WRITERS.keySet()) {
            boolean used = files(JAVA_ROOT, ".java").stream().anyMatch(file -> {
                try {
                    return sourceName(file).equals(name) && writesProtectedTable(javaSource(read(file)));
                } catch (IOException e) {
                    throw new IllegalStateException(e);
                }
            });
            if (!used) violations.add("사용되지 않는 SQL 쓰기 허용 목록 항목: " + name);
        }
        assertThat(violations).as(APPROVAL_MESSAGE).isEmpty();
    }

    @Test
    void mediaServicePublicWriteMethodsStayFrozen() throws IOException {
        Path file = JAVA_ROOT.resolve(PROJECT_PACKAGE + SERVICE + ".java");
        Set<String> actual = mediaServiceWriteMethods(read(file));
        assertThat(actual)
                .as("MediaService에 탭·하위 탭·출연을 쓰는 public 메서드가 바뀌었습니다. "
                        + "새 메서드는 사용자 승인 없이 기존 영상을 다시 분류하는 숨은 경로가 될 수 있습니다. "
                        + APPROVAL_MESSAGE)
                .containsExactlyInAnyOrderElementsOf(MEDIA_SERVICE_WRITE_METHODS);
    }

    @Test
    void newMigrationsCannotWriteMediaRows() throws IOException {
        List<String> violations = new ArrayList<>();
        int guarded = 0;
        for (Path file : files(MIGRATION_ROOT, ".sql")) {
            String name = file.getFileName().toString();
            if (!guardedMigration(name, GUARDED_FROM)) continue;
            guarded++;
            if (ALLOWED_MIGRATIONS.containsKey(name)) continue;
            for (String violation : migrationViolations(read(file))) {
                violations.add(name + ": " + violation);
            }
        }
        assertThat(guarded).as("V%d 이상 SQL 마이그레이션이 없습니다", GUARDED_FROM).isPositive();
        assertThat(violations)
                .as("새 마이그레이션이 기존 영상 행을 바꿉니다. 사용자의 명시 요청과 대상 목록 확인 없이는 금지입니다(AGENTS.md).")
                .isEmpty();
    }

    static List<String> entryPointViolations(String name, String text) {
        var source = javaSource(text);
        String code = IMPORT.matcher(source.code()).replaceAll("");
        boolean listed = ENTRY_POINT.matcher(code).find();
        boolean extra = EXTRA_STARTUP.matcher(code).find();
        if (!listed && !extra) return List.of();

        boolean media = MEDIA_REFERENCE.matcher(UNRELATED_MEDIA_TYPES.matcher(code).replaceAll("")).find()
                || source.literals().stream().anyMatch(MediaProtectionSourceScanner::referencesMediaTable);
        String simpleName = name.substring(name.lastIndexOf('/') + 1);
        Set<String> violations = new LinkedHashSet<>();
        if (listed && media && (!(name.equals(SYNC) || name.equals(VIEWS))
                || !ALLOWED_MEDIA_ENTRY_POINTS.containsKey(simpleName))) {
            violations.add("새 시작·스케줄 경로가 영상을 다룹니다");
        }
        if (listed || extra) {
            FORBIDDEN_TOKEN.matcher(code).results().forEach(m -> violations.add("금지 토큰 " + m.group()));
            FORBIDDEN_CALL.matcher(code).results()
                    .filter(m -> !m.group(1).equals(simpleName))
                    .filter(m -> media || !UNRELATED_BACKFILLS.getOrDefault(name, Set.of()).contains(m.group(1)))
                    .forEach(m -> violations.add("금지 메서드 " + m.group(1)));
            source.literals().stream().flatMap(sql -> sqlWrites(sql).stream())
                    .filter(write -> !write.action().equals("insert") || write.table().equals("media_artist"))
                    .forEach(write -> violations.add("금지 SQL " + write));
            violations.addAll(placementViolations(name, code));
            if (extra && !listed && media && writesMedia(code, source)) {
                violations.add("새 시작·스케줄 경로가 영상을 다룹니다");
            }
        }
        if (name.equals(VIEWS)) {
            ARTIST_ACCESS.matcher(code).results().forEach(m -> violations.add("조회수 경로의 출연 접근 " + m.group()));
        } else if (media) {
            ARTIST_WRITE.matcher(code).results()
                    .filter(m -> !name.equals(SYNC) || !freshCreatedReceiver(code, m.start()))
                    .forEach(m -> violations.add("금지 출연 변경 " + m.group().strip()));
        }
        return List.copyOf(violations);
    }

    static List<String> callerViolations(String name, JavaSource source) {
        List<String> violations = new ArrayList<>();
        for (CallerRule rule : CALLERS) {
            if (!rule.usedBy(source) || rule.allowed().containsKey(name)) continue;
            // Tab is currently set at construction. A subsequent setter is allowed on the same fresh row.
            if (name.equals(SYNC) && rule.token().equals("setTab")) continue;
            violations.add("허용되지 않은 호출자: " + rule.token());
        }
        if (name.equals(SYNC)) violations.addAll(placementViolations(name, source.code()));
        return violations;
    }

    static List<String> sqlWriteViolations(String name, JavaSource source) {
        if (!writesProtectedTable(source) || ALLOWED_MEDIA_SQL_WRITERS.containsKey(name)) return List.of();
        return List.of("허용되지 않은 영상 SQL 쓰기");
    }

    static Set<String> mediaServiceWriteMethods(String text) {
        String code = javaSource(text).code();
        Set<String> names = new LinkedHashSet<>();
        Matcher matcher = PUBLIC_METHOD.matcher(code);
        while (matcher.find()) {
            String method = matcher.group(1);
            if (method.equals("MediaService")) continue;
            int bodyStart = code.indexOf('{', matcher.end());
            if (bodyStart < 0) continue;
            int bodyEnd = matchingBrace(code, bodyStart);
            if (bodyEnd < 0) continue;
            if (METHOD_WRITE.matcher(code.substring(bodyStart, bodyEnd + 1)).find()) names.add(method);
        }
        return names;
    }

    private static boolean writesMedia(String code, JavaSource source) {
        return MEDIA_WRITE.matcher(code).find()
                || FORBIDDEN_CALL.matcher(code).find()
                || source.literals().stream().anyMatch(sql -> !sqlWrites(sql).isEmpty());
    }

    private static boolean writesProtectedTable(JavaSource source) {
        return source.literals().stream().flatMap(sql -> sqlWrites(sql).stream())
                .anyMatch(write -> write.table().equals("media") || write.table().equals("media_artist"));
    }

    private static List<String> placementViolations(String name, String code) {
        List<String> violations = new ArrayList<>(PLACEMENT_CALL.matcher(code).results()
                .filter(m -> !name.equals(SYNC) || !freshCreatedReceiver(code, m.start()))
                .map(m -> "금지 위치 변경 " + m.group().strip()).distinct().toList());
        if (name.equals(SYNC) && reassignsCreated(code)) {
            violations.add("금지 위치 변경 created 재사용");
        }
        return violations;
    }

    private static boolean freshCreatedReceiver(String code, int start) {
        return CREATED_RECEIVER.matcher(code).region(0, start).find()
                && !reassignsCreated(code.substring(0, start));
    }

    private static boolean reassignsCreated(String code) {
        int from = 0;
        while (true) {
            int at = code.indexOf("created", from);
            if (at < 0) return false;
            int eq = at + "created".length();
            while (eq < code.length() && Character.isWhitespace(code.charAt(eq))) eq++;
            if (eq < code.length() && code.charAt(eq) == '='
                    && (eq + 1 >= code.length() || code.charAt(eq + 1) != '=')) {
                int value = eq + 1;
                while (value < code.length() && Character.isWhitespace(code.charAt(value))) value++;
                if (!code.startsWith("newMedia", value)) return true;
            }
            from = at + "created".length();
        }
    }

    static List<String> migrationViolations(String sql) {
        return migrationRisks(sql);
    }

    @Test
    void disabledInTestProfileRunnerStillFailsTheSourceScan() {
        assertThat(entryPointViolations("guard/FakeRunner", """
                @Component @Profile("!test") class FakeRunner {
                    private final MediaService media;
                    @EventListener(ApplicationReadyEvent.class)
                    void run() {
                        media.reclassifyStoredTabs();
                        media.classifyInitializedSubsections();
                        media.promoteThumbnailShorts();
                    }
                }
                """)).contains("새 시작·스케줄 경로가 영상을 다룹니다", "금지 메서드 reclassifyStoredTabs",
                "금지 메서드 classifyInitializedSubsections", "금지 메서드 promoteThumbnailShorts");
    }

    @ParameterizedTest
    @ValueSource(strings = {"@Scheduled", "@PostConstruct", "@EventListener(ApplicationStartedEvent.class)",
            "@EventListener(ContextRefreshedEvent.class)", "implements ApplicationRunner",
            "implements CommandLineRunner", "implements SmartInitializingSingleton", "implements InitializingBean",
            "@Bean ApplicationRunner mediaRunner()", "@Bean CommandLineRunner mediaRunner()",
            "@EventListener(ApplicationPreparedEvent.class)", "@EventListener(ContextStartedEvent.class)",
            "@org.springframework.scheduling.annotation.Scheduled"})
    void detectsStartupAndScheduledForms(String entryPoint) {
        assertThat(entryPointViolations("guard/Probe", "class Probe " + entryPoint + " { Media row; }"))
                .contains("새 시작·스케줄 경로가 영상을 다룹니다");
    }

    @Test
    void webServerInitializedWriterIsCaughtWithoutFlaggingReadOnlyWarmup() {
        assertThat(entryPointViolations("config/StartupWarmup", """
                class StartupWarmup {
                    MediaService media;
                    @EventListener
                    void onWebServerReady(WebServerInitializedEvent event) { media.warmCatalog(); }
                }
                """)).isEmpty();
        assertThat(entryPointViolations("guard/Probe", """
                class Probe {
                    MediaService media;
                    @EventListener
                    void onWebServerReady(WebServerInitializedEvent event) { media.reclassifyStoredTabs(); }
                }
                """)).contains("새 시작·스케줄 경로가 영상을 다룹니다", "금지 메서드 reclassifyStoredTabs");
        assertThat(entryPointViolations("guard/Probe", """
                class Probe {
                    MediaRepository mediaRepository;
                    @EventListener
                    void onReady(WebServerInitializedEvent event) { row.setTab(tab); }
                }
                """)).contains("금지 위치 변경 setTab(");
    }

    @Test
    void scheduledRelocationAndSetterAreBothForbidden() {
        assertThat(entryPointViolations("guard/Probe", """
                class Probe {
                    MediaRepository mediaRepository;
                    @Scheduled void run() { mediaRepository.relocate(a, b, c, d); row.setTab(tab); }
                }
                """)).contains("금지 토큰 relocate", "금지 위치 변경 setTab(");
    }

    @Test
    void syncSetterMustTargetFreshlyConstructedRow() {
        String existing = "@Scheduled void run() { existing.setSubsection(sub); }";
        assertThat(entryPointViolations(SYNC, existing)).contains("금지 위치 변경 setSubsection(");
        assertThat(callerViolations(SYNC, javaSource(existing))).contains("금지 위치 변경 setSubsection(");
        assertThat(entryPointViolations(SYNC, """
                @Scheduled void run() {
                    Media created = newMedia(video, official, tab);
                    created.setTab(tab);
                    created.setSubsection(sub);
                    created.setArtists(cast);
                }
                """)).isEmpty();
        assertThat(entryPointViolations(SYNC, "@Scheduled void run() { Media created = existing; created.setTab(tab); }"))
                .contains("금지 위치 변경 setTab(");
        assertThat(entryPointViolations(SYNC, """
                @Scheduled void run() {
                    Media created = newMedia(video, official, tab);
                    created.setSubsection(sub);
                    created = existing;
                    created.setSubsection(other);
                }
                """)).contains("금지 위치 변경 created 재사용", "금지 위치 변경 setSubsection(");
    }

    @Test
    void codeTokensIgnoreCommentsAndLiteralsButSqlStillCounts() {
        String source = """
                @Scheduled void run() {
                    // Media row; row.setTab(x);
                    /* relocate( */
                    String slash = "http://example \\"row.setTab(x)\\"";
                    char quote = '"';
                    String s = "MediaService assignTabs(x)";
                    String block = \"""
                            relocate(
                            setTab(
                            \""";
                }
                """.replace("\n", "\r\n");
        assertThat(entryPointViolations("guard/Probe", source)).isEmpty();
        assertThat(callerViolations("guard/Probe", javaSource(source))).isEmpty();
        assertThat(entryPointViolations("guard/Probe",
                "@Scheduled void run() { String sql = \"update media set tab = null\"; }"))
                .contains("새 시작·스케줄 경로가 영상을 다룹니다", "금지 SQL update media");
        assertThat(entryPointViolations("guard/Probe",
                "@Scheduled void run() { String sql = \"update \" + \"media set tab = null\"; }"))
                .contains("금지 SQL update media");
        assertThat(callerViolations("guard/Probe", javaSource("void x() { setTabs(1); relocateX(); }"))).isEmpty();
    }

    @Test
    void unapprovedCallerCannotUseAdminWritesOrCastSql() {
        assertThat(callerViolations("controller/Probe", javaSource("""
                void move() { media.assignTabs(ids, tab); }
                void add() { media.registerMedia(tab, form); }
                void cast() { jdbc.update("DELETE FROM media_artist WHERE media_id = ?"); }
                """))).containsExactly("허용되지 않은 호출자: assignTabs", "허용되지 않은 호출자: registerMedia",
                "허용되지 않은 호출자: media_artist 쓰기 SQL");
        assertThat(sqlWriteViolations("controller/Probe",
                javaSource("void hide() { jdbc.update(\"UPDATE media SET subsection = NULL\"); }")))
                .containsExactly("허용되지 않은 영상 SQL 쓰기");
        assertThat(sqlWriteViolations("controller/Probe",
                javaSource("void hide() { jdbc.update(\"DELETE m FROM media m JOIN other o ON m.id = o.id\"); }")))
                .containsExactly("허용되지 않은 영상 SQL 쓰기");
    }

    @Test
    void mediaServiceWriteFreezeDetectsANewPublicMutator() {
        assertThat(mediaServiceWriteMethods("""
                public class MediaService {
                    public void addMedia() { entity.setTab(tab); }
                    public void registerMedia() { addMedia(); }
                    public boolean updateDetails() { media.setSubsection(sub); }
                    public boolean assignTabs() { row.setTab(tab); }
                    public void warmCatalog() { listAll(); }
                }
                """)).containsExactlyInAnyOrder("addMedia", "registerMedia", "updateDetails", "assignTabs");
        assertThat(mediaServiceWriteMethods("""
                public class MediaService {
                    public void addMedia() { entity.setTab(tab); }
                    public void registerMedia() { addMedia(); }
                    public boolean updateDetails() { media.setSubsection(sub); }
                    public boolean assignTabs() { row.setTab(tab); }
                    public void reclassifyStoredTabs() { row.setTab(tab); }
                }
                """)).contains("reclassifyStoredTabs");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "UPDATE media SET subsection = NULL WHERE media_id = 1",
            "UPDATE media AS m SET m.tab = 'mv'",
            "UPDATE LOW_PRIORITY IGNORE media SET tab = 'mv'",
            "UPDATE mydb.media SET subsection = NULL",
            "update `media` m join other o on m.id = o.id set m.subsection = null",
            "UPDATE other o JOIN media m ON m.id = o.id SET m.subsection = NULL",
            "UPDATE media m JOIN other o SET m.tab = 'mv'",
            "UPDATE other o, media_artist ma SET ma.artist_id = 1",
            "DELETE FROM media_artist WHERE media_id = 1",
            "DELETE FROM media m WHERE id = 1",
            "DELETE m FROM media m JOIN other o ON m.id = o.id",
            "INSERT INTO media_artist VALUES (1, 2)",
            "INSERT IGNORE INTO media_artist VALUES (1, 2)",
            "INSERT INTO media (tab) SELECT tab FROM other",
            "INSERT INTO media (id) VALUES (1) ON DUPLICATE KEY UPDATE subsection = NULL",
            "REPLACE INTO media VALUES (1)",
            "TRUNCATE TABLE media",
            "UPDATE /* target */ media SET tab = 'new'",
            "/*!50000 UPDATE media SET tab = 'new' */",
            "ALTER TABLE media DROP COLUMN subsection",
            "ALTER TABLE media MODIFY COLUMN tab VARCHAR(8)",
            "ALTER TABLE media CHANGE COLUMN subsection sub VARCHAR(8)",
            "DROP TABLE media",
            "RENAME TABLE media TO media_old",
            "CREATE TRIGGER t BEFORE UPDATE ON media FOR EACH ROW SET NEW.tab = 'mv'",
            "CREATE PROCEDURE p() BEGIN UPDATE media SET tab = 'mv'; END",
            "PREPARE stmt FROM 'UPDATE media SET tab = 1'",
            "EXECUTE IMMEDIATE 'DELETE FROM media'"})
    void disallowsMigrationWrites(String sql) {
        assertThat(migrationViolations(sql)).isNotEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "UPDATE media_nav_tab SET label = 'Other'",
            "INSERT INTO media_removal VALUES (1)",
            "UPDATE media_cast_backfill_state SET run_id = 1",
            "UPDATE media_external_review SET retry_at = NOW()",
            "CREATE TABLE IF NOT EXISTS foo (id INT)",
            "ALTER TABLE media ADD COLUMN IF NOT EXISTS x INT",
            "INSERT INTO archive SELECT id FROM media",
            "-- UPDATE media SET subsection = NULL\r\nSELECT 1",
            "/* UPDATE media SET subsection = NULL */ SELECT 1",
            "INSERT INTO notes VALUES ('UPDATE media SET subsection = NULL')"})
    void allowsUnrelatedMigrationStatements(String sql) {
        assertThat(migrationViolations(sql)).isEmpty();
    }

    @Test
    void migrationVersionGateUsesNumbersAndIgnoresOlderFiles() {
        assertThat(guardedMigration("V202612201200__youtube_quota_state.sql", GUARDED_FROM)).isTrue();
        assertThat(guardedMigration("V209912312359__guard_probe.sql", GUARDED_FROM)).isTrue();
        assertThat(guardedMigration("V202612201199__older.sql", GUARDED_FROM)).isFalse();
        assertThat(guardedMigration("V9__legacy.sql", GUARDED_FROM)).isFalse();
        assertThat(Long.parseLong("202612201200") > Long.parseLong("99999999999")).isTrue();
    }

    @Test
    void scannerKeepsCommentAndLiteralBoundaries() {
        var source = javaSource("""
                class Probe {
                    // "not a string
                    String url = "http://x";
                    String escaped = "a\\"b";
                    char q = '"';
                    String block = \"""
                            // still a string
                            "quoted"
                            \""";
                }
                """);
        assertThat(source.code()).doesNotContain("http://x", "still a string");
        assertThat(source.literals()).anyMatch(literal -> literal.contains("http://x"));
        assertThat(source.literals()).anyMatch(literal -> literal.contains("still a string"));
    }

    private record CallerRule(String token, Pattern pattern, Map<String, String> allowed) {
        boolean usedBy(JavaSource source) {
            if (pattern != null) return pattern.matcher(source.code()).find();
            return source.literals().stream().flatMap(sql -> sqlWrites(sql).stream())
                    .anyMatch(write -> write.table().equals("media_artist"));
        }
    }

    private static CallerRule call(String token, Map<String, String> allowed) {
        return new CallerRule(token, Pattern.compile("\\b" + token + "\\s*\\(|::\\s*" + token + "\\b"), allowed);
    }

    private static List<Path> files(Path directory, String suffix) throws IOException {
        assertThat(Files.isDirectory(directory))
                .as("Gradle 테스트는 프로젝트 루트에서 실행해야 합니다. 디렉터리가 없습니다: %s", directory)
                .isTrue();
        try (var paths = Files.walk(directory)) {
            var found = paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(suffix)).sorted().toList();
            assertThat(found).as("스캔할 %s 파일이 없습니다: %s", suffix, directory).isNotEmpty();
            return found;
        }
    }

    private static Path findRoot() {
        Path current = Path.of("").toAbsolutePath();
        for (int i = 0; i < 8 && current != null; i++) {
            if (Files.isDirectory(current.resolve("src/main/java"))
                    && Files.isDirectory(current.resolve("src/main/resources/db/migration"))) {
                return current;
            }
            current = current.getParent();
        }
        throw new IllegalStateException("프로젝트 루트를 찾지 못했습니다. src/main/java 와 마이그레이션 디렉터리가 필요합니다.");
    }

    private static String sourceName(Path file) {
        String path = JAVA_ROOT.relativize(file).toString().replace('\\', '/');
        path = path.startsWith(PROJECT_PACKAGE) ? path.substring(PROJECT_PACKAGE.length()) : "/" + path;
        return path.substring(0, path.length() - ".java".length());
    }

    private static String read(Path file) throws IOException {
        return Files.readString(file, StandardCharsets.UTF_8);
    }

    private static int matchingBrace(String code, int open) {
        int depth = 0;
        for (int i = open; i < code.length(); i++) {
            char ch = code.charAt(i);
            if (ch == '{') depth++;
            else if (ch == '}') {
                depth--;
                if (depth == 0) return i;
            }
        }
        return -1;
    }
}
