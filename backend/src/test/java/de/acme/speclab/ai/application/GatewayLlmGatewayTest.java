package de.acme.speclab.ai.application;

import com.sun.net.httpserver.HttpServer;
import de.acme.speclab.ai.LlmPurpose;
import de.acme.speclab.ai.LlmRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class GatewayLlmGatewayTest {

    private HttpServer server;

    @AfterEach
    void stop() {
        if (server != null) {
            server.stop(0);
        }
    }

    @Test
    void completeSendsDataClassTraceparentAndAlias() throws Exception {
        AtomicReference<com.sun.net.httpserver.Headers> seen = new AtomicReference<>();
        AtomicReference<String> body = new AtomicReference<>();
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/llm/v1/chat/completions", exchange -> {
            seen.set(exchange.getRequestHeaders());
            body.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            byte[] response = """
                    {"choices":[{"message":{"role":"assistant","content":"fertig"}}],
                     "usage":{"prompt_tokens":4,"completion_tokens":2}}
                    """.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, response.length);
            exchange.getResponseBody().write(response);
            exchange.close();
        });
        server.start();

        UUID tenant = UUID.fromString("a1a1a1a1-0000-4000-8000-000000000001");
        GatewayLlmGateway gateway = new GatewayLlmGateway(
                "http://127.0.0.1:" + server.getAddress().getPort() + "/llm/v1",
                "service-token",
                tenant,
                "gruendlich",
                "vertraulich",
                Duration.ofSeconds(5),
                null);
        LlmResult<String> result = gateway.complete(new LlmRequest(
                LlmPurpose.SPEC_GENERATE, "system", "frage", null, null, Duration.ofSeconds(5), Map.of()));

        assertThat(result.value()).isEqualTo("fertig");
        assertThat(result.tokensIn()).isEqualTo(4);
        assertThat(result.tokensOut()).isEqualTo(2);
        assertThat(seen.get().getFirst(GatewayLlmGateway.HEADER_TOKEN)).isEqualTo("service-token");
        assertThat(seen.get().getFirst(GatewayLlmGateway.HEADER_TENANT)).isEqualTo(tenant.toString());
        assertThat(seen.get().getFirst(GatewayLlmGateway.HEADER_DATA_CLASS)).isEqualTo("vertraulich");
        assertThat(seen.get().getFirst(GatewayLlmGateway.HEADER_SOURCE)).isEqualTo("speclab");
        assertThat(seen.get().getFirst(GatewayLlmGateway.HEADER_TRACEPARENT))
                .matches("00-[0-9a-f]{32}-[0-9a-f]{16}-01");
        assertThat(body.get()).contains("\"model\":\"gruendlich\"");
        assertThat(gateway.provider()).isEqualTo("gateway");
        assertThat(gateway.model()).isEqualTo("gruendlich");
    }
}
