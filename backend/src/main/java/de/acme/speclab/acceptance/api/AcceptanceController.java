package de.acme.speclab.acceptance.api;

import de.acme.speclab.acceptance.application.AcceptanceService;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.project.ProjectAccess;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.WorkItemAccess;
import de.acme.speclab.spec.Specs;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

// Hinweis zu Abweichungen vom task-3-brief.md-Codebeispiel (siehe task-3-report.md): SpecService
// hat kein findById(...) (nur get(UUID)/entity(UUID), und entity(...) ist package-private) - die
// Existenzprüfung läuft hier stattdessen über den öffentlichen Specs-Port (Specs.summary wirft
// NotFoundException -> 404 über den globalen ExceptionHandler), exakt wie ApprovalController
// (Task 2). Ebenso entfällt das manuelle try/catch aus dem Brief: DomainRuleViolation (409) und
// NotFoundException (404) werden bereits global von GlobalExceptionHandler auf RFC-9457-
// ProblemDetail gemappt.
@RestController
@RequestMapping("/api/specs/{specId}/acceptance")
class AcceptanceController {
    private final AcceptanceService acceptances;
    private final Specs specs;
    private final CurrentPersona persona;
    private final WorkItemAccess access;
    private final ProjectAccess projects;

    AcceptanceController(AcceptanceService acceptances, Specs specs, CurrentPersona persona,
                         WorkItemAccess access, ProjectAccess projects) {
        this.acceptances = acceptances;
        this.specs = specs;
        this.persona = persona;
        this.access = access;
        this.projects = projects;
    }

    @PostMapping("/accept")
    List<AcceptanceView> accept(@PathVariable UUID specId, @RequestBody AcceptanceRequest request) {
        Role role = gateRole(specId, request.role());
        acceptances.accept(specId, role, persona.get().id(), request.comment());
        return acceptances.acceptancesFor(specId);
    }

    @PostMapping("/request-retest")
    List<AcceptanceView> requestRetest(@PathVariable UUID specId, @RequestBody RetestRequest request) {
        Role role = gateRole(specId, request.role());
        acceptances.requestRetest(specId, role, persona.get().id(), request.reason());
        return acceptances.acceptancesFor(specId);
    }

    /**
     * Die Abnahme-Rolle kommt aus dem Request, wird aber nur gewährt, wenn die angemeldete Person sie
     * im Projekt dieses Items tatsächlich hat. Nur QA und RE zählen für Gate 2. Wie bei der
     * Workflow-Freigabe (ApprovalService) ersetzt auch ein Admin-Konto die Projektrolle nicht.
     */
    private Role gateRole(UUID specId, Role requested) {
        if (requested != Role.QA && requested != Role.RE) {
            throw new DomainRuleViolation("Abnahme ist nur für QA oder RE möglich.");
        }
        var item = access.read(specs.summary(specId).workItemId());
        if (!projects.getEffectiveRoles(item.projectId(), persona.get().id(), false)
                .contains(ProjectRole.valueOf(requested.name()))) {
            throw new AccessDeniedException("Du hast in diesem Projekt nicht die Rolle " + requested + ".");
        }
        return requested;
    }

    @GetMapping
    List<AcceptanceView> list(@PathVariable UUID specId) {
        // Wer das Item nicht sehen darf, bekommt 404.
        access.read(specs.summary(specId).workItemId());
        return acceptances.acceptancesFor(specId);
    }

    record AcceptanceRequest(Role role, String comment) {}
    record RetestRequest(Role role, String reason) {}
}
