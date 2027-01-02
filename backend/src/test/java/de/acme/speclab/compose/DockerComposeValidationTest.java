package de.acme.speclab.compose;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlMapFactoryBean;
import org.springframework.core.io.FileSystemResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

// Structure checks on the deployment files. Surefire runs in backend/, so the repository root is "..".
class DockerComposeValidationTest {

    private static final Path ROOT = Path.of("..");

    @SuppressWarnings("unchecked")
    private static Map<String, Object> compose() {
        YamlMapFactoryBean yaml = new YamlMapFactoryBean();
        yaml.setResources(new FileSystemResource(ROOT.resolve("docker-compose.yml")));
        return yaml.getObject();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> service(String name) {
        return (Map<String, Object>) ((Map<String, Object>) compose().get("services")).get(name);
    }

    @SuppressWarnings("unchecked")
    private static List<String> asStrings(Object value) {
        return ((List<Object>) value).stream().map(String::valueOf).toList();
    }

    @Test
    void everyServiceRestartsUnlessStopped() {
        Map<String, Object> services = (Map<String, Object>) compose().get("services");
        assertThat(services.keySet()).containsExactlyInAnyOrder("db", "backend", "frontend");
        services.keySet().forEach(name ->
            assertThat(service(name).get("restart")).as(name).isEqualTo("unless-stopped"));
    }

    @Test
    void postgresDataLivesInANamedVolume() {
        assertThat(asStrings(service("db").get("volumes")))
            .contains("postgres_data:/var/lib/postgresql/data");
        assertThat((Map<String, Object>) compose().get("volumes")).containsKey("postgres_data");
    }

    @Test
    void backendIsReachableOnlyThroughTheNetwork() {
        assertThat(service("backend")).doesNotContainKey("ports");
        assertThat(asStrings(service("backend").get("expose"))).containsExactly("8080");
    }

    @Test
    void frontendIsTheOnlyApplicationIngressAndStaysOnLoopback() {
        // Nur Loopback: die Demo-Zugangsdaten (golden-path) sind öffentlich bekannt und dürfen nicht im LAN erreichbar sein.
        assertThat(asStrings(service("frontend").get("ports"))).containsExactly("127.0.0.1:8081:80");
    }

    @Test
    void frontendStartsOnlyAfterBackendIsHealthy() {
        Map<String, Object> dependsOn = (Map<String, Object>) service("frontend").get("depends_on");
        assertThat(((Map<String, Object>) dependsOn.get("backend")).get("condition")).isEqualTo("service_healthy");
    }

    @Test
    void backendHealthcheckUsesReadinessProbe() {
        Map<String, Object> healthcheck = (Map<String, Object>) service("backend").get("healthcheck");
        assertThat(String.join(" ", asStrings(healthcheck.get("test"))))
            .contains("http://localhost:8080/actuator/health/readiness");
    }

    @Test
    void databaseHealthcheckUsesPgIsReady() {
        Map<String, Object> healthcheck = (Map<String, Object>) service("db").get("healthcheck");
        // $$ escapes compose interpolation: the container's own env vars decide user and database.
        assertThat(String.join(" ", asStrings(healthcheck.get("test")))).contains("pg_isready -U \"$${POSTGRES_USER}\"");
    }

    @Test
    void databaseCredentialsComeFromRequiredEnvironmentVariables() {
        Map<String, Object> dbEnv = (Map<String, Object>) service("db").get("environment");
        assertThat(String.valueOf(dbEnv.get("POSTGRES_USER"))).startsWith("${SPECLAB_DB_USER:?");
        assertThat(String.valueOf(dbEnv.get("POSTGRES_PASSWORD"))).startsWith("${SPECLAB_DB_PASSWORD:?");
        assertThat(String.valueOf(dbEnv.get("POSTGRES_DB"))).isEqualTo("${SPECLAB_DB_NAME:-speclab}");
        Map<String, Object> backendEnv = (Map<String, Object>) service("backend").get("environment");
        assertThat(String.valueOf(backendEnv.get("SPECLAB_DB_USER"))).startsWith("${SPECLAB_DB_USER:?");
        assertThat(String.valueOf(backendEnv.get("SPECLAB_DB_PASSWORD"))).startsWith("${SPECLAB_DB_PASSWORD:?");
    }

    @Test
    void optionalBackendSettingsArePassedOnlyWhenSet() {
        // A key without a value is passed through only if it is set; "${X:-}" would pass an empty string,
        // and an empty OAuth client id or boolean stops the backend at startup.
        Map<String, Object> env = (Map<String, Object>) service("backend").get("environment");
        for (String key : List.of(
                "SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_COMPANY_CLIENT_ID",
                "SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_COMPANY_CLIENT_SECRET",
                "SPRING_SECURITY_OAUTH2_CLIENT_REGISTRATION_COMPANY_SCOPE",
                "SPRING_SECURITY_OAUTH2_CLIENT_PROVIDER_COMPANY_ISSUER_URI",
                "SPECLAB_AUTH_LOCAL_LOGIN_ENABLED", "SPECLAB_AUTH_LINK_SSO_BY_USERNAME", "SPECLAB_SECRET_KEY",
                "SPECLAB_JIRA_ENABLED", "SPECLAB_WORKFLOW_AUTO_APPROVE", "SPECLAB_OTLP_TRACES_ENABLED")) {
            assertThat(env).as(key).containsKey(key);
            assertThat(env.get(key)).as(key).isIn(null, "");
        }
    }

    @Test
    void productionPassesTheAiProviderOfItsTemplate() throws Exception {
        // env-prod.example selects the gateway; without these keys the backend falls back to anthropic and stops.
        assertThat(Files.readString(ROOT.resolve("compose.prod.yml")))
            .contains("      SPECLAB_AI_PROVIDER:\n").contains("      SPECLAB_AI_MODEL:\n");
        assertThat(Files.readString(ROOT.resolve("env-prod.example")))
            .contains("SPECLAB_AI_PROVIDER=gateway").contains("SPECLAB_AI_MODEL=gruendlich");
    }

    @Test
    void envTemplatesHaveNoCommentBehindAnEmptyValue() throws Exception {
        // Compose reads "KEY=   # note" as the value "# note", e.g. as the name of a bootstrap admin.
        for (String file : List.of(".env.example", "env-prod.example")) {
            assertThat(Files.readAllLines(ROOT.resolve(file))).as(file)
                .noneMatch(line -> line.matches("[A-Z_]+=\\s+#.*"));
        }
    }

    @Test
    void composeFileHasNoHardcodedDatabaseCredentials() throws Exception {
        String raw = Files.readString(ROOT.resolve("docker-compose.yml"));
        assertThat(raw).doesNotContain("POSTGRES_USER: speclab").doesNotContain("POSTGRES_PASSWORD: speclab");
    }

    @Test
    void applicationYamlResolvesDbCredentialsFromEnvironment() throws Exception {
        String yml = Files.readString(ROOT.resolve("backend/src/main/resources/application.yml"));
        assertThat(yml)
            .contains("username: ${SPECLAB_DB_USER:speclab}")
            .contains("password: ${SPECLAB_DB_PASSWORD}")
            .doesNotContain("SPECLAB_DB_PASSWORD:speclab");
    }

    @Test
    void envExampleTemplateListsTheRequiredVariables() throws Exception {
        String example = Files.readString(ROOT.resolve(".env.example"));
        assertThat(example).contains("SPECLAB_DB_USER=").contains("SPECLAB_DB_PASSWORD=");
    }

    @Test
    void nginxSetsSecurityHeadersAlsoForImmutableAssets() throws Exception {
        String nginx = Files.readString(ROOT.resolve("frontend/nginx.conf"));
        assertThat(nginx)
            .contains("add_header X-Frame-Options \"SAMEORIGIN\" always;")
            .contains("add_header X-Content-Type-Options \"nosniff\" always;")
            .contains("add_header Referrer-Policy \"strict-origin-when-cross-origin\" always;")
            .contains("location /assets/")
            .contains("Cache-Control \"public, max-age=31536000, immutable\"")
            .contains("proxy_buffering off;")
            .contains("try_files $uri /index.html;");
        // add_header inside a location replaces the server-level headers, so the asset block repeats them.
        assertThat(nginx.split("X-Frame-Options", -1)).hasSize(3); // two occurrences: server block and assets block
    }

    @Test
    void actuatorStaysInternalAndIsNotServedAsAppFallback() throws Exception {
        // Without this block the SPA fallback would answer /actuator/* with index.html and status 200.
        assertThat(Files.readString(ROOT.resolve("frontend/nginx.conf")))
            .contains("location /actuator/ {\n    return 404;\n  }");
    }
}
