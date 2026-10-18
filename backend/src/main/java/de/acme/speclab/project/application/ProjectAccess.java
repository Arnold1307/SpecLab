package de.acme.speclab.project.application;

import de.acme.speclab.project.domain.Project;
import de.acme.speclab.project.domain.ProjectMembership;
import de.acme.speclab.project.domain.ProjectRole;
import de.acme.speclab.project.infrastructure.ProjectMembershipRepository;
import de.acme.speclab.project.infrastructure.ProjectRepository;
import de.acme.speclab.shared.NotFoundException;
import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service("projectAccess")
@Transactional(readOnly = true)
public class ProjectAccess {

    private final ProjectRepository projects;
    private final ProjectMembershipRepository memberships;

    public ProjectAccess(ProjectRepository projects, ProjectMembershipRepository memberships) {
        this.projects = projects;
        this.memberships = memberships;
    }

    public boolean canAccess(UUID projectId, String personaId, boolean isOrgAdmin) {
        if (projectId == null) {
            return false;
        }
        return projects.findById(projectId)
                .filter(project -> checkProjectAccess(project, personaId, isOrgAdmin))
                .isPresent();
    }

    public boolean canAccess(String projectKey, String personaId, boolean isOrgAdmin) {
        if (projectKey == null || projectKey.isBlank()) {
            return false;
        }
        return projects.findByKey(projectKey.trim().toUpperCase())
                .filter(project -> checkProjectAccess(project, personaId, isOrgAdmin))
                .isPresent();
    }

    private boolean checkProjectAccess(Project proj, String personaId, boolean isOrgAdmin) {
        if (proj == null || proj.isArchived()) {
            return false;
        }
        if (isOrgAdmin) {
            return true;
        }
        if (personaId == null || personaId.isBlank()) {
            return false;
        }
        return memberships.findByProjectIdAndPersonaId(proj.getId(), personaId).isPresent();
    }

    /**
     * Checks if user has access. Throws {@link NotFoundException} (not 403) to prevent enumeration of project names.
     */
    public void checkAccess(UUID projectId, String personaId, boolean isOrgAdmin) {
        if (!canAccess(projectId, personaId, isOrgAdmin)) {
            throw new NotFoundException("Projekt nicht gefunden.");
        }
    }

    /**
     * Checks if user has access by project key. Throws {@link NotFoundException} (not 403) to prevent enumeration.
     */
    public void checkAccess(String projectKey, String personaId, boolean isOrgAdmin) {
        if (!canAccess(projectKey, personaId, isOrgAdmin)) {
            throw new NotFoundException("Projekt nicht gefunden.");
        }
    }

    public boolean hasRole(UUID projectId, String personaId, ProjectRole role, boolean isOrgAdmin) {
        if (role == null || !canAccess(projectId, personaId, isOrgAdmin)) {
            return false;
        }
        if (isOrgAdmin) {
            return true;
        }
        return memberships.findByProjectIdAndPersonaId(projectId, personaId)
                .map(m -> m.hasRole(role) || m.hasRole(ProjectRole.PROJECT_ADMIN))
                .orElse(false);
    }

    public boolean hasRole(String projectKey, String personaId, ProjectRole role, boolean isOrgAdmin) {
        if (projectKey == null || projectKey.isBlank()) {
            return false;
        }
        return projects.findByKey(projectKey.trim().toUpperCase())
                .map(p -> hasRole(p.getId(), personaId, role, isOrgAdmin))
                .orElse(false);
    }

    public Set<ProjectRole> getEffectiveRoles(UUID projectId, String personaId, boolean isOrgAdmin) {
        if (!canAccess(projectId, personaId, isOrgAdmin)) {
            return Set.of();
        }
        if (isOrgAdmin) {
            return EnumSet.allOf(ProjectRole.class);
        }
        return memberships.findByProjectIdAndPersonaId(projectId, personaId)
                .map(ProjectMembership::getRoles)
                .orElse(Set.of());
    }
}
