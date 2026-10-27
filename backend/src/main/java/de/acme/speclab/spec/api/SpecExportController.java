package de.acme.speclab.spec.api;

import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.spec.application.FactorySpecExportService;
import de.acme.speclab.spec.application.FactorySpecExportService.Delivered;
import de.acme.speclab.spec.application.FactorySpecExportService.NotConfigured;
import de.acme.speclab.spec.application.FactorySpecExportService.Rejected;
import de.acme.speclab.spec.application.SpecExportService;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
class SpecExportController {
    private final SpecExportService export;
    private final FactorySpecExportService factorySpec;

    SpecExportController(SpecExportService export, FactorySpecExportService factorySpec) {
        this.export = export;
        this.factorySpec = factorySpec;
    }

    /** Markdown-Paket einer freigegebenen Spec-Version. Nur mit API-Token (Scope spec:export). */
    @GetMapping(value = "/api/export/specs/{vid}", produces = "text/markdown;charset=UTF-8")
    ResponseEntity<String> export(@PathVariable UUID vid) {
        String body = export.render(vid, ApiClientContext.current().orElse(null));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"spec-" + vid + ".md\"")
                .body(body);
    }

    /**
     * Übergabepaket im Format factory-spec/v1. Nur mit API-Token (Scope spec:export).
     * 200 mit Paket, 422 mit Validierungsfehlern (kein Paket), 503 solange kein Validator eingerichtet ist.
     */
    @GetMapping(value = "/api/export/specs/{vid}/factory-spec")
    ResponseEntity<?> factorySpec(@PathVariable UUID vid) {
        return switch (factorySpec.export(vid, ApiClientContext.current().orElse(null))) {
            case Delivered d -> ResponseEntity.ok()
                    .contentType(MediaType.APPLICATION_JSON)
                    .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"spec-" + vid + ".factory-spec.json\"")
                    .header("X-Factory-Spec-Hash", d.sha256())
                    .body(d.json());
            case Rejected r -> problem(HttpStatus.UNPROCESSABLE_ENTITY, "Paket ungültig",
                    "Der Validator hat das Paket abgelehnt.", "errors", r.errors());
            case NotConfigured n -> problem(HttpStatus.SERVICE_UNAVAILABLE, "Validator nicht eingerichtet",
                    n.reason(), null, null);
        };
    }

    private static ResponseEntity<ProblemDetail> problem(HttpStatus status, String title, String detail,
                                                         String property, List<?> value) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        if (property != null) pd.setProperty(property, value);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_PROBLEM_JSON).body(pd);
    }
}
