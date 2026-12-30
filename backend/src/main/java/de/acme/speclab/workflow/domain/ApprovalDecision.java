package de.acme.speclab.workflow.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "workflow_approvals")
public class ApprovalDecision {
    public enum Decision { APPROVED, REJECTED, ABSTAIN }

    @Id private UUID id;
    @Column(name = "workflow_instance_id") private UUID workflowInstanceId;
    @Column(name = "persona_id") private String personaId;
    @Enumerated(EnumType.STRING) private Decision decision;
    private String comment;
    @Column(name = "decided_at") private Instant decidedAt;
    @Column(name = "created_at") private Instant createdAt;

    protected ApprovalDecision() {}
    public ApprovalDecision(UUID id, UUID workflowInstanceId, String personaId, Decision decision,
                            String comment, Instant decidedAt, Instant createdAt) {
        this.id = id != null ? id : UUID.randomUUID(); this.workflowInstanceId = workflowInstanceId; this.personaId = personaId;
        this.decision = decision; this.comment = comment; this.decidedAt = decidedAt; this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getWorkflowInstanceId() { return workflowInstanceId; }
    public String getPersonaId() { return personaId; }
    public Decision getDecision() { return decision; }
    public String getComment() { return comment; }
    public Instant getDecidedAt() { return decidedAt; }
    public Instant getCreatedAt() { return createdAt; }
}
