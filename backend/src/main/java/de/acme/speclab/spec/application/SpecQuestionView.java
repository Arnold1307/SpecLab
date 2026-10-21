package de.acme.speclab.spec.application;

import java.util.UUID;

public record SpecQuestionView(UUID id, UUID specVersionId, String text, String askedBy, String status,
                               String answer, String answeredBy) {}
