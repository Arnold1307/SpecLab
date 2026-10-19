package de.acme.speclab.spec.application;

import java.util.List;

public record SpecDraft(String why, String what, List<RequirementDraft> requirements, String designMd, List<String> tasks, List<String> assumptions) {
    public SpecDraft(String why, String what, List<RequirementDraft> requirements, String designMd, List<String> tasks) {
        this(why, what, requirements, designMd, tasks, List.of());
    }
    public record RequirementDraft(String capability, String title, String text, List<ScenarioDraft> scenarios, List<String> sources, String assumption) {
        public RequirementDraft(String capability, String title, String text, List<ScenarioDraft> scenarios) {
            this(capability, title, text, scenarios, List.of(), null);
        }
    }
    public record ScenarioDraft(String title, String given, String when, String then, List<String> decisionTopics) {}
}
