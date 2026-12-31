package de.acme.speclab.approval.api;

import de.acme.speclab.approval.Gate1Approvals;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.spec.SpecExportRef;
import de.acme.speclab.spec.Specs;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Freigaben der Anforderung für ReleaseProof (`releaseproof --approvals`). Dieselbe Zugriffsregel wie beim
 * Übergabepaket: API-Token mit Scope spec:export. Eine Zeile je Gate-1-Freigabe der Spec-Version.
 */
@RestController
class ApprovalExportController {
    private final Gate1Approvals approvals;
    private final Specs specs;
    private final Personas personas;

    ApprovalExportController(Gate1Approvals approvals, Specs specs, Personas personas) {
        this.approvals = approvals;
        this.specs = specs;
        this.personas = personas;
    }

    @GetMapping("/api/export/specs/{vid}/approvals")
    List<ApprovalExportEntry> export(@PathVariable UUID vid) {
        SpecExportRef ref = specs.exportRef(vid, ApiClientContext.current().orElse(null));
        return approvals.approvalsFor(vid).stream()
                .map(a -> new ApprovalExportEntry(ref.workItemKey(), ref.versionNo(),
                        personas.find(a.personaId()).map(PersonaView::name).orElse(a.personaId()), a.at()))
                .toList();
    }

    /** Format von ReleaseProof: ref, version, by, at. */
    record ApprovalExportEntry(String ref, int version, String by, Instant at) {}
}
