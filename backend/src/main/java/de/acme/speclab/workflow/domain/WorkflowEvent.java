package de.acme.speclab.workflow.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;

// Immutable audit trail entry of a workflow instance.
@Entity
@Table(name = "workflow_events")
public class WorkflowEvent {
    public enum TriggeredBy { USER, EVENT, TIMEOUT, ESCALATION }

    @Id private UUID id;
    @Column(name = "workflow_instance_id") private UUID workflowInstanceId;
    @Column(name = "event_type") private String eventType;
    @Column(name = "from_stage") private String fromStage;
    @Column(name = "to_stage") private String toStage;
    @Enumerated(EnumType.STRING) @Column(name = "triggered_by") private TriggeredBy triggeredBy;
    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "details", columnDefinition = "jsonb") private String details;
    @Column(name = "created_at") private Instant createdAt;

    protected WorkflowEvent() {}
    public WorkflowEvent(UUID id, UUID workflowInstanceId, String eventType, String fromStage,
                         String toStage, TriggeredBy triggeredBy, String details, Instant createdAt) {
        this.id = id != null ? id : UUID.randomUUID(); this.workflowInstanceId = workflowInstanceId; this.eventType = eventType;
        this.fromStage = fromStage; this.toStage = toStage; this.triggeredBy = triggeredBy;
        this.details = details; this.createdAt = createdAt;
    }

    public UUID getId() { return id; }
    public UUID getWorkflowInstanceId() { return workflowInstanceId; }
    public String getEventType() { return eventType; }
    public String getFromStage() { return fromStage; }
    public String getToStage() { return toStage; }
    public TriggeredBy getTriggeredBy() { return triggeredBy; }
    public String getDetails() { return details; }
    public Instant getCreatedAt() { return createdAt; }
}
