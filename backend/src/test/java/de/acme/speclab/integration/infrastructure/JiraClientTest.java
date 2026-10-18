package de.acme.speclab.integration.infrastructure;

import de.acme.speclab.integration.JiraUnavailableException;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.Base64;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

// Search path verified against Atlassian's changelog: GET /rest/api/3/search was replaced by
// GET /rest/api/3/search/jql, which pages with nextPageToken and no longer returns a total.
class JiraClientTest {

    private static final String AUTH = "Basic " + Base64.getEncoder().encodeToString("bot@example.com:test-token".getBytes());

    private static final JiraProperties PROPS = new JiraProperties(true, URI.create("https://example.atlassian.net"),
        "bot@example.com", "test-token", "PROJ", null, null);

    private final RestClient.Builder builder = RestClient.builder();
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final JiraClient client = new JiraClient(PROPS, builder);

    @Test
    void searchSendsBasicAuthAndMapsIssues() {
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/rest/api/3/search/jql")))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header("Authorization", AUTH))
            .andRespond(withSuccess("""
                {"issues":[{"key":"PROJ-1","fields":{"summary":"Login","description":null,
                  "issuetype":{"name":"Story"},"priority":{"name":"High"},
                  "status":{"name":"To Do"},"updated":"2026-10-18T09:00:00.000+0000"}}]}
                """, org.springframework.http.MediaType.APPLICATION_JSON));

        List<JiraIssue> issues = client.searchByJql("project = PROJ", 50);

        assertThat(issues).singleElement().satisfies(i -> {
            assertThat(i.key()).isEqualTo("PROJ-1");
            assertThat(i.statusName()).isEqualTo("To Do");
            assertThat(i.priority()).isEqualTo("High");
        });
        server.verify();
    }

    @Test
    void searchFollowsNextPageToken() {
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/rest/api/3/search/jql")))
            .andRespond(withSuccess("""
                {"issues":[{"key":"PROJ-1","fields":{"summary":"A","status":{"name":"To Do"}}}],"nextPageToken":"p2"}
                """, org.springframework.http.MediaType.APPLICATION_JSON));
        server.expect(requestTo(org.hamcrest.Matchers.containsString("nextPageToken=p2")))
            .andRespond(withSuccess("""
                {"issues":[{"key":"PROJ-2","fields":{"summary":"B","status":{"name":"Done"}}}]}
                """, org.springframework.http.MediaType.APPLICATION_JSON));

        assertThat(client.searchByJql("project = PROJ", 50)).extracting(JiraIssue::key)
            .containsExactly("PROJ-1", "PROJ-2");
        server.verify();
    }

    @Test
    void getIssueReturnsEmptyOn404() {
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/rest/api/3/issue/PROJ-9")))
            .andRespond(withStatus(org.springframework.http.HttpStatus.NOT_FOUND));

        assertThat(client.getIssue("PROJ-9")).isEmpty();
    }

    @Test
    void transitionsMapTargetStatusNames() {
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/rest/api/3/issue/PROJ-1/transitions")))
            .andRespond(withSuccess("""
                {"transitions":[{"id":"31","to":{"name":"Done"}},{"id":"21","to":{"name":"In Review"}}]}
                """, org.springframework.http.MediaType.APPLICATION_JSON));

        assertThat(client.transitions("PROJ-1"))
            .extracting(JiraTransition::id, JiraTransition::toStatusName)
            .containsExactly(org.assertj.core.groups.Tuple.tuple("31", "Done"),
                org.assertj.core.groups.Tuple.tuple("21", "In Review"));
    }

    @Test
    void transitionPostsTransitionIdAndAcceptsNoContent() {
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/rest/api/3/issue/PROJ-1/transitions")))
            .andExpect(method(HttpMethod.POST))
            .andExpect(content().json("{\"transition\":{\"id\":\"31\"}}"))
            .andRespond(withStatus(org.springframework.http.HttpStatus.NO_CONTENT));

        client.transition("PROJ-1", "31");
        server.verify();
    }

    @Test
    void unauthorizedBecomesUnavailableWithoutLeakingToken() {
        server.expect(requestTo(org.hamcrest.Matchers.containsString("/rest/api/3/search/jql")))
            .andRespond(withStatus(org.springframework.http.HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> client.searchByJql("project = PROJ", 50))
            .isInstanceOf(JiraUnavailableException.class)
            .hasMessageContaining("401")
            .satisfies(e -> assertThat(e.getMessage()).doesNotContain("test-token"));
    }
}
