package de.acme.speclab.approval.api;

import de.acme.speclab.approval.application.ApprovalService;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.WorkItemAccess;
import de.acme.speclab.spec.Specs;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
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
    private final WorkItemAccess access;

    ApprovalController(ApprovalService approvals, Specs specs, CurrentPersona persona, WorkItemAccess access) {
        this.access = access;
        this.approvals = approvals;
        this.specs = specs;
        this.persona = persona;
    }

    @PostMapping
    ResponseEntity<ProblemDetail> approve(@PathVariable UUID specId,
                                          @RequestBody(required = false) ApprovalRequest request) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(
                HttpStatus.GONE,
                "Dieser Gate-1-Endpunkt wurde abgelöst. Bitte /api/features/{featureId}/workflow/approve verwenden.");
        pd.setTitle("Endpoint abgelöst");
        return ResponseEntity.status(HttpStatus.GONE).body(pd);
    }

    @GetMapping
    List<ApprovalView> list(@PathVariable UUID specId) {
        access.read(specs.summary(specId).workItemId());
        return approvals.approvalViewsFor(specId);
    }

    record ApprovalRequest(Role role, String comment) {}
}
