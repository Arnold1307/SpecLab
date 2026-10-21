package de.acme.speclab.spec.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record SpecView(UUID id, String workItemKey, int versionNo, String status, String why, String what, String designMd,
                       boolean outdated, boolean changesRequested, String mergeRequestRef, Instant createdAt,
                       List<RequirementView> requirements, List<TaskView> tasks, List<VersionRef> versions,
                       List<String> openPoints, List<String> assumptions) {

    public SpecView(UUID id, String workItemKey, int versionNo, String status, String why, String what, String designMd,
                    boolean outdated, boolean changesRequested, String mergeRequestRef, Instant createdAt,
                    List<RequirementView> requirements, List<TaskView> tasks, List<VersionRef> versions,
                    List<String> openPoints) {
        this(id, workItemKey, versionNo, status, why, what, designMd, outdated, changesRequested, mergeRequestRef,
                createdAt, requirements, tasks, versions, openPoints, List.of());
    }

    public record RequirementView(UUID id, String requirementKey, String capability, String title, String text,
                                  List<ScenarioView> scenarios, List<String> sources, List<String> dependsOn) {
        public RequirementView(UUID id, String capability, String title, String text, List<ScenarioView> scenarios,
                               List<String> sources) {
            this(id, null, capability, title, text, scenarios, sources, List.of());
        }
        public RequirementView(UUID id, String capability, String title, String text, List<ScenarioView> scenarios) {
            this(id, capability, title, text, scenarios, List.of());
        }
    }
    public record ScenarioView(UUID id, String title, String given, String when, String then, String origin, List<String> decisionTopics) {}
    public record TaskView(UUID id, int seq, String text, boolean done) {}
    public record VersionRef(UUID id, int versionNo, String status) {}
}
