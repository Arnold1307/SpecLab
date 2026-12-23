package de.acme.speclab.roadmap.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "milestone")
public class Milestone {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "project_id") private UUID projectId;
    private String name;
    private String description;
    @Column(name = "target_on") private LocalDate targetOn;
    @Column(name = "created_at") private Instant createdAt = Instant.now();

    protected Milestone() {}

    public Milestone(UUID projectId, String name, String description, LocalDate targetOn) {
        this.projectId = projectId;
        this.name = name;
        this.description = description;
        this.targetOn = targetOn;
    }

    public void change(String name, String description, LocalDate targetOn) {
        this.name = name;
        this.description = description;
        this.targetOn = targetOn;
    }

    public UUID getId() { return id; }
    public UUID getProjectId() { return projectId; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public LocalDate getTargetOn() { return targetOn; }
}
