package de.acme.speclab.release.api;

import de.acme.speclab.release.application.ReleaseService;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.WorkItemAccess;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Release-Gate-Abfrage für CI/CD-Deployments (WS-22 T3, AK-1).
 *
 * <p>Endpunkt: {@code GET /api/releases/{version}/gates/3} liefert JSON mit {@code "status": "approved" | "pending"}
 * (oder HTTP 404 bei unbekannter Version). Erreichbar mit Session-Cookie oder Bearer-API-Token ({@code slk_…}) des Projekts;
 * Releases fremder Projekte liefern 404.
 */
@RestController
@RequestMapping("/api/releases")
class ReleaseGateController {

    private final ReleaseService releases;
    private final WorkItemAccess access;

    ReleaseGateController(ReleaseService releases, WorkItemAccess access) {
        this.access = access;
        this.releases = releases;
    }

    @GetMapping("/{version}/gates/3")
    ResponseEntity<ReleaseService.Gate3Status> gate3(@PathVariable String version) {
        ReleaseService.Gate3Status status = releases.gate3Status(version);
        if (status.workItemKey() == null) {
            throw new NotFoundException("Release nicht gefunden: " + version);
        }
        access.read(status.workItemKey());
        return ResponseEntity.ok(status);
    }
}
