package de.acme.speclab.release.api;

import de.acme.speclab.release.application.DemoSimulationService;
import de.acme.speclab.release.application.ReleaseService;
import de.acme.speclab.shared.WorkItemAccess;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

// Hinweise zu Abweichungen vom task-4-brief.md-Codebeispiel (siehe task-4-report.md):
// - Kein WorkItemRepository-Feld: feature.infrastructure ist modul-intern (kein @NamedInterface),
//   ein direkter Import hier würde ModularityTest brechen (gleiche Art Fund wie in Task 2/3 für
//   SpecService). Die Controller rufen stattdessen die UUID-basierten Overloads auf
//   DemoSimulationService/ReleaseService auf, die die WorkItem-Auflösung selbst über das neue,
//   schreibgeschützte WorkItemLookupRepository (release.infrastructure) erledigen.
// - Kein manuelles try/catch für DomainRuleViolation: GlobalExceptionHandler mappt das (und
//   NotFoundException) bereits global auf 409/404 ProblemDetail - gleiche Vereinfachung wie
//   ApprovalController/AcceptanceController (Task 2/3).
// - /demo-status mappt jetzt tatsächlich auf ReleaseView (der Brief gibt an dieser Stelle
//   versehentlich rohe DemoPhase-Entities zurück, obwohl er extra die ReleaseView-DTO dafür
//   definiert) und sucht das Release über die WorkItem-Id (releases.findByWorkItem(itemId)) statt
//   über releases.getStatus(item.getId()) - getStatus(UUID releaseId) erwartet eine Release-Id,
//   keine WorkItem-Id; mit der WorkItem-Id aufgerufen hätte das im Brief nie den vom Controller
//   selbst geprüften null-Fall zurückgegeben (getStatus wirft, statt null zurückzugeben).
@RestController
@RequestMapping("/api/items/{itemId}/releases")
class ReleaseController {
    private final ReleaseService releases;
    private final DemoSimulationService demo;
    private final WorkItemAccess access;

    ReleaseController(ReleaseService releases, DemoSimulationService demo, WorkItemAccess access) {
        this.releases = releases;
        this.demo = demo;
        this.access = access;
    }

    @PostMapping("/start-demo")
    ResponseEntity<String> startDemo(@PathVariable UUID itemId) {
        access.require(itemId, "PO", "PROJECT_ADMIN");
        demo.startDemoSimulation(itemId);
        return ResponseEntity.ok("Demo started");
    }

    @GetMapping("/demo-status")
    ResponseEntity<List<ReleaseView>> demoStatus(@PathVariable UUID itemId) {
        access.read(itemId);
        var release = releases.findByWorkItem(itemId);
        if (release.isEmpty()) {
            // Noch kein Release: kein Fehler, sondern eine leere Phasenliste.
            return ResponseEntity.ok(List.of());
        }
        return ResponseEntity.ok(demo.getPhases(release.get().getId()).stream().map(ReleaseView::from).toList());
    }

    @PostMapping("/release-to-prod")
    ResponseEntity<Void> releaseToProd(@PathVariable UUID itemId) {
        // Freigabe in Produktion: nur Produktverantwortung oder Projekt-Admin, im eigenen Projekt.
        access.require(itemId, "PO", "PROJECT_ADMIN");
        releases.releaseToProduction(itemId);
        return ResponseEntity.ok().build();
    }
}
