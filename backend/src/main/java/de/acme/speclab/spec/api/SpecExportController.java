package de.acme.speclab.spec.api;

import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.spec.application.SpecExportService;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
class SpecExportController {
    private final SpecExportService export;

    SpecExportController(SpecExportService export) { this.export = export; }

    /** Markdown-Paket einer freigegebenen Spec-Version. Nur mit API-Token (Scope spec:export). */
    @GetMapping(value = "/api/export/specs/{vid}", produces = "text/markdown;charset=UTF-8")
    String export(@PathVariable UUID vid) {
        return export.render(vid, ApiClientContext.current().orElse(null));
    }
}
