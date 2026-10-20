package de.acme.speclab.spec.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Zuordnung einer Anforderung zu ihrem Ticket. Ein Schlüssel je Anforderung, über alle Versionen. */
@Entity
@Table(name = "requirement_ticket")
public class RequirementTicket {
    public static final String PENDING = "PENDING";
    public static final String CREATED = "CREATED";
    public static final String CLOSED = "CLOSED";

    @Id @Column(name = "requirement_key") private UUID requirementKey;
    @Column(name = "work_item_id") private UUID workItemId;
    @Column(name = "ticket_key") private String ticketKey;
    private String marker;
    private String state;
    @Column(name = "content_hash") private String contentHash;
    private String title;
    @Column(name = "last_spec_version_id") private UUID lastSpecVersionId;
    @Column(name = "updated_at") private Instant updatedAt = Instant.now();

    protected RequirementTicket() {}
    public RequirementTicket(UUID requirementKey, UUID workItemId, String marker, String contentHash, String title, UUID versionId) {
        this.requirementKey = requirementKey; this.workItemId = workItemId; this.marker = marker;
        this.contentHash = contentHash; this.title = title; this.lastSpecVersionId = versionId; this.state = PENDING;
    }

    public UUID getRequirementKey() { return requirementKey; }
    public UUID getWorkItemId() { return workItemId; }
    public String getTicketKey() { return ticketKey; }
    public String getMarker() { return marker; }
    public String getState() { return state; }
    public String getContentHash() { return contentHash; }
    public String getTitle() { return title; }
    public UUID getLastSpecVersionId() { return lastSpecVersionId; }

    public void markCreated(String ticketKey, String hash, String title, UUID versionId) {
        this.ticketKey = ticketKey; this.state = CREATED; update(hash, title, versionId);
    }

    public void update(String hash, String title, UUID versionId) {
        if (CLOSED.equals(this.state)) this.state = CREATED; // a requirement that comes back reopens its ticket
        this.contentHash = hash; this.title = title; this.lastSpecVersionId = versionId; this.updatedAt = Instant.now();
    }

    public void markClosed(UUID versionId) {
        this.state = CLOSED; this.lastSpecVersionId = versionId; this.updatedAt = Instant.now();
    }

    public void touch(UUID versionId) { this.lastSpecVersionId = versionId; this.updatedAt = Instant.now(); }
}
