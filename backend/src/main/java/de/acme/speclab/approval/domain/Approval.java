package de.acme.speclab.approval.domain;

import de.acme.speclab.shared.Role;
import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.spec.domain.SpecVersion;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.FetchType.LAZY;
import static java.time.LocalDateTime.now;

// Hinweis: Die Tabelle heißt "gate1_approval" statt "approval", weil die Stufe-1-Tabelle
// "approval" (V1__schema.sql) bereits vom review-Modul (de.acme.speclab.review.domain.Approval)
// belegt ist. Aus demselben Grund braucht die Entity einen expliziten JPA-Entity-Namen
// ("Gate1Approval"), da Hibernate sonst zwei Entity-Klassen mit dem einfachen Namen "Approval"
// (aus unterschiedlichen Packages) als Namenskollision ablehnt. Siehe task-1-report.md.
@Entity(name = "Gate1Approval")
@Table(name = "gate1_approval", uniqueConstraints = @UniqueConstraint(columnNames = {"spec_version_id", "persona_id"}))
public class Approval {
    @Id private UUID id;
    @ManyToOne(fetch = LAZY) private SpecVersion specVersion;
    @Enumerated(STRING) private Role role;
    @ManyToOne(fetch = LAZY) private Persona persona;
    private LocalDateTime approvedAt;
    private String comment = "";
    @Version private long version;

    public Approval() {}
    public Approval(SpecVersion spec, Role role, Persona persona) {
        this.id = UUID.randomUUID();
        this.specVersion = spec;
        this.role = role;
        this.persona = persona;
        this.approvedAt = now();
    }

    // Getters and setters
    public UUID getId() { return id; }
    public SpecVersion getSpecVersion() { return specVersion; }
    public Role getRole() { return role; }
    public Persona getPersona() { return persona; }
    public LocalDateTime getApprovedAt() { return approvedAt; }
    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }
    public long getVersion() { return version; }
}
