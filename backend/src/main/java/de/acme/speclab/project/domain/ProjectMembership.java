package de.acme.speclab.project.domain;

import de.acme.speclab.project.ProjectRole;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(
        name = "project_membership",
        uniqueConstraints = @UniqueConstraint(name = "uq_project_membership", columnNames = {"project_id", "persona_id"})
)
public class ProjectMembership {

    @Id
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "persona_id", nullable = false, length = 32)
    private String personaId;

    @Convert(converter = ProjectRoleSetConverter.class)
    @Column(nullable = false, length = 255)
    private Set<ProjectRole> roles = new HashSet<>();

    @Column(nullable = false, length = 32)
    private String source;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ProjectMembership() {}

    public ProjectMembership(UUID projectId, String personaId, Set<ProjectRole> roles, String source) {
        this.id = UUID.randomUUID();
        this.projectId = projectId;
        this.personaId = personaId;
        this.roles = roles != null ? new HashSet<>(roles) : new HashSet<>();
        this.source = source != null ? source : "MANUAL";
        this.createdAt = Instant.now();
    }

    public UUID getId() {
        return id;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public String getPersonaId() {
        return personaId;
    }

    public Set<ProjectRole> getRoles() {
        return Collections.unmodifiableSet(roles);
    }

    public void setRoles(Set<ProjectRole> roles) {
        this.roles = roles != null ? new HashSet<>(roles) : new HashSet<>();
    }

    public void addRole(ProjectRole role) {
        if (role != null) {
            this.roles.add(role);
        }
    }

    public boolean hasRole(ProjectRole role) {
        return roles.contains(role);
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
