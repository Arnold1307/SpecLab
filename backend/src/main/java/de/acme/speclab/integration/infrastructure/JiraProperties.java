package de.acme.speclab.integration.infrastructure;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.net.URI;
import java.time.Duration;
import java.util.Map;

/**
 * Settings for the Jira Cloud adapter. Disabled by default; the local ticket adapter serves tickets until then.
 * When enabled, the API token must come from the environment and is never logged.
 */
@ConfigurationProperties("speclab.jira")
public record JiraProperties(boolean enabled, URI baseUrl, String email, String apiToken, String projectKey,
                             Duration pollInterval, Map<String, String> statusTransitions) {

    private static final Duration DEFAULT_POLL_INTERVAL = Duration.ofSeconds(60);

    public JiraProperties {
        pollInterval = pollInterval == null ? DEFAULT_POLL_INTERVAL : pollInterval;
        statusTransitions = statusTransitions == null ? Map.of() : Map.copyOf(statusTransitions);
        if (enabled) {
            if (baseUrl == null) throw missing("SPECLAB_JIRA_BASE_URL");
            requireText(email, "SPECLAB_JIRA_EMAIL");
            requireText(apiToken, "SPECLAB_JIRA_API_TOKEN");
            if (projectKey == null || !projectKey.matches("^[A-Z][A-Z0-9]+$")) {
                throw new IllegalStateException(
                    "SPECLAB_JIRA_PROJECT_KEY muss ein Jira-Projektschlüssel wie PROJ sein.");
            }
        }
    }

    /** The record's default toString would print the API token; logs and debug output must not contain it. */
    @Override
    public String toString() {
        return "JiraProperties[enabled=" + enabled + ", baseUrl=" + baseUrl + ", email=" + email
            + ", apiToken=" + (apiToken == null || apiToken.isEmpty() ? "<leer>" : "<gesetzt>")
            + ", projectKey=" + projectKey + ", pollInterval=" + pollInterval + "]";
    }

    private static void requireText(String value, String envName) {
        if (value == null || value.isBlank()) throw missing(envName);
    }

    private static IllegalStateException missing(String envName) {
        return new IllegalStateException("Jira-Anbindung ist aktiv, aber " + envName + " fehlt.");
    }
}
