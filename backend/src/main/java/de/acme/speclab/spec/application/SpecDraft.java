package de.acme.speclab.spec.application;

import java.util.List;

public record SpecDraft(String why, String what, List<RequirementDraft> requirements, String designMd, List<String> tasks) {
    public record RequirementDraft(String capability, String title, String text, List<ScenarioDraft> scenarios) {}
    public record ScenarioDraft(String title, String given, String when, String then, List<String> decisionTopics) {}
}
