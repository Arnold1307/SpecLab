package de.acme.speclab.spec.api;

import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.spec.application.FactorySpecExportService;
import de.acme.speclab.spec.application.SpecExportService;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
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
     * Übergabepaket im Format factory-spec/v1 für API-Token (Scope spec:export, Rolle DEV oder QA).
     * 200 mit Paket, 422 mit Validierungsfehlern (kein Paket), 503 wenn kein Validator verfügbar ist.
     */
    @GetMapping(value = "/api/export/specs/{vid}/factory-spec", produces = "text/markdown;charset=UTF-8")
    ResponseEntity<?> factorySpec(@PathVariable UUID vid) {
        return FactorySpecResponses.of(vid, factorySpec.export(vid, ApiClientContext.current().orElse(null)));
    }
}
