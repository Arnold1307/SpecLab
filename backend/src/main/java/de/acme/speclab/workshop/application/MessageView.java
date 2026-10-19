package de.acme.speclab.workshop.application;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
public record MessageView(UUID id, int seq, String step, String sender, String content, List<String> choices,
                          List<String> sources, boolean answered, String personaId, String personaName, Instant createdAt, String recommendedAnswer, de.acme.speclab.ai.ModelRef modelRef) {}
