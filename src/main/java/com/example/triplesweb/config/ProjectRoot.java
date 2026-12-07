package com.example.triplesweb.config;

import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * 인텔리제이 실행의 작업 디렉터리가 모듈 출력 폴더여도 프로젝트 루트의 파일을 찾는다.
 * {@code bootRun}은 루트에서 시작하지만, 메인 클래스 실행은 그렇지 않을 수 있다.
 */
public final class ProjectRoot {
    private ProjectRoot() {}

    /** 설정된 경로가 상대 경로이고 작업 디렉터리에 없으면 프로젝트 루트 기준으로 다시 찾는다. */
    public static Path locate(String configured, Path... starts) {
        if (configured == null || configured.isBlank()) return null;
        Path given;
        try {
            given = Path.of(configured);
        } catch (Exception ex) {
            return null;
        }
        if (Files.isRegularFile(given)) return given.toAbsolutePath().normalize();
        if (given.isAbsolute()) return null;
        if (starts == null) return null;
        for (Path start : starts) {
            Path root = findFrom(start);
            if (root == null) continue;
            Path candidate = root.resolve(given).normalize();
            if (Files.isRegularFile(candidate)) return candidate;
        }
        return null;
    }

    public static Path findFrom(Path start) {
        if (start == null) return null;
        Path cursor;
        try {
            cursor = start.toAbsolutePath().normalize();
        } catch (Exception ex) {
            return null;
        }
        if (Files.isRegularFile(cursor)) cursor = cursor.getParent();
        while (cursor != null) {
            if (Files.isRegularFile(cursor.resolve("settings.gradle"))
                    || Files.isRegularFile(cursor.resolve("build.gradle"))) {
                return cursor;
            }
            cursor = cursor.getParent();
        }
        return null;
    }

    public static Path[] searchStarts() {
        List<Path> starts = new ArrayList<>();
        starts.add(Path.of(System.getProperty("user.dir", ".")));
        Path code = codeSource();
        if (code != null) starts.add(code);
        return starts.toArray(Path[]::new);
    }

    private static Path codeSource() {
        try {
            var source = ProjectRoot.class.getProtectionDomain().getCodeSource();
            if (source == null || source.getLocation() == null) return null;
            URI uri = source.getLocation().toURI();
            if (!"file".equalsIgnoreCase(uri.getScheme())) return null;
            return Path.of(uri);
        } catch (Exception ex) {
            return null;
        }
    }
}
