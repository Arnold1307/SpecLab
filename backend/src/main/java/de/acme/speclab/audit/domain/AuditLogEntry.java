package de.acme.speclab.audit.domain;

import de.acme.speclab.audit.ActorKind;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;

@Entity
@org.hibernate.annotations.Immutable
@Table(name = "audit_log")
public class AuditLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "seq", nullable = false, updatable = false)
    private Long seq;

    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "actor_account_id", nullable = false, length = 64)
    private String actorAccountId;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_kind", nullable = false, length = 32)
    private ActorKind actorKind;

    @Column(name = "project_id")
    private UUID projectId;

    @Column(name = "action", nullable = false, length = 64)
    private String action;

    @Column(name = "target_type", nullable = false, length = 64)
    private String targetType;

    @Column(name = "target_id", nullable = false, length = 128)
    private String targetId;

    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "details", columnDefinition = "jsonb", nullable = false)
    private String details;

    @Column(name = "prev_hash", nullable = false, length = 64)
    private String prevHash;

    @Column(name = "hash", nullable = false, length = 64)
    private String hash;

    public AuditLogEntry() {}

    public AuditLogEntry(UUID id,
                         Instant occurredAt,
                         String actorAccountId,
                         ActorKind actorKind,
                         UUID projectId,
                         String action,
                         String targetType,
                         String targetId,
                         String details,
                         String prevHash,
                         String hash) {
        this(null, id, occurredAt, actorAccountId, actorKind, projectId, action, targetType, targetId, details, prevHash, hash);
    }

    public AuditLogEntry(Long seq,
                         UUID id,
                         Instant occurredAt,
                         String actorAccountId,
                         ActorKind actorKind,
                         UUID projectId,
                         String action,
                         String targetType,
                         String targetId,
                         String details,
                         String prevHash,
                         String hash) {
        this.seq = seq;
        this.id = id;
        this.occurredAt = occurredAt;
        this.actorAccountId = actorAccountId;
        this.actorKind = actorKind;
        this.projectId = projectId;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.details = details != null ? details : "{}";
        this.prevHash = prevHash;
        this.hash = hash;
    }

    public Long getSeq() { return seq; }
    public UUID getId() { return id; }
    public Instant getOccurredAt() { return occurredAt; }
    public String getActorAccountId() { return actorAccountId; }
    public ActorKind getActorKind() { return actorKind; }
    public UUID getProjectId() { return projectId; }
    public String getAction() { return action; }
    public String getTargetType() { return targetType; }
    public String getTargetId() { return targetId; }
    public String getDetails() { return details; }
    public String getPrevHash() { return prevHash; }
    public String getHash() { return hash; }
}
