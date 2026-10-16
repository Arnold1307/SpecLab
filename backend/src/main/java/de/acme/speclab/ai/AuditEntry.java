package de.acme.speclab.ai;

import java.time.Instant;

public record AuditEntry(String purpose, String status, int latencyMs, Instant at) {}
