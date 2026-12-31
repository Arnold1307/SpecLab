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
        if (r.purpose() == LlmPurpose.RETRO) {
            String file = prefix + "-retro.json";
            if (!new ClassPathResource("scripted/" + file).exists()) file = "generic-retro.json";
            String trailRefs = r.hints().getOrDefault("trailRefs", "");
            String[] refs = trailRefs.isBlank() ? new String[0] : trailRefs.split(",");
            String text = load(file).toString();
            for (int i = 0; i < 10; i++) {
                text = text.replace("{{ref:" + i + "}}", i < refs.length ? refs[i].trim() : "missing:" + i);
            }
            return new LlmResult<>(JSON.readValue(text, type), 0, 0);
        }
        if (r.purpose() == LlmPurpose.SPEC_GENERATE) {
            node = load(prefix + "-spec.json");
        } else {
            JsonNode steps = load(prefix + "-questions.json");
            String step = r.hints().getOrDefault("step", "UNDERSTAND");
            JsonNode turns = steps.get(step);
            if (turns == null || !turns.isArray() || turns.isEmpty()) {
                turns = steps.get("UNDERSTAND");
            }
            int rawIdx = 0;
            try {
                rawIdx = Integer.parseInt(r.hints().getOrDefault("turnIndex", "0"));
            } catch (NumberFormatException ignored) {}
            int idx = Math.max(0, Math.min(rawIdx, turns.size() - 1));
            node = turns.get(idx);
        }
        String filled = node.toString().replace("{{lastAnswer}}",
                escape(r.hints().getOrDefault("lastAnswer", "")));
        return new LlmResult<>(JSON.readValue(filled, type), 0, 0);
    }

    @Override
    public LlmResult<String> complete(LlmRequest r) {
        return new LlmResult<>("Das ist eine vorbereitete Antwort im Skript-Modus.", 0, 0);
    }

    private static String escape(String s) {
        return s.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\r", "\\r")
                .replace("\n", "\\n")
                .replace("\t", "\\t");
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
