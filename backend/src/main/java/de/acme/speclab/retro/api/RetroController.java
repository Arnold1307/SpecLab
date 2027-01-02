package de.acme.speclab.retro.api;

import de.acme.speclab.ai.ModelRef;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.retro.application.RetroService;
import de.acme.speclab.retro.application.RetroView;
import de.acme.speclab.shared.WorkItemAccess;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/work-items/{key}/retros")
public class RetroController {
    private static final Set<ProjectRole> STARTERS =
            EnumSet.of(ProjectRole.PO, ProjectRole.BA, ProjectRole.RE, ProjectRole.DEV, ProjectRole.QA);

    private final RetroService retros;
    private final WorkItems workItems;
    private final ProjectAccess projectAccess;
    private final CurrentPersona currentPersona;
    private final WorkItemAccess access;

    public RetroController(RetroService retros, WorkItems workItems, ProjectAccess projectAccess,
                           CurrentPersona currentPersona, WorkItemAccess access) {
        this.access = access;
        this.retros = retros;
        this.workItems = workItems;
        this.projectAccess = projectAccess;
        this.currentPersona = currentPersona;
    }

    /** Kein Feld für die handelnde Person: sie stammt ausschließlich aus der Sitzung. */
    public record NoteBody(String text, String source) {}

    public record StartRetroRequest(List<NoteBody> notes, ModelRef modelRef) {}

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RetroView start(@PathVariable String key, @RequestBody(required = false) StartRetroRequest request,
                           Authentication auth) {
        WorkItemView item = workItems.get(key);
        PersonaView who = currentPersona.get();
        boolean admin = isOrgAdmin(auth);
        projectAccess.checkAccess(item.projectId(), who.id(), admin);
        if (!projectAccess.hasAnyRole(item.projectId(), who.id(), STARTERS, admin)) {
            throw new AccessDeniedException("Eine Retro darf nur PO, BA, RE, DEV oder QA starten.");
        }
        List<RetroService.NoteRequest> notes = request == null || request.notes() == null ? List.of()
                : request.notes().stream()
                        .map(n -> n == null ? null : new RetroService.NoteRequest(n.text(), n.source())).toList();
        return retros.start(item.id(), notes, request == null ? null : request.modelRef(), who);
    }

    @GetMapping
    public List<RetroView> list(@PathVariable String key, Authentication auth) {
        WorkItemView item = workItems.get(key);
        access.checkToken(item.projectId(), "project:read");
        projectAccess.checkAccess(item.projectId(), currentPersona.get().id(), isOrgAdmin(auth));
        return retros.list(item.id());
    }

    private boolean isOrgAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
