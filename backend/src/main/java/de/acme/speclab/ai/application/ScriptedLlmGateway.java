package de.acme.speclab.ai.application;

import de.acme.speclab.ai.LlmPurpose;
import de.acme.speclab.ai.LlmRequest;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

/** Vorbereitete Antworten: PROJ-347 ausführlich, alle anderen Tickets generisch. Läuft nie leer. */
public class ScriptedLlmGateway implements LlmBackend {
    private static final JsonMapper JSON = JsonMapper.builder()
            .disable(tools.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES).build();

    @Override
    public <T> LlmResult<T> structured(LlmRequest r, Class<T> type) {
        String ticket = r.hints().getOrDefault("ticketKey", "");
        String prefix = "PROJ-347".equals(ticket) ? "proj-347" : "generic";
        JsonNode node;
        if (r.purpose() == LlmPurpose.SPEC_GENERATE) {
            node = load(prefix + "-spec.json");
        } else {
            JsonNode steps = load(prefix + "-questions.json");
            JsonNode turns = steps.get(r.hints().getOrDefault("step", "UNDERSTAND"));
            int idx = Integer.parseInt(r.hints().getOrDefault("turnIndex", "0"));
            node = turns.get(Math.min(idx, turns.size() - 1));
        }
        String filled = node.toString().replace("{{lastAnswer}}",
                escape(r.hints().getOrDefault("lastAnswer", "")));
        return new LlmResult<>(JSON.readValue(filled, type), 0, 0);
    }

    @Override
    public LlmResult<String> complete(LlmRequest r) {
        return new LlmResult<>("Das ist eine vorbereitete Antwort im Demo-Modus.", 0, 0);
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", "\\n");
    }

    private static JsonNode load(String file) {
        try {
            return JSON.readTree(new ClassPathResource("scripted/" + file).getContentAsString(StandardCharsets.UTF_8));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override public String provider() { return "scripted"; }
    @Override public String model() { return "skript"; }
}
