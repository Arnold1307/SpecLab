package de.acme.speclab.spec.application;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Strukturprüfung des Pakets nach SpecLab-Entwurf. Sie prüft Pflichtfelder, Statuswerte, eindeutige
 * Anforderungsschlüssel und Abhängigkeiten auf existierende Anforderungen. Sie ersetzt keine offizielle Schemaprüfung:
 * der spätere Pontix-Validator kann diese Implementierung ersetzen (Design, offene Frage 1).
 */
public class StructuralFactorySpecValidator implements FactorySpecValidator {

    private static final Set<String> EXPORTABLE_STATUSES = Set.of("APPROVED", "SUPERSEDED");
    private static final JsonMapper JSON = JsonMapper.builder().build();

    @Override
    public ValidationOutcome validate(String json) {
        JsonNode root;
        try {
            root = JSON.readTree(json);
        } catch (RuntimeException e) {
            return new Invalid(List.of(new Problem("", "Das Paket ist kein gültiges JSON.")));
        }
        List<Problem> errors = new ArrayList<>();
        if (!FactorySpecDocument.FORMAT.equals(root.path("format").asText())) {
            errors.add(new Problem("/format", "Muss \"" + FactorySpecDocument.FORMAT + "\" sein."));
        }
        requireText(root, "/workItemKey", "workItemKey", errors);
        requireText(root, "/specVersionId", "specVersionId", errors);
        if (root.path("versionNo").asInt(0) < 1) {
            errors.add(new Problem("/versionNo", "Die Versionsnummer muss mindestens 1 sein."));
        }
        if (!EXPORTABLE_STATUSES.contains(root.path("status").asText())) {
            errors.add(new Problem("/status", "Nur APPROVED oder SUPERSEDED sind übergabefähig."));
        }
        JsonNode requirements = root.path("requirements");
        if (!requirements.isArray() || requirements.isEmpty()) {
            errors.add(new Problem("/requirements", "Mindestens eine Anforderung ist nötig."));
        } else {
            checkRequirements(requirements, errors);
        }
        JsonNode decisions = root.path("decisions");
        for (int i = 0; i < decisions.size(); i++) {
            requireText(decisions.get(i), "/decisions/" + i, "topic", errors);
        }
        JsonNode knowledge = root.path("knowledge");
        for (int i = 0; i < knowledge.size(); i++) {
            requireText(knowledge.get(i), "/knowledge/" + i, "title", errors);
        }
        return errors.isEmpty() ? new Valid() : new Invalid(errors);
    }

    private static void checkRequirements(JsonNode requirements, List<Problem> errors) {
        Set<String> keys = new HashSet<>();
        for (int i = 0; i < requirements.size(); i++) {
            JsonNode r = requirements.get(i);
            String base = "/requirements/" + i;
            requireText(r, base, "key", errors);
            if (!r.path("key").asText().isBlank() && !keys.add(r.path("key").asText())) {
                errors.add(new Problem(base + "/key", "Der Schlüssel kommt doppelt vor."));
            }
            requireText(r, base, "title", errors);
            requireText(r, base, "text", errors);
            JsonNode scenarios = r.path("scenarios");
            if (!scenarios.isArray() || scenarios.isEmpty()) {
                errors.add(new Problem(base + "/scenarios", "Jede Anforderung braucht mindestens ein Szenario."));
            } else {
                for (int s = 0; s < scenarios.size(); s++) {
                    for (String field : List.of("title", "given", "when", "then")) {
                        requireText(scenarios.get(s), base + "/scenarios/" + s, field, errors);
                    }
                }
            }
        }
        for (int i = 0; i < requirements.size(); i++) {
            JsonNode deps = requirements.get(i).path("dependsOn");
            for (int d = 0; d < deps.size(); d++) {
                String target = deps.get(d).asText();
                if (!keys.contains(target)) {
                    errors.add(new Problem("/requirements/" + i + "/dependsOn/" + d,
                            "Verweist auf eine Anforderung, die es im Paket nicht gibt."));
                }
            }
        }
    }

    private static void requireText(JsonNode node, String base, String field, List<Problem> errors) {
        if (node.path(field).asText().isBlank()) {
            errors.add(new Problem(base + "/" + field, "Pflichtfeld fehlt."));
        }
    }
}
