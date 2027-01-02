package de.acme.speclab.feature.api;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.feature.application.WorkItemService;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.shared.WorkItemAccess;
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
    private final WorkItemAccess access;
    WorkItemController(WorkItemService items, StageService stages, CurrentPersona persona, WorkItemAccess access) {
        this.items = items; this.stages = stages; this.persona = persona; this.access = access;
    }

    @GetMapping("/{key}") WorkItemView one(@PathVariable String key) { return access.read(key); }

    @PostMapping("/from-ticket")
    @ResponseStatus(HttpStatus.CREATED)
    WorkItemView fromTicket(@Valid @RequestBody Dtos.FromTicketRequest r) {
        // Aus Tickets entstehen Features im Standardprojekt.
        access.checkProject(WorkItemView.DEFAULT_PROJECT_ID);
        return items.createFromTicket(r.ticketKey(), persona.get());
    }

}
