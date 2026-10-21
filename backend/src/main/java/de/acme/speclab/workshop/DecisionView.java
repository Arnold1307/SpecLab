package de.acme.speclab.workshop;
import java.time.Instant;
import java.util.UUID;
public record DecisionView(UUID id, String topic, String text, String status, Instant createdAt) {
    public DecisionView(UUID id, String topic, String text, String status) {
        this(id, topic, text, status, null);
    }
}
