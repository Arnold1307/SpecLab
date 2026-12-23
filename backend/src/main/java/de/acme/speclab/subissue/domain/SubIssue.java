package de.acme.speclab.subissue.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Ein Ticket als Teilaufgabe eines Eltern-Tickets. Jedes Ticket hat höchstens ein Elternteil. */
@Entity
@Table(name = "sub_issue")
public class SubIssue {
    @Id
    @Column(name = "work_item_id")
    private UUID workItemId;
    @Column(name = "parent_id") private UUID parentId;
    @Column(name = "created_at") private Instant createdAt = Instant.now();

    protected SubIssue() {}

    public SubIssue(UUID workItemId, UUID parentId) {
        this.workItemId = workItemId;
        this.parentId = parentId;
    }

    public void reparent(UUID newParentId) { this.parentId = newParentId; }

    public UUID getWorkItemId() { return workItemId; }
    public UUID getParentId() { return parentId; }
}
