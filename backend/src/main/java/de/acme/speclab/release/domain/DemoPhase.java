package de.acme.speclab.release.domain;

import de.acme.speclab.persona.domain.Persona;
import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.util.UUID;

import static jakarta.persistence.EnumType.STRING;
import static jakarta.persistence.FetchType.LAZY;

@Entity
@Table(name = "demo_phase")
public class DemoPhase {
    public enum Phase {
        DESIGN_REVIEW, BUILD, DEPLOY
    }

    @Id private UUID id;
    @ManyToOne(fetch = LAZY) private Release release;
    @Enumerated(STRING) private Phase phase;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    @ManyToOne(fetch = LAZY) private Persona persona;
    private String simulatorNotes;
    @Version private long version;

    public DemoPhase() {}
    public DemoPhase(Release release, Phase phase) {
        this.id = UUID.randomUUID();
        this.release = release;
        this.phase = phase;
        this.startedAt = LocalDateTime.now();
    }

    // Getters and setters
    public UUID getId() { return id; }
    public Release getRelease() { return release; }
    public Phase getPhase() { return phase; }
    public LocalDateTime getStartedAt() { return startedAt; }
    public LocalDateTime getCompletedAt() { return completedAt; }
    public void setCompletedAt(LocalDateTime completedAt) { this.completedAt = completedAt; }
    public Persona getPersona() { return persona; }
    public void setPersona(Persona persona) { this.persona = persona; }
    public String getSimulatorNotes() { return simulatorNotes; }
    public void setSimulatorNotes(String notes) { this.simulatorNotes = notes; }
    public long getVersion() { return version; }
}
