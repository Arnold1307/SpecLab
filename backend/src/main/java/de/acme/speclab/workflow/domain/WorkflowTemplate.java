package de.acme.speclab.workflow.domain;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.ColumnTransformer;

@Entity
@Table(name = "workflow_templates")
public class WorkflowTemplate {
    @Id private UUID id;
    @Column(name = "template_key", unique = true) private String templateKey;
    private String name;
    private String version;
    @ColumnTransformer(write = "?::jsonb")
    @Column(name = "definition", columnDefinition = "jsonb") private String definition;
    @Column(name = "created_at") private Instant createdAt;
    @Column(name = "updated_at") private Instant updatedAt;

    protected WorkflowTemplate() {}
    public WorkflowTemplate(UUID id, String templateKey, String name, String version,
                            String definition, Instant createdAt, Instant updatedAt) {
        this.id = id != null ? id : UUID.randomUUID(); this.templateKey = templateKey; this.name = name; this.version = version;
        this.definition = definition; this.createdAt = createdAt; this.updatedAt = updatedAt;
    }

    public UUID getId() { return id; }
    public String getTemplateKey() { return templateKey; }
    public String getName() { return name; }
    public String getVersion() { return version; }
    public String getDefinition() { return definition; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
