package de.acme.speclab.integration.infrastructure;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.net.URI;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.hamcrest.Matchers.containsString;

// A settings change must reach the next request without restarting: new credentials and project key.
class JiraClientReconfigureTest {

    @Test
    void reconfiguredClientUsesTheNewCredentialsAndProjectKey() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        JiraProperties first = new JiraProperties(true, URI.create("https://example.atlassian.net"),
            "old@example.com", "old-token", "PROJ", null, null);
        JiraClient client = new JiraClient(first, builder);

        client.reconfigure(URI.create("https://example.atlassian.net"), "new@example.com", "new-token", "OPS");

        String auth = "Basic " + Base64.getEncoder().encodeToString("new@example.com:new-token".getBytes());
        server.expect(requestTo(containsString("/rest/api/3/search/jql")))
            .andExpect(header("Authorization", auth))
            .andRespond(withSuccess("{\"issues\":[]}", org.springframework.http.MediaType.APPLICATION_JSON));

        assertThat(client.projectKey()).isEqualTo("OPS");
        client.searchByJql("project = OPS", 10);
        server.verify();
    }
}
