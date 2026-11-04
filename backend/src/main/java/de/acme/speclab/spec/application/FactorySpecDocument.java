package de.acme.speclab.spec.application;

import java.util.List;
import java.util.UUID;

/** Interne Quelldaten für das Markdown-Format factory-spec/v1. */
public record FactorySpecDocument(
        String format,
        String workItemKey,
        String title,
        UUID specVersionId,
        int versionNo,
        String status,
        String why,
        String what,
        String designMd,
        List<String> assumptions,
        List<Requirement> requirements,
        List<Decision> decisions,
        List<KnowledgeItem> knowledge,
        List<PlanItem> ticketPlan) {

    public static final String FORMAT = "factory-spec/v1";

    public record Requirement(UUID key, String title, String text, List<String> sources, List<String> dependsOn,
                              List<Scenario> scenarios) {}

    public record Scenario(String criterionId, String title, String given, String when, String then) {
        public Scenario(String title, String given, String when, String then) {
            this(null, title, given, when, then);
        }
    }

    public record Decision(String topic, String status, String text) {}

    public record KnowledgeItem(String kind, String title, String text) {}

    public record PlanItem(String requirementKey, String title, List<String> scenarioTitles,
                          List<String> blockedBy, String action, String ticketKey) {}
}
