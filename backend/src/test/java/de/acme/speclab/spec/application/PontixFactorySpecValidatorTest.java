package de.acme.speclab.spec.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import de.acme.speclab.spec.application.FactorySpecValidator.Invalid;
import de.acme.speclab.spec.application.FactorySpecValidator.Unavailable;
import de.acme.speclab.spec.application.FactorySpecValidator.Valid;
import java.net.URI;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class PontixFactorySpecValidatorTest {

    @Test
    void primesCsrfAndForwardsMarkdownToPontix() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://pontix.test/api/auth/me"))
                .andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess().header("Set-Cookie", "XSRF-TOKEN=csrf-value; Path=/; Secure"));
        server.expect(requestTo("https://pontix.test/api/jira/superpowers/factory-spec/validate"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-XSRF-TOKEN", "csrf-value"))
                .andExpect(jsonPath("$.markdown").value("spec markdown"))
                .andRespond(withSuccess("{\"format\":\"factory-spec/v1\",\"valid\":true,\"errors\":[]}",
                        MediaType.APPLICATION_JSON));

        var result = validator(builder).validate("spec markdown");

        assertThat(result).isInstanceOf(Valid.class);
        server.verify();
    }

    @Test
    void mapsPontixRuleFindingsToExportErrors() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://pontix.test/api/auth/me"))
                .andRespond(withSuccess().header("Set-Cookie", "XSRF-TOKEN=csrf-value; Path=/"));
        server.expect(requestTo("https://pontix.test/api/jira/superpowers/factory-spec/validate"))
                .andRespond(withSuccess("{\"format\":\"factory-spec/v1\",\"valid\":false,\"errors\":[\"Abschnitt fehlt.\"]}",
                        MediaType.APPLICATION_JSON));

        var result = validator(builder).validate("invalid markdown");

        assertThat(result).isInstanceOf(Invalid.class);
        assertThat(((Invalid) result).errors()).extracting("message").containsExactly("Abschnitt fehlt.");
        server.verify();
    }

    @Test
    void failsClosedWhenPontixRejectsTheMachineAccount() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo("https://pontix.test/api/auth/me"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN));

        var result = validator(builder).validate("spec markdown");

        assertThat(result).isInstanceOf(Unavailable.class);
        server.verify();
    }

    private static PontixFactorySpecValidator validator(RestClient.Builder builder) {
        var properties = new PontixFactorySpecValidatorProperties(true, URI.create("https://pontix.test"),
                "speclab", "secret", Duration.ofSeconds(2));
        return new PontixFactorySpecValidator(properties, builder);
    }
}
