package de.acme.speclab.approval.api;

import de.acme.speclab.approval.application.ApprovalService;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.shared.Role;
import de.acme.speclab.spec.Specs;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

// Hinweis: Stufe 1 (review-Modul) belegt POST/GET /api/specs/{vid}/approvals bereits
// (ReviewController.decide, verdict-basiert). Damit es keine ambiguous @RequestMapping gibt,
// liegt die neue Gate-1-Audit-API unter einem eigenen Pfad /gate1-approvals. Ebenso: SpecService
// hat kein findById(...) (nur get(UUID)/entity(UUID), und entity(...) ist package-private) – die
// Existenzprüfung läuft hier über den öffentlichen Specs-Port (Specs.summary wirft
// NotFoundException -> 404 über den globalen ExceptionHandler).
@RestController
@RequestMapping("/api/specs/{specId}/gate1-approvals")
class ApprovalController {
    private final ApprovalService approvals;
    private final Specs specs;
    private final CurrentPersona persona;

    ApprovalController(ApprovalService approvals, Specs specs, CurrentPersona persona) {
        this.approvals = approvals;
        this.specs = specs;
        this.persona = persona;
    }

    @PostMapping
    List<ApprovalView> approve(@PathVariable UUID specId, @RequestBody ApprovalRequest request) {
        specs.summary(specId);
        approvals.recordApproval(specId, request.role(), persona.get().id(), request.comment());
        return approvals.approvalsFor(specId);
    }

    @GetMapping
    List<ApprovalView> list(@PathVariable UUID specId) {
        specs.summary(specId);
        return approvals.approvalsFor(specId);
    }

    record ApprovalRequest(Role role, String comment) {}
}
