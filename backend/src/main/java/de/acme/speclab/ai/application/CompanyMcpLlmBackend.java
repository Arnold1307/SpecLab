package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmRequest;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

final class CompanyMcpLlmBackend implements LlmBackend {
    private static final JsonMapper JSON = JsonMapper.builder().build();
    private static final ParameterizedTypeReference<Map<String, Object>> RESPONSE_TYPE =
            new ParameterizedTypeReference<>() {};

    private final RestClient client;
    private final URI endpoint;
    private final String token;
    private final String tenantId;
    private final String dataClass;
    private final String model;

    CompanyMcpLlmBackend(RestClient.Builder builder, String baseUrl, String token,
                         String tenantId, String dataClass, String model) {
        if (baseUrl == null || baseUrl.isBlank() || token == null || token.isBlank()
                || tenantId == null || tenantId.isBlank() || model == null || model.isBlank()) {
            throw new IllegalStateException(
                    "Der company-mcp LLM-Gateway benötigt Basis-URL, Dienst-Token, Mandanten-ID und Modell-Alias.");
        }
        this.client = builder.build();
        this.endpoint = URI.create(baseUrl.replaceAll("/+$", "") + "/v1/chat/completions");
        this.token = token;
        this.tenantId = tenantId;
        this.dataClass = dataClass == null || dataClass.isBlank() ? "vertraulich" : dataClass;
        this.model = model;
    }

    @Override
    public <T> LlmResult<T> structured(LlmRequest request, Class<T> type) {
        String instruction = "Return only one valid JSON value for Java type " + type.getName()
                + ". Do not include markdown fences or explanatory text.";
        String system = request.system() == null || request.system().isBlank()
                ? instruction
                : request.system() + "\n\n" + instruction;
        LlmResult<String> raw = invoke(request, system);
        try {
            return new LlmResult<>(JSON.readValue(raw.value(), type), raw.tokensIn(), raw.tokensOut());
        } catch (JacksonException ex) {
            throw new IllegalStateException("company-mcp returned invalid structured JSON for " + type.getName(), ex);
        }
    }

    @Override
    public LlmResult<String> complete(LlmRequest request) {
        return invoke(request, request.system());
    }

    private LlmResult<String> invoke(LlmRequest request, String system) {
        String selectedModel = model;
        if (request.modelRef() != null) {
            if (!"gateway".equals(request.modelRef().provider())) {
                throw new IllegalArgumentException("Der gewaehlte Anbieter ist nicht angebunden.");
            }
            selectedModel = request.modelRef().model();
        }

        List<Map<String, String>> messages = new ArrayList<>();
        if (system != null && !system.isBlank()) {
            messages.add(Map.of("role", "system", "content", system));
        }
        messages.add(Map.of("role", "user", "content", request.user() == null ? "" : request.user()));
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", selectedModel);
        body.put("messages", messages);
        body.put("max_tokens", 4096);

        Map<String, Object> response = client.post()
                .uri(endpoint)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Company-Mcp-Token", token)
                .header("X-SDLC-Tenant-Id", tenantId)
                .header("X-SDLC-Data-Class", dataClass)
                .header("X-SDLC-Source", "speclab")
                .body(body)
                .retrieve()
                .body(RESPONSE_TYPE);
        if (response == null) {
            throw new IllegalStateException("company-mcp returned an empty chat-completion response.");
        }

        Object choicesValue = response.get("choices");
        if (!(choicesValue instanceof List<?> choices) || choices.isEmpty()) {
            throw new IllegalStateException("company-mcp chat-completion response contains no choices.");
        }
        Map<?, ?> choice = mapValue(choices.getFirst(), "choice");
        Map<?, ?> message = mapValue(choice.get("message"), "message");
        String content = contentText(message.get("content"));
        if (content.isBlank()) {
            throw new IllegalStateException("company-mcp chat-completion response contains no text.");
        }

        Map<?, ?> usage = response.get("usage") instanceof Map<?, ?> map ? map : Map.of();
        return new LlmResult<>(content, integerValue(usage.get("prompt_tokens")),
                integerValue(usage.get("completion_tokens")));
    }

    private static Map<?, ?> mapValue(Object value, String label) {
        if (value instanceof Map<?, ?> map) {
            return map;
        }
        throw new IllegalStateException("company-mcp response has an invalid " + label + ".");
    }

    private static String contentText(Object value) {
        if (value instanceof String text) {
            return text;
        }
        if (value instanceof List<?> blocks) {
            List<String> textBlocks = new ArrayList<>();
            for (Object block : blocks) {
                if (block instanceof Map<?, ?> map && map.get("text") instanceof String text) {
                    textBlocks.add(text);
                }
            }
            return String.join("\n", textBlocks);
        }
        return "";
    }

    private static Integer integerValue(Object value) {
        return value instanceof Number number ? number.intValue() : null;
    }

    @Override public String provider() { return "gateway"; }
    @Override public String model() { return model; }
}
