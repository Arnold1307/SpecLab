package de.acme.speclab.roadmap.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.roadmap.application.RoadmapService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

/** Roadmap eines Projekts. Meilensteine pflegen: RE, PO, Projektadmin. Tickets zuordnen: alle außer VIEWER. */
@RestController
@RequestMapping("/api/roadmap")
class RoadmapController {
    private static final String[] PLAN_ROLES = {"RE", "PO", "PROJECT_ADMIN"};
    private static final String[] ASSIGN_ROLES = {"RE", "PO", "BA", "DEV", "QA", "REVIEWER", "PROJECT_ADMIN"};

    private final RoadmapService roadmap;
    private final WorkItemAccessService access;

    RoadmapController(RoadmapService roadmap, WorkItemAccessService access) {
        this.roadmap = roadmap;
        this.access = access;
    }

    record MilestoneRequest(
            @NotNull(message = "Bitte ein Projekt wählen.") UUID projectId,
            @NotBlank(message = "Bitte einen Namen angeben.") @Size(max = 120, message = "Höchstens 120 Zeichen.") String name,
            @Size(max = 1000, message = "Höchstens 1000 Zeichen.") String description,
            @NotNull(message = "Bitte einen Zieltermin angeben.") LocalDate targetOn) {}
    record UpdateRequest(
            @NotBlank(message = "Bitte einen Namen angeben.") @Size(max = 120, message = "Höchstens 120 Zeichen.") String name,
            @Size(max = 1000, message = "Höchstens 1000 Zeichen.") String description,
            @NotNull(message = "Bitte einen Zieltermin angeben.") LocalDate targetOn) {}
    record AssignRequest(UUID milestoneId) {}
    record Created(UUID id, String name, LocalDate targetOn) {}

    @GetMapping
    List<RoadmapService.MilestoneView> roadmap(@RequestParam(required = false) UUID projectId) {
        UUID project = projectId != null ? projectId : WorkItemView.DEFAULT_PROJECT_ID;
        access.checkProject(project);
        return roadmap.roadmap(project, access.visibleItems(project));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Created create(@Valid @RequestBody MilestoneRequest r) {
        access.requireProject(r.projectId(), PLAN_ROLES);
        var m = roadmap.create(r.projectId(), r.name(), r.description(), r.targetOn());
        return new Created(m.getId(), m.getName(), m.getTargetOn());
    }

    @PutMapping("/{id}")
    void update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest r) {
        access.requireProject(roadmap.projectOf(id), PLAN_ROLES);
        roadmap.change(id, r.name(), r.description(), r.targetOn());
    }

    @PutMapping("/items/{key}")
    void assign(@PathVariable String key, @RequestBody AssignRequest r) {
        access.require(key, ASSIGN_ROLES);
        roadmap.assign(key, r.milestoneId());
    }
}
