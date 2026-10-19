package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.JiraUnavailableException;
import de.acme.speclab.integration.TicketDraft;
import tools.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriBuilder;

import java.net.URI;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

/** Thin wrapper over Jira Cloud REST API v3. Maps every failure to {@link JiraUnavailableException}. */
class JiraClient {

    private static final String FIELDS = "summary,description,issuetype,priority,status,updated";
    private static final DateTimeFormatter JIRA_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ");

    private final RestClient.Builder builder;
    private volatile RestClient rest;
    private volatile String projectKey;

    JiraClient(JiraProperties props, RestClient.Builder builder) {
        this.builder = builder;
        this.projectKey = props.projectKey();
        this.rest = build(props.baseUrl(), props.email(), props.apiToken());
    }

    /** Project key used for JQL; changes with the connection settings. */
    String projectKey() {
        return projectKey;
    }

    /**
     * Switches to new connection values for the following requests. The new client is built first, so a
     * failure leaves the working one in place.
     */
    synchronized void reconfigure(URI baseUrl, String email, String apiToken, String newProjectKey) {
        RestClient next = build(baseUrl, email, apiToken);
        this.rest = next;
        this.projectKey = newProjectKey;
    }

    private RestClient build(URI baseUrl, String email, String apiToken) {
        String credentials = email + ":" + apiToken;
        return builder
            .baseUrl(baseUrl.toString())
            .defaultHeader("Authorization", "Basic " + Base64.getEncoder().encodeToString(credentials.getBytes()))
            .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE)
            .build();
    }

    List<JiraIssue> searchByJql(String jql, int maxResults) {
        List<JiraIssue> issues = new ArrayList<>();
        String token = null;
        do {
            String pageToken = token;
            JsonNode page = call(() -> rest.get().uri(uri -> searchUri(uri, jql, maxResults, pageToken))
                .retrieve().body(JsonNode.class));
            page.path("issues").forEach(node -> issues.add(toIssue(node)));
            token = page.hasNonNull("nextPageToken") ? page.get("nextPageToken").asString() : null;
        } while (token != null);
        return issues;
    }

    Optional<JiraIssue> getIssue(String key) {
        try {
            JsonNode node = rest.get().uri("/rest/api/3/issue/{key}?fields={f}", key, FIELDS)
                .retrieve().body(JsonNode.class);
            return Optional.of(toIssue(node));
        } catch (RestClientResponseException e) {
            if (e.getStatusCode() == HttpStatus.NOT_FOUND) return Optional.empty();
            throw unavailable(e);
        } catch (ResourceAccessException e) {
            throw unavailable(e);
        }
    }

    List<JiraTransition> transitions(String key) {
        JsonNode body = call(() -> rest.get().uri("/rest/api/3/issue/{key}/transitions", key)
            .retrieve().body(JsonNode.class));
        List<JiraTransition> result = new ArrayList<>();
        body.path("transitions").forEach(t -> result.add(new JiraTransition(t.get("id").asString(),
            t.path("to").path("name").asString())));
        return result;
    }

    void transition(String key, String transitionId) {
        call(() -> rest.post().uri("/rest/api/3/issue/{key}/transitions", key)
            .contentType(MediaType.APPLICATION_JSON)
            .body("{\"transition\":{\"id\":\"" + transitionId + "\"}}")
            .retrieve().toBodilessEntity());
    }

    String createIssue(TicketDraft draft) {
        String description = "{\"type\":\"doc\",\"version\":1,\"content\":[{\"type\":\"paragraph\",\"content\":[{\"type\":\"text\",\"text\":"
                + json(draft.description()) + "}]}]}";
        String body = "{\"fields\":{\"project\":{\"key\":" + json(projectKey) + "},\"summary\":" + json(draft.title())
                + ",\"issuetype\":{\"name\":" + json(draft.type()) + "},\"priority\":{\"name\":" + json(draft.priority())
                + "},\"description\":" + description + "}}";
        JsonNode created = call(() -> rest.post().uri("/rest/api/3/issue").contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().body(JsonNode.class));
        String key = created == null ? null : created.path("key").asString(null);
        if (key == null || key.isBlank()) throw new JiraUnavailableException("Jira-Erstellung bestaetigt kein Ticket; Ergebnis vor erneutem Versuch pruefen.");
        return key;
    }

    void linkBlockedBy(String key, String blockedByKey) {
        String body = "{\"type\":{\"name\":\"Blocks\"},\"inwardIssue\":{\"key\":" + json(key)
                + "},\"outwardIssue\":{\"key\":" + json(blockedByKey) + "}}";
        call(() -> rest.post().uri("/rest/api/3/issueLink").contentType(MediaType.APPLICATION_JSON)
                .body(body).retrieve().toBodilessEntity());
    }

    private static String json(String value) {
        if (value == null) return "null";
        return "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"")
                .replace("\r", "\\r").replace("\n", "\\n").replace("\t", "\\t") + "\"";
    }

    private static java.net.URI searchUri(UriBuilder uri, String jql, int maxResults, String pageToken) {
        UriBuilder b = uri.path("/rest/api/3/search/jql")
            .queryParam("jql", jql)
            .queryParam("maxResults", maxResults)
            .queryParam("fields", FIELDS);
        if (pageToken != null) b = b.queryParam("nextPageToken", pageToken);
        return b.build();
    }

    private static JiraIssue toIssue(JsonNode node) {
        JsonNode f = node.path("fields");
        String updated = f.path("updated").asString(null);
        return new JiraIssue(
            node.path("key").asString(),
            f.path("summary").asString(""),
            plainText(f.path("description")),
            f.path("issuetype").path("name").asString(""),
            f.path("priority").path("name").asString(""),
            f.path("status").path("name").asString(""),
            updated == null ? null : OffsetDateTime.parse(updated, JIRA_TIME).toInstant());
    }

    /** Jira v3 returns descriptions as ADF documents; keep the text nodes, drop the structure. */
    private static String plainText(JsonNode adf) {
        if (adf.isMissingNode() || adf.isNull()) return null;
        if (adf.isString()) return adf.asString();
        StringBuilder out = new StringBuilder();
        collectText(adf, out);
        return out.toString().trim();
    }

    private static void collectText(JsonNode node, StringBuilder out) {
        if (node.has("text")) out.append(node.get("text").asString());
        node.path("content").forEach(child -> collectText(child, out));
    }

    private <T> T call(java.util.function.Supplier<T> request) {
        try {
            return request.get();
        } catch (RestClientResponseException e) {
            throw unavailable(e);
        } catch (ResourceAccessException e) {
            throw unavailable(e);
        }
    }

    private static JiraUnavailableException unavailable(Exception e) {
        if (e instanceof RestClientResponseException r) {
            return new JiraUnavailableException("Jira antwortet mit HTTP " + r.getStatusCode().value(), e);
        }
        return new JiraUnavailableException("Jira ist nicht erreichbar", e);
    }
}
