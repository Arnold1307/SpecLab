package de.acme.speclab.spec.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Rückfrage der Entwicklung zu einer freigegebenen Spec-Version. Ändert die Version nicht. */
@Entity
@Table(name = "spec_question")
public class SpecQuestion {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "spec_version_id") private UUID specVersionId;
    private String text;
    @Column(name = "asked_by") private String askedBy;
    @Enumerated(EnumType.STRING) private SpecQuestionStatus status = SpecQuestionStatus.OPEN;
    private String answer;
    @Column(name = "answered_by") private String answeredBy;
    @Column(name = "created_at") private Instant createdAt = Instant.now();
    @Column(name = "answered_at") private Instant answeredAt;

    protected SpecQuestion() {}
    public SpecQuestion(UUID specVersionId, String text, String askedBy) {
        this.specVersionId = specVersionId; this.text = text; this.askedBy = askedBy;
    }

    public void answer(String text, String personaId) {
        this.answer = text; this.answeredBy = personaId; this.status = SpecQuestionStatus.ANSWERED; this.answeredAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getSpecVersionId() { return specVersionId; }
    public String getText() { return text; }
    public String getAskedBy() { return askedBy; }
    public SpecQuestionStatus getStatus() { return status; }
    public String getAnswer() { return answer; }
    public String getAnsweredBy() { return answeredBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getAnsweredAt() { return answeredAt; }
}
