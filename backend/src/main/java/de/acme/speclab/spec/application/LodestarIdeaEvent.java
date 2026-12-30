package de.acme.speclab.spec.application;

import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record LodestarIdeaEvent(
        UUID eventId,
        String eventType,
        String occurredAt,
        String traceId,
        String sourceSystem,
        String sourceInstance,
        JsonNode payload) {}
