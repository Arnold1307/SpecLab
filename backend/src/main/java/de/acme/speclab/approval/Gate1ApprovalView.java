package de.acme.speclab.approval;

import java.time.Instant;
import java.util.UUID;

public record Gate1ApprovalView(UUID id, UUID specVersionId, String role, String personaId, String comment, Instant at) {}
