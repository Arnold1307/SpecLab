package de.acme.speclab.cycle.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "cycle")
public class Cycle {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "project_id") private UUID projectId;
    private String name;
    @Column(name = "starts_on") private LocalDate startsOn;
    @Column(name = "ends_on") private LocalDate endsOn;
    private String state;
    @Column(name = "closed_at") private Instant closedAt;
    @Column(name = "created_at") private Instant createdAt = Instant.now();

    protected Cycle() {}

    public Cycle(UUID projectId, String name, LocalDate startsOn, LocalDate endsOn) {
        this.projectId = projectId;
        this.name = name;
        this.startsOn = startsOn;
        this.endsOn = endsOn;
        this.state = "PLANNED";
    }

    public void start() { this.state = "ACTIVE"; }
    public void close() { this.state = "CLOSED"; this.closedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getProjectId() { return projectId; }
    public String getName() { return name; }
    public LocalDate getStartsOn() { return startsOn; }
    public LocalDate getEndsOn() { return endsOn; }
    public String getState() { return state; }
}
