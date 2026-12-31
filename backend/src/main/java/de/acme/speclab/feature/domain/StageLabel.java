package de.acme.speclab.feature.domain;

import de.acme.speclab.shared.Stage;
import jakarta.persistence.*;
import java.util.UUID;

/** Eigener Spaltenname einer Board-Phase in einem Projekt. Fehlt der Eintrag, gilt der Standardname. */
@Entity
@Table(name = "stage_label")
public class StageLabel {
    @Id private UUID id = UUID.randomUUID();
    @Column(name = "project_id") private UUID projectId;
    @Enumerated(EnumType.STRING) private Stage stage;
    private String label;

    protected StageLabel() {}

    public StageLabel(UUID projectId, Stage stage, String label) {
        this.projectId = projectId;
        this.stage = stage;
        this.label = label;
    }

    public void rename(String newLabel) { this.label = newLabel; }

    public UUID getProjectId() { return projectId; }
    public Stage getStage() { return stage; }
    public String getLabel() { return label; }
}
