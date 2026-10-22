package de.acme.speclab.review.domain;

import de.acme.speclab.shared.Role;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "approval")
public class Approval {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "spec_version_id") private UUID specVersionId;
    @Column(name = "persona_id") private String personaId;
    @Enumerated(EnumType.STRING) private Role role;
    private String verdict;
    private String comment;
    private Instant at = Instant.now();

    protected Approval() {}
    private Approval(UUID v, String p, Role r, String verdict, String comment) {
        this.specVersionId = v; this.personaId = p; this.role = r; this.verdict = verdict; this.comment = comment;
    }
    public static Approval approve(UUID v, String p, Role r, String comment) { return new Approval(v, p, r, "APPROVED", comment); }
    public static Approval requestChanges(UUID v, String p, Role r, String comment) { return new Approval(v, p, r, "CHANGES_REQUESTED", comment); }

    public UUID getSpecVersionId() { return specVersionId; }
    public java.util.UUID getId() { return id; }
    public String getPersonaId() { return personaId; }
    public Role getRole() { return role; }
    public String getVerdict() { return verdict; }
    public String getComment() { return comment; }
    public Instant getAt() { return at; }
    public boolean isApproved() { return "APPROVED".equals(verdict); }
}
