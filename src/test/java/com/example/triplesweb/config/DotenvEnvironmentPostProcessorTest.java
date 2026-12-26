package com.example.triplesweb.config;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.*;

class DotenvEnvironmentPostProcessorTest {
    @TempDir Path directory;

    private StandardEnvironment environment(String content, Map<String, Object> external) throws Exception {
        Path dotenv = directory.resolve(".env");
        Files.writeString(dotenv, content);
        StandardEnvironment environment = isolatedEnvironment(external);
        environment.getPropertySources().addFirst(new MapPropertySource("testOptions",
                Map.of("app.dotenv.path", dotenv.toString(), "app.dotenv.enabled", true)));
        return environment;
    }

    private StandardEnvironment isolatedEnvironment(Map<String, Object> external) {
        StandardEnvironment environment = new StandardEnvironment();
        environment.getPropertySources().replace("systemEnvironment",
                new SystemEnvironmentPropertySource("systemEnvironment", external));
        return environment;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class Probe {}

    @Test
    void springApplicationDiscoversLoaderBeforeConfigDataWithoutGradle() throws Exception {
        Path file = directory.resolve(".env");
        Files.writeString(file, """
                MYSQL_HOST=127.0.0.1
                MYSQL_PORT=13306
                MYSQL_DATABASE=ide_probe
                MYSQL_USER=developer
                MYSQL_PASSWORD='quoted # sample'
                SPRING_PROFILES_ACTIVE=local
                """);
        SpringApplication application = new SpringApplication(Probe.class);
        application.setEnvironment(isolatedEnvironment(Map.of()));
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setDefaultProperties(Map.of("app.dotenv.path", file.toString(),
                "spring.main.banner-mode", "off"));
        try (var context = application.run("--app.dotenv.enabled=true")) {
            assertThat(context.getEnvironment().getProperty("spring.datasource.url"))
                    .isEqualTo("jdbc:mariadb://127.0.0.1:13306/ide_probe?useSSL=false");
            assertThat(context.getEnvironment().getProperty("spring.datasource.password"))
                    .isEqualTo("quoted # sample");
            assertThat(context.getEnvironment().getActiveProfiles()).contains("local");
        }
    }

    @Test
    void nativeMainLoadsComposeDatabaseSettingsAndQuotedValues() throws Exception {
        var env = environment("""
                MYSQL_HOST=100.64.0.1
                MYSQL_PORT=3306
                MYSQL_DATABASE=triples
                MYSQL_USER='developer'
                MYSQL_PASSWORD="sample # password=1"
                COSMO_CREDENTIALS_FILE=C:\\project\\credentials.json
                """, Map.of());
        new DotenvEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());
        assertThat(env.getProperty("spring.datasource.url"))
                .isEqualTo("jdbc:mariadb://100.64.0.1:3306/triples?useSSL=false");
        assertThat(env.getProperty("spring.datasource.username")).isEqualTo("developer");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("sample # password=1");
        assertThat(env.getProperty("cosmo.credentials.file")).isEqualTo("C:\\project\\credentials.json");
        assertThat(env.getProperty("spring.profiles.default")).isEqualTo("local");
    }

    @Test
    void explicitDatasourceAndExternalEnvironmentOverrideDotenv() throws Exception {
        var env = environment("""
                MYSQL_DATABASE=ignored
                MYSQL_PASSWORD=ignored
                SPRING_DATASOURCE_URL=jdbc:mariadb://dotenv/db
                SPRING_DATASOURCE_PASSWORD=dotenv
                SPRING_PROFILES_ACTIVE=local
                """, Map.of("SPRING_DATASOURCE_URL", "jdbc:mariadb://configured/db",
                "SPRING_DATASOURCE_PASSWORD", "external", "SPRING_PROFILES_ACTIVE", "production"));
        new DotenvEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());
        assertThat(env.getProperty("spring.datasource.url")).isEqualTo("jdbc:mariadb://configured/db");
        assertThat(env.getProperty("spring.datasource.password")).isEqualTo("external");
        assertThat(env.getProperty("spring.profiles.active")).isEqualTo("production");
    }

    @Test
    void workingDirectoryBelowTheProjectStillLoadsTheRootDotenv() throws Exception {
        Path root = directory.resolve("repo");
        Path out = root.resolve("out/production");
        Files.createDirectories(out);
        Files.writeString(root.resolve("settings.gradle"), "");
        String filename = "working-directory-probe.env";
        Files.writeString(root.resolve(filename), """
                MYSQL_HOST=10.1.2.3
                MYSQL_PORT=3306
                MYSQL_DATABASE=triples
                MYSQL_USER=developer
                MYSQL_PASSWORD=secret
                """);
        String previous = System.getProperty("user.dir");
        System.setProperty("user.dir", out.toString());
        try {
            var env = isolatedEnvironment(Map.of("APP_DOTENV_PATH", filename));
            env.getPropertySources().addFirst(new MapPropertySource("testOptions",
                    Map.of("app.dotenv.enabled", true)));
            new DotenvEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());
            assertThat(env.getProperty("spring.datasource.url"))
                    .isEqualTo("jdbc:mariadb://10.1.2.3:3306/triples?useSSL=false");
            assertThat(env.getDefaultProfiles()).contains("local");
        } finally {
            System.setProperty("user.dir", previous);
        }
    }

    @Test
    void ideaLaunchWithoutActiveProfileStillUsesLocalProfile() throws Exception {
        Path file = directory.resolve(".env");
        Files.writeString(file, """
                MYSQL_HOST=127.0.0.1
                MYSQL_PORT=13306
                MYSQL_DATABASE=ide_probe
                MYSQL_USER=developer
                MYSQL_PASSWORD=secret
                """);
        SpringApplication application = new SpringApplication(Probe.class);
        application.setEnvironment(isolatedEnvironment(Map.of()));
        application.setWebApplicationType(WebApplicationType.NONE);
        application.setDefaultProperties(Map.of("app.dotenv.path", file.toString(),
                "spring.main.banner-mode", "off",
                "spring.devtools.restart.enabled", "false"));
        try (var context = application.run("--app.dotenv.enabled=true")) {
            assertThat(context.getEnvironment().getProperty("spring.session.store-type")).isEqualTo("memory");
            assertThat(context.getEnvironment().getProperty("warmup.enabled")).isEqualTo("false");
        }
    }

    @Test
    void gradleTestDisablesDotenvEvenWhenTheFileExists() throws Exception {
        Path file = directory.resolve(".env");
        Files.writeString(file, "APP_DOTENV_PROBE=loaded");
        var env = isolatedEnvironment(Map.of());
        env.getPropertySources().addFirst(new MapPropertySource("testOptions",
                Map.of("app.dotenv.path", file.toString())));
        new DotenvEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());
        assertThat(env.getPropertySources().contains("projectDotenv")).isFalse();
    }

    @Test
    void missingDotenvDoesNotChangeServerSettingsOrProfiles() {
        var env = new StandardEnvironment();
        env.getPropertySources().addFirst(new MapPropertySource("testOptions",
                Map.of("app.dotenv.path", directory.resolve("missing").toString(), "app.dotenv.enabled", true)));
        new DotenvEnvironmentPostProcessor().postProcessEnvironment(env, new SpringApplication());
        assertThat(env.getPropertySources().contains("projectDotenv")).isFalse();
        assertThat(env.getPropertySources().contains("projectDotenvDefaults")).isFalse();
    }

    @Test
    void parserPreservesPasswordsWindowsPathsAndHandlesBomExportAndComments() {
        var values = DotenvEnvironmentPostProcessor.parse(List.of(
                "\uFEFF# utf8", "export MYSQL_USER=developer # comment",
                "PASSWORD='pass # word=2'", "EMPTY=", "PATH=C:\\work\\key", "HASH=pass#word",
                "CHEMISTRY_ADMIN_PASSWORD=$$2y$$10$$abc"));
        assertThat(values).containsEntry("MYSQL_USER", "developer")
                .containsEntry("PASSWORD", "pass # word=2").containsEntry("EMPTY", "")
                .containsEntry("PATH", "C:\\work\\key").containsEntry("HASH", "pass#word")
                .containsEntry("CHEMISTRY_ADMIN_PASSWORD", "$2y$10$abc");
        assertThatThrownBy(() -> DotenvEnvironmentPostProcessor.parse(List.of("PASSWORD='not-closed")))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("1번째")
                .hasMessageNotContaining("not-closed");
    }
}
