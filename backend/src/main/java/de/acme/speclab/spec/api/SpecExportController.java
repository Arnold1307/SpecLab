package de.acme.speclab.spec.api;

import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.spec.application.SpecExportService;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
class SpecExportController {
    private final SpecExportService export;

    SpecExportController(SpecExportService export) { this.export = export; }

    /** Markdown-Paket einer freigegebenen Spec-Version. Nur mit API-Token (Scope spec:export). */
    @GetMapping(value = "/api/export/specs/{vid}", produces = "text/markdown;charset=UTF-8")
    ResponseEntity<String> export(@PathVariable UUID vid) {
        String body = export.render(vid, ApiClientContext.current().orElse(null));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"spec-" + vid + ".md\"")
                .body(body);
    }
}
