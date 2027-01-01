package de.acme.speclab.acceptance.domain;

import de.acme.speclab.shared.Role;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.spec.domain.SpecVersion;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(name = "acceptance", uniqueConstraints = @UniqueConstraint(columnNames = {"spec_version_id", "persona_id"}))
public class Acceptance {
    public enum Status {
        PENDING, ACCEPTED, RETEST_NEEDED
    }

    @Id private UUID id;
    @ManyToOne(fetch = LAZY) private SpecVersion specVersion;
    @Enumerated(STRING) private Role role;
    @ManyToOne(fetch = LAZY) private Persona persona;
    @Enumerated(STRING) private Status status = Status.PENDING;
    private LocalDateTime acceptedAt;
    private String retestReason;
    private String comment = "";
    @Version private long version;

    public Acceptance() {}
    public Acceptance(SpecVersion spec, Role role, Persona persona) {
        this.id = UUID.randomUUID();
        this.specVersion = spec;
        this.role = role;
        this.persona = persona;
    }

    // Getters and setters
    public UUID getId() { return id; }
    public SpecVersion getSpecVersion() { return specVersion; }
    public Role getRole() { return role; }
    public void setRole(Role role) { this.role = role; }
    public Persona getPersona() { return persona; }
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }
    public LocalDateTime getAcceptedAt() { return acceptedAt; }
    public void setAcceptedAt(LocalDateTime acceptedAt) { this.acceptedAt = acceptedAt; }
    public String getRetestReason() { return retestReason; }
    public void setRetestReason(String retestReason) { this.retestReason = retestReason; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public long getVersion() { return version; }
}
