package de.acme.speclab.archive.domain;

import de.acme.speclab.persona.domain.Persona;
import de.acme.speclab.spec.domain.SpecVersion;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.FetchType.LAZY;
import static java.time.LocalDateTime.now;

@Entity
@Table(name = "changelog")
public class ChangelogEntry {
    public enum EntryType {
        CREATED("Spec erstellt"),
        APPROVED("Freigegeben"),
        ACCEPTED("Akzeptiert"),
        RELEASED("Freigegeben live"),
        UPDATED("Überarbeitet");

        public final String label;
        EntryType(String label) { this.label = label; }
    }

    @Id private UUID id;
    @ManyToOne(fetch = LAZY) private SpecVersion specVersion;
    private String title;
    private String description;
    @ManyToOne(fetch = LAZY) @JoinColumn(name = "changed_by") private Persona changedBy;
    private LocalDateTime changedAt;
    @Enumerated(STRING) private EntryType entryType;

    public ChangelogEntry() {}
    public ChangelogEntry(SpecVersion spec, EntryType type, String title, String description, Persona by) {
        this.id = UUID.randomUUID();
        this.specVersion = spec;
        this.entryType = type;
        this.title = title;
        this.description = description;
        this.changedBy = by;
        this.changedAt = now();
    }

    // Getters
    public UUID getId() { return id; }
    public SpecVersion getSpecVersion() { return specVersion; }
    public String getTitle() { return title; }
    public String getDescription() { return description; }
    public Persona getChangedBy() { return changedBy; }
    public LocalDateTime getChangedAt() { return changedAt; }
    public EntryType getEntryType() { return entryType; }
}
