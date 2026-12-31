package de.acme.speclab.roadmap.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Zuordnung eines Tickets zu einem Meilenstein. */
@Entity
@Table(name = "milestone_item")
public class MilestoneItem {
    @Id
    @Column(name = "work_item_id")
    private UUID workItemId;
    @Column(name = "milestone_id") private UUID milestoneId;
    @Column(name = "assigned_at") private Instant assignedAt = Instant.now();

    protected MilestoneItem() {}

    public MilestoneItem(UUID workItemId, UUID milestoneId) {
        this.workItemId = workItemId;
        this.milestoneId = milestoneId;
    }

    public void moveTo(UUID newMilestoneId) {
        this.milestoneId = newMilestoneId;
        this.assignedAt = Instant.now();
    }

    public UUID getWorkItemId() { return workItemId; }
    public UUID getMilestoneId() { return milestoneId; }
}
