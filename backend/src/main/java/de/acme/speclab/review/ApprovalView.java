package de.acme.speclab.review;

import java.time.Instant;

public record ApprovalView(String personaId, String personaName, String role, String verdict, String comment, Instant at) {}
