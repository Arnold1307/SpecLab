package de.acme.speclab.workflow.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "workflow_instances")
public class WorkflowInstance {
    @Id private UUID id;
    @Column(name = "work_item_id", unique = true) private UUID workItemId;
    @Column(name = "template_id") private UUID templateId;
    @Column(name = "current_stage") private String currentStage;
    @Column(name = "stage_entered_at") private Instant stageEnteredAt;
    @Column(name = "created_at") private Instant createdAt;
    @Column(name = "updated_at") private Instant updatedAt;

    protected WorkflowInstance() {}
    public WorkflowInstance(UUID id, UUID workItemId, UUID templateId, String currentStage,
                            Instant stageEnteredAt, Instant createdAt, Instant updatedAt) {
        this.id = id != null ? id : UUID.randomUUID(); this.workItemId = workItemId; this.templateId = templateId;
        this.currentStage = currentStage; this.stageEnteredAt = stageEnteredAt;
        this.createdAt = createdAt; this.updatedAt = updatedAt;
    }

    public UUID getId() { return id; }
    public UUID getWorkItemId() { return workItemId; }
    public UUID getTemplateId() { return templateId; }
    public String getCurrentStage() { return currentStage; }
    public Instant getStageEnteredAt() { return stageEnteredAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }

    public void setCurrentStage(String stage, Instant now) {
        this.currentStage = stage; this.stageEnteredAt = now; this.updatedAt = now;
    }
}
