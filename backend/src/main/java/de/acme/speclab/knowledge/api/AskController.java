package de.acme.speclab.knowledge.api;

import de.acme.speclab.ai.ModelRef;
import de.acme.speclab.knowledge.application.AskKnowledgeService;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.shared.WorkItemAccess;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/projects/{projectId}/ask")
public class AskController {

    private final AskKnowledgeService askKnowledge;
    private final ProjectAccess projectAccess;
    private final CurrentPersona currentPersona;
    private final WorkItemAccess workItemAccess;

    public AskController(AskKnowledgeService askKnowledge,
                         ProjectAccess projectAccess,
                         CurrentPersona currentPersona,
                         WorkItemAccess workItemAccess) {
        this.askKnowledge = askKnowledge;
        this.projectAccess = projectAccess;
        this.currentPersona = currentPersona;
        this.workItemAccess = workItemAccess;
    }

    public record AskProjectRequest(String question, UUID specVersionId, ModelRef modelRef) {}

    @PostMapping
    public AskKnowledgeService.AskResponse ask(
            @PathVariable UUID projectId,
            @RequestBody AskProjectRequest request,
            Authentication auth) {
        String personaId = currentPersona.get().id();
        boolean admin = isOrgAdmin(auth);
        projectAccess.checkAccess(projectId, personaId, admin);
        workItemAccess.checkProject(projectId);
        workItemAccess.requireTokenScope("project:read");

        return askKnowledge.ask(
                projectId,
                request.specVersionId(),
                personaId,
                request.question(),
                request.modelRef()
        );
    }

    private boolean isOrgAdmin(Authentication auth) {
        return auth != null && auth.getAuthorities().stream()
                .anyMatch(a -> "ROLE_ADMIN".equals(a.getAuthority()));
    }
}
