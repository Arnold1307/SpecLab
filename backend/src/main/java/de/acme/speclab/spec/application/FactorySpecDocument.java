package de.acme.speclab.spec.application;

import java.util.List;
import java.util.UUID;

/**
 * Paketmodell im Format factory-spec/v1. Die Felder stehen in der Reihenfolge, in der Jackson sie schreibt;
 * daraus entsteht der Hash, also nie ohne Versionsanhebung umsortieren.
 *
 * Hinweis: Das offizielle Schema liegt nicht in diesem Repo (Design, offene Frage 2). Dieses Modell ist der
 * SpecLab-Entwurf nach dem Design; der Validator entscheidet, ob es dem Schema entspricht.
 */
public record FactorySpecDocument(
        String format,
        String workItemKey,
        UUID specVersionId,
        int versionNo,
        String status,
        String why,
        String what,
        List<String> assumptions,
        List<Requirement> requirements,
        List<Decision> decisions,
        List<KnowledgeItem> knowledge) {

    public static final String FORMAT = "factory-spec/v1";

    public record Requirement(UUID key, String title, String text, List<String> sources, List<String> dependsOn,
                              List<Scenario> scenarios) {}

    public record Scenario(String title, String given, String when, String then) {}

    public record Decision(String topic, String status, String text) {}

    public record KnowledgeItem(String kind, String title, String text) {}
}
