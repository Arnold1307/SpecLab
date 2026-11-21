package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmRequest;
import io.micrometer.tracing.Span;
import io.micrometer.tracing.Tracer;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

import java.time.Duration;
import java.util.UUID;

/**
 * OpenAI-compatible client for company-mcp {@code POST /llm/v1/chat/completions} (WS-03 T11).
 * The model field is a gateway alias. Provider keys stay in company-mcp.
 */
public class GatewayLlmGateway implements LlmBackend {

    static final String HEADER_TOKEN = "X-Company-Mcp-Token";
    static final String HEADER_TENANT = "X-SDLC-Tenant-Id";
    static final String HEADER_DATA_CLASS = "X-SDLC-Data-Class";
    static final String HEADER_SOURCE = "X-SDLC-Source";
    static final String HEADER_TRACEPARENT = "traceparent";
    static final String HEADER_SPEC_REF = "X-SDLC-Spec-Ref";
    static final String HEADER_TASK_REF = "X-SDLC-Task-Ref";
    static final String SOURCE = "speclab";

    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
            .build();

    private final RestClient client;
    private final String alias;
    private final String dataClass;
    private final String tenantId;
    private final String serviceToken;
    private final Tracer tracer;

    public GatewayLlmGateway(String baseUrl, String serviceToken, UUID tenantId, String alias,
                             String dataClass, Duration timeout, Tracer tracer) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        Duration limit = timeout == null ? Duration.ofSeconds(120) : timeout;
        factory.setConnectTimeout(Duration.ofSeconds(5));
        factory.setReadTimeout(limit);
        String root = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        this.client = RestClient.builder().baseUrl(root).requestFactory(factory).build();
        this.serviceToken = serviceToken;
        this.tenantId = tenantId.toString();
        this.alias = alias;
        this.dataClass = dataClass;
        this.tracer = tracer;
    }

    @Override
    public <T> LlmResult<T> structured(LlmRequest request, Class<T> type) {
        String instruction = request.system()
                + "\n\nAntworte ausschließlich mit einem JSON-Objekt, ohne Markdown.";
        JsonNode body = chat(request, instruction, request.user());
        String text = stripFence(text(body));
        return new LlmResult<>(JSON.readValue(text, type), tokens(body, "prompt_tokens"), tokens(body, "completion_tokens"));
    }

    @Override
    public LlmResult<String> complete(LlmRequest request) {
        JsonNode body = chat(request, request.system(), request.user());
        return new LlmResult<>(text(body), tokens(body, "prompt_tokens"), tokens(body, "completion_tokens"));
    }

    private JsonNode chat(LlmRequest request, String system, String user) {
        String model = alias;
        if (request.modelRef() != null) {
            if (!"gateway".equals(request.modelRef().provider())) {
                throw new IllegalArgumentException("Der gewaehlte Anbieter ist nicht angebunden.");
            }
            model = request.modelRef().model();
        }
        ObjectNode payload = JSON.createObjectNode();
        payload.put("model", model);
        ArrayNode messages = payload.putArray("messages");
        messages.addObject().put("role", "system").put("content", system == null ? "" : system);
        messages.addObject().put("role", "user").put("content", user == null ? "" : user);

        RestClient.RequestBodySpec call = client.post()
                .uri("/chat/completions")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HEADER_TOKEN, serviceToken)
                .header(HEADER_TENANT, tenantId)
                .header(HEADER_DATA_CLASS, dataClass)
                .header(HEADER_SOURCE, SOURCE)
                .header(HEADER_TRACEPARENT, traceparent());
        if (request.hints() != null && request.hints().get("specRef") != null && !request.hints().get("specRef").isBlank()) {
            call = call.header(HEADER_SPEC_REF, request.hints().get("specRef"));
        }
        if (request.workItemId() != null) {
            call = call.header(HEADER_TASK_REF, request.workItemId().toString());
        }
        String raw = call.body(payload.toString()).retrieve().body(String.class);
        if (raw == null || raw.isBlank()) {
            throw new IllegalStateException("Gateway-Antwort ist leer.");
        }
        return JSON.readTree(raw);
    }

    private static String text(JsonNode body) {
        JsonNode content = body.at("/choices/0/message/content");
        if (!content.isString() || content.asString().isBlank()) {
            throw new IllegalStateException("Gateway-Antwort ohne Text.");
        }
        return content.asString();
    }

    private static Integer tokens(JsonNode body, String field) {
        JsonNode value = body.path("usage").path(field);
        return value.isNumber() ? value.asInt() : null;
    }

    private static String stripFence(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```")) {
            int firstBreak = trimmed.indexOf('\n');
            int lastFence = trimmed.lastIndexOf("```");
            if (firstBreak > 0 && lastFence > firstBreak) {
                return trimmed.substring(firstBreak + 1, lastFence).trim();
            }
        }
        return trimmed;
    }

    private String traceparent() {
        Span span = tracer == null ? null : tracer.currentSpan();
        if (span != null && span.context() != null) {
            String traceId = span.context().traceId();
            String spanId = span.context().spanId();
            if (traceId != null && traceId.matches("[0-9a-f]{32}")
                    && spanId != null && spanId.matches("[0-9a-f]{16}")) {
                return "00-" + traceId + "-" + spanId + "-01";
            }
        }
        String random = UUID.randomUUID().toString().replace("-", "");
        String spanId = UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        return "00-" + random + "-" + spanId + "-01";
    }

    @Override
    public String provider() {
        return "gateway";
    }

    @Override
    public String model() {
        return alias;
    }
}
