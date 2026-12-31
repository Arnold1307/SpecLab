package de.acme.speclab.search.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.search.application.SearchService;
import de.acme.speclab.search.application.SearchService.SearchHit;
import de.acme.speclab.shared.WorkItemAccess;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class SearchController {

    private final SearchService search;
    private final ProjectAccess projectAccess;
    private final WorkItemAccess workItemAccess;
    private final CurrentPersona currentPersona;

    public SearchController(SearchService search, ProjectAccess projectAccess, WorkItemAccess workItemAccess,
                            CurrentPersona currentPersona) {
        this.search = search;
        this.projectAccess = projectAccess;
        this.workItemAccess = workItemAccess;
        this.currentPersona = currentPersona;
    }

    /** Searches accepted knowledge and approved specs of one project. Membership is checked for that project only. */
    @GetMapping("/api/projects/{projectId}/search")
    public List<SearchHit> search(@PathVariable UUID projectId,
                                  @RequestParam(defaultValue = "") String q,
                                  @RequestParam(required = false) String type,
                                  @RequestParam(defaultValue = "20") int limit,
                                  Authentication auth) {
        String personaId = currentPersona.get().id();
        projectAccess.checkAccess(projectId, personaId, isOrgAdmin(auth));
        workItemAccess.checkProject(projectId);
        workItemAccess.requireTokenScope("project:read");
        return search.search(projectId, q, type, limit);
    }

    private boolean isOrgAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream().anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
