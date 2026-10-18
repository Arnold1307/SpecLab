package de.acme.speclab.project.application;

import de.acme.speclab.project.domain.Project;
import de.acme.speclab.project.domain.ProjectGroupMapping;
import de.acme.speclab.project.domain.ProjectMembership;
import de.acme.speclab.project.domain.ProjectRole;
import de.acme.speclab.project.infrastructure.ProjectGroupMappingRepository;
import de.acme.speclab.project.infrastructure.ProjectMembershipRepository;
import de.acme.speclab.project.infrastructure.ProjectRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ProjectService {

    private final ProjectRepository projects;
    private final ProjectMembershipRepository memberships;
    private final ProjectGroupMappingRepository groupMappings;

    public ProjectService(ProjectRepository projects,
                          ProjectMembershipRepository memberships,
                          ProjectGroupMappingRepository groupMappings) {
        this.projects = projects;
        this.memberships = memberships;
        this.groupMappings = groupMappings;
    }

    public Project createProject(String key, String name, String description,
                                 String defaultWorkflowTemplate, String creatorPersonaId) {
        if (key == null || key.isBlank()) {
            throw new DomainRuleViolation("Project key cannot be empty");
        }
        String normalizedKey = key.trim().toUpperCase();
        if (projects.existsByKey(normalizedKey)) {
            throw new DomainRuleViolation("Project key '" + normalizedKey + "' already exists");
        }
        if (name == null || name.isBlank()) {
            throw new DomainRuleViolation("Project name cannot be empty");
        }

        Project project = new Project(normalizedKey, name, description, defaultWorkflowTemplate);
        Project saved = projects.save(project);

        if (creatorPersonaId != null && !creatorPersonaId.isBlank()) {
            Set<ProjectRole> creatorRoles = EnumSet.of(ProjectRole.PROJECT_ADMIN, ProjectRole.VIEWER);
            ProjectMembership membership = new ProjectMembership(saved.getId(), creatorPersonaId, creatorRoles, "MANUAL");
            memberships.save(membership);
        }

        return saved;
    }

    @Transactional(readOnly = true)
    public Optional<Project> findByKey(String key) {
        if (key == null || key.isBlank()) {
            return Optional.empty();
        }
        return projects.findByKey(key.trim().toUpperCase());
    }

    @Transactional(readOnly = true)
    public Optional<Project> findById(UUID id) {
        if (id == null) {
            return Optional.empty();
        }
        return projects.findById(id);
    }

    @Transactional(readOnly = true)
    public List<Project> listProjectsForPersona(String personaId, boolean isOrgAdmin) {
        if (isOrgAdmin) {
            return projects.findAllByArchivedFalse();
        }
        if (personaId == null || personaId.isBlank()) {
            return List.of();
        }
        List<ProjectMembership> userMemberships = memberships.findByPersonaId(personaId);
        List<UUID> projectIds = userMemberships.stream()
                .map(ProjectMembership::getProjectId)
                .toList();
        if (projectIds.isEmpty()) {
            return List.of();
        }
        return projects.findAllById(projectIds).stream()
                .filter(p -> !p.isArchived())
                .sorted(Comparator.comparing(Project::getName))
                .toList();
    }

    public void addOrUpdateMembership(UUID projectId, String personaId, Set<ProjectRole> roles, String source) {
        if (projectId == null || personaId == null || personaId.isBlank()) {
            throw new DomainRuleViolation("Project and persona must be specified");
        }
        Optional<ProjectMembership> existing = memberships.findByProjectIdAndPersonaId(projectId, personaId);
        if (existing.isPresent()) {
            ProjectMembership m = existing.get();
            m.setRoles(roles);
            if (source != null) {
                m.setSource(source);
            }
            memberships.save(m);
        } else {
            ProjectMembership m = new ProjectMembership(projectId, personaId, roles, source != null ? source : "MANUAL");
            memberships.save(m);
        }
    }

    public void removeMembership(UUID projectId, String personaId) {
        if (projectId != null && personaId != null) {
            memberships.deleteByProjectIdAndPersonaId(projectId, personaId);
        }
    }

    @Transactional(readOnly = true)
    public List<ProjectMembership> getMemberships(UUID projectId) {
        return projectId == null ? List.of() : memberships.findByProjectId(projectId);
    }

    @Transactional(readOnly = true)
    public Optional<ProjectMembership> getMembership(UUID projectId, String personaId) {
        if (projectId == null || personaId == null) {
            return Optional.empty();
        }
        return memberships.findByProjectIdAndPersonaId(projectId, personaId);
    }

    public void syncIdpGroups(String personaId, Set<String> idpGroups) {
        if (personaId == null || personaId.isBlank()) {
            return;
        }

        // 1. Find all group mappings matching the supplied IdP groups
        List<ProjectGroupMapping> matchedMappings = (idpGroups == null || idpGroups.isEmpty())
                ? List.of()
                : groupMappings.findByIdpGroupIn(idpGroups);

        // Group roles by projectId
        Map<UUID, Set<ProjectRole>> rolesByProject = new HashMap<>();
        for (ProjectGroupMapping mapping : matchedMappings) {
            rolesByProject.computeIfAbsent(mapping.getProjectId(), k -> EnumSet.noneOf(ProjectRole.class))
                    .addAll(mapping.getRoles());
        }

        // 2. Load existing memberships for this persona
        List<ProjectMembership> existing = memberships.findByPersonaId(personaId);
        Map<UUID, ProjectMembership> existingByProject = existing.stream()
                .collect(Collectors.toMap(ProjectMembership::getProjectId, m -> m, (a, b) -> a));

        // 3. For any existing membership with source=GROUP that is no longer in rolesByProject: delete
        for (ProjectMembership m : existing) {
            if ("GROUP".equalsIgnoreCase(m.getSource()) && !rolesByProject.containsKey(m.getProjectId())) {
                memberships.delete(m);
            }
        }

        // 4. For projects that have roles from IdP groups:
        for (Map.Entry<UUID, Set<ProjectRole>> entry : rolesByProject.entrySet()) {
            UUID projId = entry.getKey();
            Set<ProjectRole> newRoles = entry.getValue();

            ProjectMembership current = existingByProject.get(projId);
            if (current != null) {
                // If existing is MANUAL, do we overwrite or keep?
                // Spec says: "Manuelle Mitgliedschaften bleiben unberührt"
                if (!"MANUAL".equalsIgnoreCase(current.getSource())) {
                    current.setRoles(newRoles);
                    current.setSource("GROUP");
                    memberships.save(current);
                }
            } else {
                ProjectMembership m = new ProjectMembership(projId, personaId, newRoles, "GROUP");
                memberships.save(m);
            }
        }
    }

    public void addOrUpdateGroupMapping(UUID projectId, String idpGroup, Set<ProjectRole> roles) {
        if (projectId == null || idpGroup == null || idpGroup.isBlank()) {
            throw new DomainRuleViolation("ProjectId and idpGroup must be provided");
        }
        Optional<ProjectGroupMapping> existing = groupMappings.findByProjectIdAndIdpGroup(projectId, idpGroup);
        if (existing.isPresent()) {
            ProjectGroupMapping mapping = existing.get();
            mapping.setRoles(roles);
            groupMappings.save(mapping);
        } else {
            ProjectGroupMapping mapping = new ProjectGroupMapping(projectId, idpGroup, roles);
            groupMappings.save(mapping);
        }
    }

    public void removeGroupMapping(UUID projectId, String idpGroup) {
        if (projectId != null && idpGroup != null) {
            groupMappings.deleteByProjectIdAndIdpGroup(projectId, idpGroup);
        }
    }

    @Transactional(readOnly = true)
    public List<ProjectGroupMapping> getGroupMappings(UUID projectId) {
        return projectId == null ? List.of() : groupMappings.findByProjectId(projectId);
    }
}
