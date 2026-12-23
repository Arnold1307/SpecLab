package de.acme.speclab.feature.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Eintrag im Posteingang. Ein Ticket ist offen, bis es angenommen, abgelehnt oder als Duplikat markiert wird. */
@Entity
@Table(name = "triage_item")
public class TriageItem {
    @Id
    @Column(name = "work_item_id")
    private UUID workItemId;

    private String state;
    private String reason;
    @Column(name = "duplicate_of") private String duplicateOf;
    @Column(name = "created_at") private Instant createdAt = Instant.now();
    @Column(name = "decided_at") private Instant decidedAt;
    @Column(name = "decided_by") private String decidedBy;

    protected TriageItem() {}

    public TriageItem(UUID workItemId) {
        this.workItemId = workItemId;
        this.state = "OPEN";
    }

    public void decide(String newState, String by, String reason, String duplicateOf) {
        this.state = newState;
        this.decidedBy = by;
        this.decidedAt = Instant.now();
        this.reason = reason;
        this.duplicateOf = duplicateOf;
    }

    public UUID getWorkItemId() { return workItemId; }
    public String getState() { return state; }
}
