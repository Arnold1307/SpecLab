package de.acme.speclab.spec;

import java.time.Instant;
import java.util.UUID;

public record SpecQuestionSummary(UUID id, UUID specVersionId, String text, String askedBy, String status,
                                  String answer, String answeredBy, Instant createdAt, Instant answeredAt) {}
