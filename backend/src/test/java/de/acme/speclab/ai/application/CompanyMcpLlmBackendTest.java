package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmPurpose;
import de.acme.speclab.ai.LlmRequest;
import java.time.Duration;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class CompanyMcpLlmBackendTest {
    private static final String ENDPOINT = "http://company-mcp:8080/llm/v1/chat/completions";
    private static final String TENANT_ID = "a1a1a1a1-0000-4000-8000-000000000001";

    @Test
    void completeUsesServiceHeadersAndReturnsContentAndUsage() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("X-Company-Mcp-Token", "test-service-token"))
                .andExpect(header("X-SDLC-Tenant-Id", TENANT_ID))
                .andExpect(header("X-SDLC-Data-Class", "vertraulich"))
                .andExpect(header("X-SDLC-Source", "speclab"))
                .andExpect(jsonPath("$.model").value("gruendlich"))
                .andRespond(withSuccess("""
                        {"choices":[{"message":{"content":"answer"}}],
                         "usage":{"prompt_tokens":12,"completion_tokens":4}}
                        """, MediaType.APPLICATION_JSON));

        CompanyMcpLlmBackend backend = backend(builder);
        LlmResult<String> result = backend.complete(request());

        assertThat(result.value()).isEqualTo("answer");
        assertThat(result.tokensIn()).isEqualTo(12);
        assertThat(result.tokensOut()).isEqualTo(4);
        server.verify();
    }

    @Test
    void structuredResponseIsParsedIntoRequestedType() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(requestTo(ENDPOINT))
                .andExpect(jsonPath("$.messages[0].content").value(org.hamcrest.Matchers.containsString("JSON")))
                .andRespond(withSuccess("""
                        {"choices":[{"message":{"content":"{\\"title\\":\\"ready\\",\\"score\\":3}"}}],
                         "usage":{"prompt_tokens":20,"completion_tokens":5}}
                        """, MediaType.APPLICATION_JSON));

        LlmResult<Answer> result = backend(builder).structured(request(), Answer.class);

        assertThat(result.value()).isEqualTo(new Answer("ready", 3));
        assertThat(result.tokensIn()).isEqualTo(20);
        assertThat(result.tokensOut()).isEqualTo(5);
        server.verify();
    }

    @Test
    void rejectsModelRefsFromAnotherProvider() {
        LlmRequest request = new LlmRequest(LlmPurpose.ASK, "system", "user", null, "tom",
                Duration.ofSeconds(30), Map.of(), new de.acme.speclab.ai.ModelRef("anthropic", "model"));

        assertThatThrownBy(() -> backend(RestClient.builder()).complete(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Anbieter ist nicht angebunden");
    }

    private static CompanyMcpLlmBackend backend(RestClient.Builder builder) {
        return new CompanyMcpLlmBackend(builder, "http://company-mcp:8080/llm",
                "test-service-token", TENANT_ID, "vertraulich", "gruendlich");
    }

    private static LlmRequest request() {
        return new LlmRequest(LlmPurpose.ASK, "system", "user", null, "tom",
                Duration.ofSeconds(30), Map.of());
    }

    private record Answer(String title, int score) {}
}
