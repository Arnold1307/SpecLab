package de.acme.speclab.access;

import de.acme.speclab.shared.WorkItemAccess;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaPrincipal;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.shared.NotFoundException;
import java.util.Arrays;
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
        if (auth.getPrincipal() instanceof PersonaPrincipal principal && principal.apiToken()
                && !projectId.equals(principal.tokenProjectId())) {
            throw new NotFoundException("Projekt nicht gefunden.");
        }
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

    public void requireTokenScope(String scope) {
        Authentication auth = authentication();
        if (auth.getPrincipal() instanceof PersonaPrincipal principal && principal.apiToken()
                && !principal.tokenScopes().contains(scope)) {
            throw new AccessDeniedException("Dem API-Token fehlt der Scope " + scope + ".");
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
