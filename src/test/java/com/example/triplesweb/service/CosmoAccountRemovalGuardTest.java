package com.example.triplesweb.service;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

class CosmoAccountRemovalGuardTest {
    @Test
    void mainSourcesContainNoCosmoAccountAuthAndPublicCallsHaveOneEntryPoint() throws Exception {
        try (var paths = Files.walk(Path.of("src/main"))) {
            for (Path path : paths.filter(Files::isRegularFile).toList()) {
                String name = path.getFileName().toString();
                if (List.of(".java", ".js", ".json", ".mustache", ".properties", ".sql", ".css", ".yml").stream()
                        .noneMatch(name::endsWith)) continue;
                String source = Files.readString(path).toLowerCase(Locale.ROOT);
                assertThat(source).as(path.toString()).doesNotContain("auth.privy.io", "login-by-privy",
                        "refresh-access-token", "x-cosmo-encrypted", "okhttp/");
                if (name.equals("CosmoPublicApi.java") || source.contains("api.cosmo.fans")
                        || source.contains("/bff/v3/")) {
                    assertThat(name).as(path.toString()).isEqualTo("CosmoPublicApi.java");
                    assertThat(source).as(path.toString()).doesNotContain("authorization", "bearer", "setheader");
                }
            }
        }
    }
}
