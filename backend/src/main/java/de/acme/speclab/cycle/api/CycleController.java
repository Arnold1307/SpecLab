package de.acme.speclab.cycle.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.cycle.application.CycleService;
import de.acme.speclab.feature.WorkItemView;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Zyklen (Sprints) eines Projekts. Planen dürfen RE, PO und Projektadmin; Tickets zuordnen alle außer VIEWER. */
@RestController
@RequestMapping("/api/cycles")
class CycleController {
    private static final String[] PLAN_ROLES = {"RE", "PO", "PROJECT_ADMIN"};
    private static final String[] ASSIGN_ROLES = {"RE", "PO", "BA", "DEV", "QA", "REVIEWER", "PROJECT_ADMIN"};

    private final CycleService cycles;
    private final WorkItemAccessService access;

    CycleController(CycleService cycles, WorkItemAccessService access) {
        this.cycles = cycles;
        this.access = access;
    }

    record CreateRequest(
            @NotNull(message = "Bitte ein Projekt wählen.") UUID projectId,
            @NotBlank(message = "Bitte einen Namen angeben.") @Size(max = 120, message = "Höchstens 120 Zeichen.") String name,
            @NotNull(message = "Bitte ein Startdatum wählen.") LocalDate startsOn,
            @NotNull(message = "Bitte ein Enddatum wählen.") LocalDate endsOn) {}
    record AssignRequest(UUID cycleId) {}
    record CreatedView(UUID id, String name, String state) {}

    @GetMapping
    CycleService.CycleBoard board(@RequestParam(required = false) UUID projectId) {
        UUID project = projectId != null ? projectId : WorkItemView.DEFAULT_PROJECT_ID;
        access.checkProject(project);
        return cycles.board(project, access.visibleItems(project));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    CreatedView create(@Valid @RequestBody CreateRequest r) {
        access.requireProject(r.projectId(), PLAN_ROLES);
        var created = cycles.create(r.projectId(), r.name(), r.startsOn(), r.endsOn());
        return new CreatedView(created.getId(), created.getName(), created.getState());
    }

    @PostMapping("/{id}/start")
    void start(@PathVariable UUID id) {
        access.requireProject(cycles.projectOf(id), PLAN_ROLES);
        cycles.start(id);
    }

    @PostMapping("/{id}/close")
    CycleService.CloseResult close(@PathVariable UUID id) {
        access.requireProject(cycles.projectOf(id), PLAN_ROLES);
        return cycles.close(id);
    }

    @PutMapping("/assignments/{key}")
    void assign(@PathVariable String key, @RequestBody AssignRequest r) {
        access.require(key, ASSIGN_ROLES);
        cycles.assign(key, r.cycleId());
    }
}
