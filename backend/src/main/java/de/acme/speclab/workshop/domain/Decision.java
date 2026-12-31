package de.acme.speclab.workshop.domain;

import de.acme.speclab.workshop.DecisionView;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "decision")
public class Decision {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "session_id") private UUID sessionId;
    @Column(name = "message_id") private UUID messageId;
    private String topic;
    private String text;
    private String status;
    @Column(name = "resolved_by_message_id") private UUID resolvedByMessageId;
    @Column(name = "created_at") private Instant createdAt = Instant.now();
    @Column(name = "updated_at") private Instant updatedAt = Instant.now();

    protected Decision() {}

    public static Decision decided(UUID sessionId, UUID messageId, String topic, String text) {
        Decision d = new Decision();
        d.sessionId = sessionId; d.messageId = messageId; d.topic = topic; d.text = text; d.status = "DECIDED";
        return d;
    }

    public static Decision open(UUID sessionId, String point) {
        Decision d = new Decision();
        d.sessionId = sessionId; d.topic = point.length() > 200 ? point.substring(0, 200) : point;
        d.text = point; d.status = "OPEN";
        return d;
    }

    /** Ein offener Punkt wird zur Entscheidung – mit dem Thema der KI (falls geliefert) und der Antwort. */
    public void resolve(UUID byMessageId, String newTopic, String newText) {
        this.status = "DECIDED"; this.resolvedByMessageId = byMessageId;
        if (newTopic != null && !newTopic.isBlank()) this.topic = newTopic;
        if (newText != null && !newText.isBlank()) this.text = newText;
        this.updatedAt = Instant.now();
    }

    public void edit(String newText) { this.text = newText; this.status = "DECIDED"; this.updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getSessionId() { return sessionId; }
    public boolean isOpen() { return "OPEN".equals(status); }
    public DecisionView view() { return new DecisionView(id, topic, text, status, createdAt); }
}
