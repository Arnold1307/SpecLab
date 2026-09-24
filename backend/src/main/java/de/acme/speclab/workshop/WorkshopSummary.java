package de.acme.speclab.workshop;
import java.time.Instant;
import java.util.UUID;
public record WorkshopSummary(UUID sessionId, String step, int questionCount, int areasDone, Instant lastActivity) {}
