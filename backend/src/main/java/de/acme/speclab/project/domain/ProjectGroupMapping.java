package de.acme.speclab.project.domain;

import de.acme.speclab.project.ProjectRole;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Entity
@Table(
        name = "project_group_mapping",
        uniqueConstraints = @UniqueConstraint(name = "uq_project_group_mapping", columnNames = {"project_id", "idp_group"})
)
public class ProjectGroupMapping {

    @Id
    private UUID id;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "idp_group", nullable = false, length = 128)
    private String idpGroup;

    @Convert(converter = ProjectRoleSetConverter.class)
    @Column(nullable = false, length = 255)
    private Set<ProjectRole> roles = new HashSet<>();

    protected ProjectGroupMapping() {}

    public ProjectGroupMapping(UUID projectId, String idpGroup, Set<ProjectRole> roles) {
        this.id = UUID.randomUUID();
        this.projectId = projectId;
        this.idpGroup = idpGroup;
        this.roles = roles != null ? new HashSet<>(roles) : new HashSet<>();
    }

    public UUID getId() {
        return id;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public String getIdpGroup() {
        return idpGroup;
    }

    public Set<ProjectRole> getRoles() {
        return Collections.unmodifiableSet(roles);
    }

    public void setRoles(Set<ProjectRole> roles) {
        this.roles = roles != null ? new HashSet<>(roles) : new HashSet<>();
    }
}
