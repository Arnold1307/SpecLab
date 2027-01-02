package de.acme.speclab.access;

import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.WorkItemAccess;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaPrincipal;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.project.ProjectRole;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

/** Session and project-token checks for work-item endpoints. Authorize before starting async work. */
@Service
public class WorkItemAccessService implements WorkItemAccess {
    private final WorkItems items;
    private final ProjectAccess projects;
    private final CurrentPersona persona;

    public WorkItemAccessService(WorkItems items, ProjectAccess projects, CurrentPersona persona) {
        this.items = items;
        this.projects = projects;
        this.persona = persona;
    }

    public WorkItemView read(String key) { return check(items.get(key)); }
    public WorkItemView read(UUID id) { return check(items.getById(id)); }

    public WorkItemView require(String key, String... roles) {
        WorkItemView item = read(key);
        requireProject(item.projectId(), roles);
        return item;
    }

    public WorkItemView require(UUID id, String... roles) {
        WorkItemView item = read(id);
        requireProject(item.projectId(), roles);
        return item;
    }

    private WorkItemView check(WorkItemView item) {
        checkProject(item.projectId());
        return item;
    }

    public void checkProject(UUID projectId) {
        Authentication auth = authentication();
        checkTokenProject(auth, projectId);
        projects.checkAccess(projectId, persona.get().id(), isOrgAdmin(auth));
    }

    public void requireProject(UUID projectId, String... roles) {
        checkProject(projectId);
        Authentication auth = authentication();
        if (roles == null || roles.length == 0 || !projects.hasAnyRole(projectId, persona.get().id(),
                Arrays.stream(roles).map(ProjectRole::valueOf).collect(java.util.stream.Collectors.toSet()), isOrgAdmin(auth))) {
            throw new AccessDeniedException("Diese Aktion ist für deine Projektrolle nicht verfügbar.");
        }
    }

    /** Projektrollen, die Karten im Board verschieben dürfen. PO und VIEWER sind lesend. */
    private static final Set<ProjectRole> MOVE_ROLES = EnumSet.of(
            ProjectRole.RE, ProjectRole.BA, ProjectRole.DEV, ProjectRole.QA,
            ProjectRole.REVIEWER, ProjectRole.PROJECT_ADMIN);

    /**
     * Features, die die Person im angegebenen Projekt sehen darf. Ohne Projekt: alle Projekte,
     * in denen sie Mitglied ist. Ein API-Token sieht nur sein Projekt.
     */
    public List<WorkItemView> visibleItems(UUID projectId) {
        // Tickets im Posteingang gehören noch nicht ins Team: Board, Mein Tag, Posteingang und Workflow-Board lassen sie aus.
        Set<UUID> triaged = items.triageOpenIds();
        return visibleIncludingTriage(projectId).stream().filter(w -> !triaged.contains(w.id())).toList();
    }

    /** Wie visibleItems, aber mit den Tickets im Posteingang. Nur der Posteingang selbst braucht sie. */
    public List<WorkItemView> visibleIncludingTriage(UUID projectId) {
        Authentication auth = authentication();
        if (auth.getPrincipal() instanceof PersonaPrincipal principal && principal.apiToken()) {
            return items.findByProjectId(principal.tokenProjectId()).stream()
                    .filter(w -> projectId == null || projectId.equals(w.projectId())).toList();
        }
        if (projectId != null) {
            checkProject(projectId);
            return items.findByProjectId(projectId);
        }
        Set<UUID> ids = projects.accessibleProjectIds(persona.get().id(), isOrgAdmin(auth));
        return items.all().stream().filter(w -> ids.contains(w.projectId())).toList();
    }

    /** Darf die Person im Projekt Karten verschieben? (Projektrolle, nicht die globale Persona-Rolle.) */
    public boolean mayMoveCards(UUID projectId) {
        checkProject(projectId);
        Authentication auth = authentication();
        return projects.getEffectiveRoles(projectId, persona.get().id(), isOrgAdmin(auth)).stream()
                .anyMatch(MOVE_ROLES::contains);
    }

    /** Rollen der Person im Projekt, soweit sie als Persona-Rolle (RE, DEV, QA, …) geführt werden. */
    public Set<Role> rolesIn(UUID projectId) {
        checkProject(projectId);
        Authentication auth = authentication();
        Set<Role> roles = EnumSet.noneOf(Role.class);
        for (ProjectRole r : projects.getEffectiveRoles(projectId, persona.get().id(), isOrgAdmin(auth))) {
            for (Role candidate : Role.values()) {
                if (candidate.name().equals(r.name())) roles.add(candidate);
            }
        }
        return roles;
    }

    public void requireTokenScope(String scope) {
        Authentication auth = authentication();
        if (auth.getPrincipal() instanceof PersonaPrincipal principal && principal.apiToken()
                && !principal.tokenScopes().contains(scope)) {
            throw new AccessDeniedException("Dem API-Token fehlt der Scope " + scope + ".");
        }
    }

    public void checkToken(UUID projectId, String scope) {
        checkTokenProject(authentication(), projectId);
        requireTokenScope(scope);
    }

    private static void checkTokenProject(Authentication auth, UUID projectId) {
        if (auth.getPrincipal() instanceof PersonaPrincipal principal && principal.apiToken()
                && !projectId.equals(principal.tokenProjectId())) {
            throw new NotFoundException("Projekt nicht gefunden.");
        }
    }

    private static Authentication authentication() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) throw new AccessDeniedException("Bitte anmelden.");
        return auth;
    }

    private static boolean isOrgAdmin(Authentication auth) {
        return auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
