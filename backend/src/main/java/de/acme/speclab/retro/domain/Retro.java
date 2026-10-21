package de.acme.speclab.retro.domain;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Entity
@Table(name = "retro")
public class Retro {
    @Id
    private UUID id;

    @Column(name = "work_item_id", nullable = false)
    private UUID workItemId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "started_by", nullable = false, length = 32)
    private String startedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "model_provider", length = 64)
    private String modelProvider;

    @Column(name = "model_name", length = 128)
    private String modelName;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "retro_id", nullable = false)
    @OrderBy("seq")
    private List<RetroNote> notes = new ArrayList<>();

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true)
    @JoinColumn(name = "retro_id", nullable = false)
    @OrderBy("seq")
    private List<RetroFinding> findings = new ArrayList<>();

    protected Retro() {}

    public Retro(UUID workItemId, UUID projectId, String startedBy, String modelProvider, String modelName) {
        this.id = UUID.randomUUID();
        this.workItemId = workItemId;
        this.projectId = projectId;
        this.startedBy = startedBy;
        this.createdAt = Instant.now();
        this.modelProvider = modelProvider;
        this.modelName = modelName;
    }

    public RetroNote addNote(String text, String source) {
        RetroNote n = new RetroNote(notes.size() + 1, text, source);
        notes.add(n);
        return n;
    }

    public RetroFinding addFinding(String text, List<String> refs) {
        RetroFinding f = new RetroFinding(findings.size() + 1, text, refs);
        findings.add(f);
        return f;
    }

    public UUID getId() { return id; }
    public UUID getWorkItemId() { return workItemId; }
    public UUID getProjectId() { return projectId; }
    public String getStartedBy() { return startedBy; }
    public Instant getCreatedAt() { return createdAt; }
    public String getModelProvider() { return modelProvider; }
    public String getModelName() { return modelName; }
    public List<RetroNote> getNotes() { return notes; }
    public List<RetroFinding> getFindings() { return findings; }
}
