package de.acme.speclab.release.api;

import de.acme.speclab.release.application.ReleaseService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Release-Gate-Abfrage für CI/CD-Deployments (WS-22 T3, AK-1).
 *
 * <p>Endpunkt: {@code GET /api/releases/{version}/gates/3} liefert JSON mit {@code "status": "approved" | "pending"}
 * (oder HTTP 404 bei unbekannter Version). Erreichbar mit Session-Cookie oder Bearer-API-Token ({@code slk_…}).
 */
@RestController
@RequestMapping("/api/releases")
class ReleaseGateController {

    private final ReleaseService releases;

    ReleaseGateController(ReleaseService releases) {
        this.releases = releases;
    }

    @GetMapping("/{version}/gates/3")
    ResponseEntity<ReleaseService.Gate3Status> gate3(@PathVariable String version) {
        return ResponseEntity.ok(releases.gate3Status(version));
    }
}
