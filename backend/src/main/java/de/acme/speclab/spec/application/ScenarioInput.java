package de.acme.speclab.spec.application;

import java.util.UUID;

public record ScenarioInput(UUID requirementId, String title, String given, String when, String then) {}
