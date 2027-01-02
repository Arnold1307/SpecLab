package de.acme.speclab.project.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaPrincipal;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.project.application.ProjectService;
import de.acme.speclab.project.domain.Project;
import de.acme.speclab.project.domain.ProjectGroupMapping;
import de.acme.speclab.project.domain.ProjectMembership;
import de.acme.speclab.shared.WorkItemAccess;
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
    private final Personas personas;
    private final WorkItemAccess access;

    public ProjectController(ProjectService projectService,
                             ProjectAccess projectAccess,
                             CurrentPersona currentPersona,
                             Personas personas, WorkItemAccess access) {
        this.access = access;
        this.projectService = projectService;
        this.projectAccess = projectAccess;
        this.currentPersona = currentPersona;
        this.personas = personas;
    }

    /** myRoles: Rollen der angemeldeten Person in diesem Projekt (leer, wenn nicht angefragt). */
    public record ProjectView(UUID id, String key, String name, String description,
                              String defaultWorkflowTemplate, boolean archived,
                              Instant createdAt, Instant updatedAt, Set<ProjectRole> myRoles) {
        public static ProjectView of(Project p) {
            return of(p, Set.of());
        }

        public static ProjectView of(Project p, Set<ProjectRole> myRoles) {
            return new ProjectView(p.getId(), p.getKey(), p.getName(), p.getDescription(),
                    p.getDefaultWorkflowTemplate(), p.isArchived(), p.getCreatedAt(), p.getUpdatedAt(), myRoles);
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
    /** Either {@code personaId} (existing persona) or {@code name} + {@code email} must be given. */
    public record MemberRequest(String personaId, String name, String email, Set<ProjectRole> roles) {}
    public record ProjectMembershipView(UUID projectId, String personaId, String personaName, String email,
                                        Set<ProjectRole> roles, String source) {
        public static ProjectMembershipView of(ProjectMembership m, String personaName, String email) {
            return new ProjectMembershipView(m.getProjectId(), m.getPersonaId(), personaName, email,
                    m.getRoles(), m.getSource());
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
        boolean orgAdmin = isOrgAdmin || isAuditor(auth);
        access.requireTokenScope("project:read");
        PersonaPrincipal token = auth != null && auth.getPrincipal() instanceof PersonaPrincipal who && who.apiToken()
                ? who : null;
        return projectService.listProjectsForPersona(personaId, orgAdmin).stream()
                .filter(p -> token == null || p.getId().equals(token.tokenProjectId()))
                .map(p -> ProjectView.of(p, projectAccess.getEffectiveRoles(p.getId(), personaId, isOrgAdmin)))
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
        access.checkToken(id, "project:read");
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
                .map(m -> ProjectMembershipView.of(m,
                        personas.find(m.getPersonaId()).map(PersonaView::name).orElse(null),
                        personas.emailOf(m.getPersonaId()).orElse(null)))
                .toList();
    }

    @PostMapping("/{id}/members")
    public void addOrUpdateMember(@PathVariable UUID id, @RequestBody MemberRequest req, Authentication auth) {
        verifyProjectAdmin(id, auth);
        if (req.personaId() != null && !req.personaId().isBlank()) {
            projectService.addOrUpdateMembership(id, req.personaId(), req.roles(), "MANUAL");
        } else {
            projectService.addMemberByContact(id, req.name(), req.email(), req.roles());
        }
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
        access.checkToken(projectId, "project:read");
        projectAccess.checkAccess(projectId, personaId, isOrgAdmin);
    }

    private void verifyProjectAdmin(UUID projectId, Authentication auth) {
        String personaId = currentPersona.get().id();
        boolean isOrgAdmin = isOrgAdmin(auth);
        access.checkToken(projectId, "project:read");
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
