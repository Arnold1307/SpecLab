package de.acme.speclab.project.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "project")
public class Project {

    @Id
    private UUID id;

    @Column(nullable = false, unique = true, length = 32)
    private String key;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(columnDefinition = "text")
    private String description;

    @Column(name = "default_workflow_template", nullable = false, length = 64)
    private String defaultWorkflowTemplate;

    @Column(name = "repo_path", length = 255)
    private String repoPath;

    @Column(name = "repo_default_branch", length = 128)
    private String repoDefaultBranch;

    @Column(nullable = false)
    private boolean archived;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Project() {}

    public Project(UUID id, String key, String name, String description, String defaultWorkflowTemplate) {
        this.id = id != null ? id : UUID.randomUUID();
        this.key = key != null ? key.trim().toUpperCase() : null;
        this.name = name != null ? name.trim() : null;
        this.description = description;
        this.defaultWorkflowTemplate = defaultWorkflowTemplate != null ? defaultWorkflowTemplate : "standard-approval";
        this.archived = false;
        this.createdAt = Instant.now();
        this.updatedAt = Instant.now();
    }

    public Project(String key, String name, String description, String defaultWorkflowTemplate) {
        this(UUID.randomUUID(), key, name, description, defaultWorkflowTemplate);
    }

    public UUID getId() {
        return id;
    }

    public String getKey() {
        return key;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
        this.updatedAt = Instant.now();
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
        this.updatedAt = Instant.now();
    }

    public String getDefaultWorkflowTemplate() {
        return defaultWorkflowTemplate;
    }

    public void setDefaultWorkflowTemplate(String defaultWorkflowTemplate) {
        this.defaultWorkflowTemplate = defaultWorkflowTemplate;
        this.updatedAt = Instant.now();
    }

    public String getRepoPath() {
        return repoPath;
    }

    public String getRepoDefaultBranch() {
        return repoDefaultBranch;
    }

    public void linkRepo(String repoPath, String repoDefaultBranch) {
        this.repoPath = repoPath;
        this.repoDefaultBranch = repoDefaultBranch;
        this.updatedAt = Instant.now();
    }

    public boolean isArchived() {
        return archived;
    }

    public void setArchived(boolean archived) {
        this.archived = archived;
        this.updatedAt = Instant.now();
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
