package com.example.triplesweb.docs;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class AgentsInstructionsSizeTest {
    private static final long MAX_BYTES = 30_000;
    private static final int MAX_PARENT_LEVELS = 4;

    @Test
    void keepsProjectInstructionsWithinSizeLimitAndPreservesRequiredReferences() throws IOException {
        Path instructions = findInstructions();
        long size = Files.size(instructions);

        assertThat(size)
                .as("AGENTS.md 크기 %d바이트, 한도 30,000바이트. "
                        + "Codex는 32,768바이트 이후를 잘라 읽으므로 기능 명세는 docs/로 옮기세요.", size)
                .isLessThanOrEqualTo(MAX_BYTES);
        assertThat(Files.readString(instructions))
                .as("AGENTS.md의 필수 규칙과 문서 경로")
                .contains("기존 영상의 탭 분류·출연 불가침 규칙", "`main` 머지 규칙", "docs/MEDIA_RULES.md");
        assertThat(instructions.resolveSibling("docs/MEDIA_RULES.md")).isRegularFile();
    }

    private static Path findInstructions() {
        Path directory = Path.of("AGENTS.md").toAbsolutePath().getParent();
        for (int level = 0; level <= MAX_PARENT_LEVELS && directory != null; level++) {
            Path instructions = directory.resolve("AGENTS.md");
            if (Files.isRegularFile(instructions)) {
                return instructions;
            }
            directory = directory.getParent();
        }
        throw new AssertionError("현재 작업 폴더와 상위 4단계에서 AGENTS.md를 찾을 수 없습니다.");
    }
}
