package de.acme.speclab.project.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.project.application.ProjectService;
import de.acme.speclab.project.domain.Project;
import de.acme.speclab.project.domain.ProjectGroupMapping;
import de.acme.speclab.project.domain.ProjectMembership;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService projectService;
    private final ProjectAccess projectAccess;
    private final CurrentPersona currentPersona;

    public ProjectController(ProjectService projectService,
                             ProjectAccess projectAccess,
                             CurrentPersona currentPersona) {
        this.projectService = projectService;
        this.projectAccess = projectAccess;
        this.currentPersona = currentPersona;
    }

    public record ProjectView(UUID id, String key, String name, String description,
                              String defaultWorkflowTemplate, boolean archived,
                              Instant createdAt, Instant updatedAt) {
        public static ProjectView of(Project p) {
            return new ProjectView(p.getId(), p.getKey(), p.getName(), p.getDescription(),
                    p.getDefaultWorkflowTemplate(), p.isArchived(), p.getCreatedAt(), p.getUpdatedAt());
        }
    }

    public record ProjectDetailView(UUID id, String key, String name, String description,
                                    String defaultWorkflowTemplate, boolean archived,
                                    Instant createdAt, Instant updatedAt,
                                    Set<ProjectRole> myRoles) {
        public static ProjectDetailView of(Project p, Set<ProjectRole> myRoles) {
            return new ProjectDetailView(p.getId(), p.getKey(), p.getName(), p.getDescription(),
                    p.getDefaultWorkflowTemplate(), p.isArchived(), p.getCreatedAt(), p.getUpdatedAt(), myRoles);
        }
    }

    public record CreateProjectRequest(String key, String name, String description, String defaultWorkflowTemplate) {}
    public record MemberRequest(String personaId, Set<ProjectRole> roles) {}
    public record ProjectMembershipView(UUID projectId, String personaId, Set<ProjectRole> roles, String source) {
        public static ProjectMembershipView of(ProjectMembership m) {
            return new ProjectMembershipView(m.getProjectId(), m.getPersonaId(), m.getRoles(), m.getSource());
        }
    }
    public record MappingRequest(String idpGroup, Set<ProjectRole> roles) {}
    public record MappingView(UUID projectId, String idpGroup, Set<ProjectRole> roles) {
        public static MappingView of(ProjectGroupMapping m) {
            return new MappingView(m.getProjectId(), m.getIdpGroup(), m.getRoles());
        }
    }

    @GetMapping
    public List<ProjectView> listAccessibleProjects(Authentication auth) {
        String personaId = currentPersona.get().id();
        boolean isOrgAdmin = isOrgAdmin(auth);
        return projectService.listProjectsForPersona(personaId, isOrgAdmin || isAuditor(auth)).stream()
                .map(ProjectView::of)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectView createProject(@RequestBody CreateProjectRequest req, Authentication auth) {
        String personaId = currentPersona.get().id();
        Project created = projectService.createProject(
                req.key(),
                req.name(),
                req.description(),
                req.defaultWorkflowTemplate(),
                personaId
        );
        return ProjectView.of(created);
    }

    @GetMapping("/{id}")
    public ProjectDetailView getProject(@PathVariable UUID id, Authentication auth) {
        String personaId = currentPersona.get().id();
        boolean isOrgAdmin = isOrgAdmin(auth);
        projectAccess.checkAccess(id, personaId, isOrgAdmin || isAuditor(auth));
        Project project = projectService.findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found"));

        Set<ProjectRole> myRoles = projectAccess.getEffectiveRoles(id, personaId, isOrgAdmin);
        return ProjectDetailView.of(project, myRoles);
    }

    @GetMapping("/{id}/members")
    public List<ProjectMembershipView> getMembers(@PathVariable UUID id, Authentication auth) {
        verifyReadAccess(id, auth);
        return projectService.getMemberships(id).stream()
                .map(ProjectMembershipView::of)
                .toList();
    }

    @PostMapping("/{id}/members")
    public void addOrUpdateMember(@PathVariable UUID id, @RequestBody MemberRequest req, Authentication auth) {
        verifyProjectAdmin(id, auth);
        projectService.addOrUpdateMembership(id, req.personaId(), req.roles(), "MANUAL");
    }

    @DeleteMapping("/{id}/members/{personaId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMember(@PathVariable UUID id, @PathVariable String personaId, Authentication auth) {
        verifyProjectAdmin(id, auth);
        projectService.removeMembership(id, personaId);
    }

    @GetMapping("/{id}/mappings")
    public List<MappingView> getMappings(@PathVariable UUID id, Authentication auth) {
        verifyProjectAdmin(id, auth);
        return projectService.getGroupMappings(id).stream()
                .map(MappingView::of)
                .toList();
    }

    @PostMapping("/{id}/mappings")
    public void addOrUpdateMapping(@PathVariable UUID id, @RequestBody MappingRequest req, Authentication auth) {
        verifyProjectAdmin(id, auth);
        projectService.addOrUpdateGroupMapping(id, req.idpGroup(), req.roles());
    }

    @DeleteMapping("/{id}/mappings/{idpGroup}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeMapping(@PathVariable UUID id, @PathVariable String idpGroup, Authentication auth) {
        verifyProjectAdmin(id, auth);
        projectService.removeGroupMapping(id, idpGroup);
    }

    private void verifyReadAccess(UUID projectId, Authentication auth) {
        String personaId = currentPersona.get().id();
        boolean isOrgAdmin = isOrgAdmin(auth);
        projectAccess.checkAccess(projectId, personaId, isOrgAdmin);
    }

    private void verifyProjectAdmin(UUID projectId, Authentication auth) {
        String personaId = currentPersona.get().id();
        boolean isOrgAdmin = isOrgAdmin(auth);
        if (!projectAccess.hasRole(projectId, personaId, ProjectRole.PROJECT_ADMIN, isOrgAdmin)) {
            throw new AccessDeniedException("Requires PROJECT_ADMIN or Organization Admin");
        }
    }

    private boolean isOrgAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }

    private boolean isAuditor(Authentication auth) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_AUDITOR".equals(a.getAuthority()));
    }
}
