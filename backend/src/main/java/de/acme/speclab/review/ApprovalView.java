package de.acme.speclab.review;

import java.time.Instant;

public record ApprovalView(java.util.UUID id, String personaId, String personaName, String role, String verdict, String comment, Instant at) {}
