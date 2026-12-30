package de.acme.speclab.review.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "review_comment")
public class ReviewComment {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "spec_version_id") private UUID specVersionId;
    @Column(name = "persona_id") private String personaId;
    @Column(name = "anchor_type") private String anchorType;
    @Column(name = "anchor_id") private UUID anchorId;
    private String text;
    private boolean resolved;
    @Column(name = "created_at") private Instant createdAt = Instant.now();

    protected ReviewComment() {}
    public ReviewComment(UUID v, String personaId, String anchorType, UUID anchorId, String text) {
        this.specVersionId = v; this.personaId = personaId; this.anchorType = anchorType; this.anchorId = anchorId; this.text = text;
    }
    public void resolve() { this.resolved = true; }
    public UUID getId() { return id; }
    public UUID getSpecVersionId() { return specVersionId; }
    public String getPersonaId() { return personaId; }
    public String getAnchorType() { return anchorType; }
    public UUID getAnchorId() { return anchorId; }
    public String getText() { return text; }
    public boolean isResolved() { return resolved; }
    public Instant getCreatedAt() { return createdAt; }
}
