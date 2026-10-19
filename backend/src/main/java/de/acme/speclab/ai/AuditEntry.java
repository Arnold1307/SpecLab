package de.acme.speclab.ai;

import java.time.Instant;

public record AuditEntry(String purpose, String status, int latencyMs, Instant at, String provider, String model) {
    public AuditEntry(String purpose, String status, int latencyMs, Instant at) {
        this(purpose, status, latencyMs, at, null, null);
    }
}
