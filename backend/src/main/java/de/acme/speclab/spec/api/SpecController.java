package de.acme.speclab.spec.api;

import de.acme.speclab.integration.RepoFile;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.SseSupport;
import de.acme.speclab.spec.application.*;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.List;
import java.util.UUID;

@RestController
class SpecController {
    private final SpecService specs;
    private final SpecGenerationService generation;
    private final CurrentPersona persona;
    private final SseSupport sse;
    private final TicketPlanService tickets;
    private final TicketCreationService ticketCreation;

    SpecController(SpecService specs, SpecGenerationService generation, CurrentPersona persona, SseSupport sse,
                   TicketPlanService tickets, TicketCreationService ticketCreation) {
        this.specs = specs; this.generation = generation; this.persona = persona; this.sse = sse; this.tickets = tickets;
        this.ticketCreation = ticketCreation;
    }

    record TicketConfirmRequest(boolean confirm) {}

    @GetMapping("/api/specs/{vid}/ticket-plan") TicketPlan ticketPlan(@PathVariable UUID vid) { return tickets.preview(vid); }

    @PostMapping("/api/specs/{vid}/tickets")
    List<PlanItem> createTickets(@PathVariable UUID vid, @RequestBody TicketConfirmRequest r) {
        return ticketCreation.confirm(vid, r.confirm());
    }

    @PostMapping("/api/work-items/{key}/spec")
    SseEmitter generate(@PathVariable String key) {
        PersonaView who = persona.get();
        return sse.run(status -> generation.generate(key, who, status));
    }

    @GetMapping("/api/work-items/{key}/spec") SpecView current(@PathVariable String key) { return specs.current(key); }
    @GetMapping("/api/specs/{vid}") SpecView get(@PathVariable UUID vid) { return specs.get(vid); }

    @PostMapping("/api/specs/{vid}/scenarios")
    SpecView addScenario(@PathVariable UUID vid, @Valid @RequestBody Dtos.ScenarioRequest r) {
        return specs.addScenario(vid, new ScenarioInput(r.requirementId(), r.title().trim(), r.given().trim(), r.when().trim(), r.then().trim()));
    }

    @PutMapping("/api/specs/{vid}/scenarios/{sid}")
    SpecView updateScenario(@PathVariable UUID vid, @PathVariable UUID sid, @Valid @RequestBody Dtos.ScenarioRequest r) {
        return specs.updateScenario(vid, sid, new ScenarioInput(r.requirementId(), r.title().trim(), r.given().trim(), r.when().trim(), r.then().trim()));
    }

    @DeleteMapping("/api/specs/{vid}/scenarios/{sid}")
    SpecView deleteScenario(@PathVariable UUID vid, @PathVariable UUID sid) { return specs.deleteScenario(vid, sid); }

    @PostMapping("/api/specs/{vid}/tasks")
    SpecView addTask(@PathVariable UUID vid, @Valid @RequestBody Dtos.TaskRequest r) { return specs.addTask(vid, r.text().trim()); }

    @PutMapping("/api/specs/{vid}/tasks/{tid}")
    SpecView updateTask(@PathVariable UUID vid, @PathVariable UUID tid, @Valid @RequestBody Dtos.TaskRequest r) {
        return specs.updateTask(vid, tid, r.text().trim(), r.done());
    }

    @PutMapping("/api/specs/{vid}/requirements/{rid}/dependencies")
    SpecView setDependencies(@PathVariable UUID vid, @PathVariable UUID rid, @Valid @RequestBody Dtos.DependencyRequest r) {
        return specs.setDependencies(vid, rid, r.dependsOn());
    }

    @DeleteMapping("/api/specs/{vid}/tasks/{tid}")
    SpecView deleteTask(@PathVariable UUID vid, @PathVariable UUID tid) { return specs.deleteTask(vid, tid); }

    @GetMapping("/api/specs/{vid}/files") List<RepoFile> files(@PathVariable UUID vid) { return specs.files(vid); }
    @GetMapping("/api/specs/{vid}/quality") QualityReport quality(@PathVariable UUID vid) { return specs.quality(vid); }

    @PostMapping("/api/specs/{vid}/submit")
    SpecView submit(@PathVariable UUID vid, @RequestBody Dtos.SubmitRequest r) {
        return specs.submit(vid, r.confirmWarnings(), persona.get());
    }
}
