package de.acme.speclab.cycle.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Zuordnung eines Tickets zu einem Zyklus. Ein Ticket ist höchstens einem Zyklus zugeordnet. */
@Entity
@Table(name = "cycle_assignment")
public class CycleAssignment {
    @Id
    @Column(name = "work_item_id")
    private UUID workItemId;
    @Column(name = "cycle_id") private UUID cycleId;
    @Column(name = "assigned_at") private Instant assignedAt = Instant.now();

    protected CycleAssignment() {}

    public CycleAssignment(UUID workItemId, UUID cycleId) {
        this.workItemId = workItemId;
        this.cycleId = cycleId;
    }

    public void moveTo(UUID newCycleId) {
        this.cycleId = newCycleId;
        this.assignedAt = Instant.now();
    }

    public UUID getWorkItemId() { return workItemId; }
    public UUID getCycleId() { return cycleId; }
}
