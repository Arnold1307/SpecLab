package de.acme.speclab.ai;

import org.springframework.core.io.ClassPathResource;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;

public final class PromptTemplates {
    private PromptTemplates() {}

    public static String render(String name, Map<String, String> vars) {
        try {
            String text = new ClassPathResource("prompts/" + name + ".md").getContentAsString(StandardCharsets.UTF_8);
            for (var e : vars.entrySet()) {
                text = text.replace("{{" + e.getKey() + "}}", e.getValue() == null ? "" : e.getValue());
            }
            return text;
        } catch (IOException e) {
            throw new UncheckedIOException("Prompt fehlt: " + name, e);
        }
    }
}
