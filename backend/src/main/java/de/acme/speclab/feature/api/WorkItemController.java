package de.acme.speclab.feature.api;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.feature.application.WorkItemService;
import de.acme.speclab.persona.CurrentPersona;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/work-items")
class WorkItemController {
    private final WorkItemService items;
    private final StageService stages;
    private final CurrentPersona persona;
    WorkItemController(WorkItemService items, StageService stages, CurrentPersona persona) {
        this.items = items; this.stages = stages; this.persona = persona;
    }

    @GetMapping List<WorkItemView> all() { return items.all(); }

    @GetMapping("/{key}") WorkItemView one(@PathVariable String key) { return items.get(key); }

    @PostMapping("/from-ticket")
    @ResponseStatus(HttpStatus.CREATED)
    WorkItemView fromTicket(@Valid @RequestBody Dtos.FromTicketRequest r) {
        return items.createFromTicket(r.ticketKey(), persona.get());
    }

    @PatchMapping("/{key}/stage")
    WorkItemView move(@PathVariable String key, @Valid @RequestBody Dtos.MoveRequest r) {
        return stages.move(key, r.stage(), persona.get(), r.reason());
    }
}
