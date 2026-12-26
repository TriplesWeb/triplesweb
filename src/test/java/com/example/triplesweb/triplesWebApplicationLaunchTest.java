package com.example.triplesweb;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.context.TestConfiguration;

import java.net.URI;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class triplesWebApplicationLaunchTest {
    @TempDir
    Path directory;

    @TestConfiguration(proxyBeanMethods = false)
    static class Probe {}

    @Test
    void intellijMainClassUsesTheLocalProfile() {
        URI classes = URI.create("file:/work/triplesweb/out/production/classes/");

        assertThat(triplesWebApplication.localProfileFor(classes, null, null, null, null)).isEqualTo("local");
        assertThat(triplesWebApplication.ideClasses(classes)).isTrue();
    }

    @Test
    void packagedWarDoesNotForceTheLocalProfile() {
        assertThat(triplesWebApplication.localProfileFor(
                URI.create("jar:nested:/app/app.war/!BOOT-INF/classes/!/"), null, null, null, null)).isNull();
        assertThat(triplesWebApplication.localProfileFor(
                URI.create("file:/app/app.war"), null, null, null, null)).isNull();
    }

    @Test
    void explicitProfileStaysInPlace() {
        URI classes = URI.create("file:/work/triplesweb/build/classes/java/main/");

        assertThat(triplesWebApplication.localProfileFor(classes, "production", null, null, null)).isNull();
        assertThat(triplesWebApplication.localProfileFor(classes, null, "test", null, null)).isNull();
        assertThat(triplesWebApplication.localProfileFor(classes, null, null, "local", null)).isNull();
    }

    @Test
    void localDefaultFromTheMainClassLoadsTheLocalCatalogSettings() throws Exception {
        String previous = System.getProperty("spring.profiles.default");
        System.setProperty("spring.profiles.default", "local");
        try {
            SpringApplication application = new SpringApplication(Probe.class);
            application.setWebApplicationType(WebApplicationType.NONE);
            application.setDefaultProperties(Map.of(
                    "app.dotenv.path", directory.resolve("missing.env").toString(),
                    "spring.main.banner-mode", "off",
                    "spring.devtools.restart.enabled", "false"));
            try (var context = application.run("--app.dotenv.enabled=true")) {
                assertThat(context.getEnvironment().getDefaultProfiles()).contains("local");
                assertThat(context.getEnvironment().getProperty("warmup.enabled")).isEqualTo("false");
            }
        } finally {
            if (previous == null) System.clearProperty("spring.profiles.default");
            else System.setProperty("spring.profiles.default", previous);
        }
    }
}
