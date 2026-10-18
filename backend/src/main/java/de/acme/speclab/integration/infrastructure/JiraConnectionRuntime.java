package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.JiraConnectionUpdater;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

import java.net.URI;
import java.net.URISyntaxException;

@Component
class JiraConnectionRuntime implements JiraConnectionUpdater {

    private final ObjectProvider<JiraClient> client;

    JiraConnectionRuntime(ObjectProvider<JiraClient> client) {
        this.client = client;
    }

    @Override
    public void apply(String baseUrl, String email, String apiToken, String projectKey) {
        JiraClient current = client.getIfAvailable();
        if (current == null) {
            throw new IllegalStateException("Jira ist beim Start nicht aktiviert. Zum Aktivieren SPECLAB_JIRA_ENABLED=true setzen und einen Neustart durchführen.");
        }
        URI uri;
        try {
            uri = new URI(baseUrl);
            if (uri.getScheme() == null || uri.getHost() == null) throw new URISyntaxException(baseUrl, "kein Host");
        } catch (URISyntaxException e) {
            throw new IllegalStateException("Die Jira-Basis-URL ist ungültig, z. B. https://<site>.atlassian.net.");
        }
        if (email == null || email.isBlank() || apiToken == null || apiToken.isBlank()) {
            throw new IllegalStateException("Jira-E-Mail und API-Token sind erforderlich.");
        }
        if (projectKey == null || !projectKey.matches("^[A-Z][A-Z0-9]+$")) {
            throw new IllegalStateException("Der Jira-Projektschlüssel muss wie PROJ aussehen.");
        }
        current.reconfigure(uri, email, apiToken, projectKey);
    }
}
