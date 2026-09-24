package de.acme.speclab.feature.api;

import de.acme.speclab.feature.application.TicketQueryService;
import de.acme.speclab.integration.TicketDraft;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.integration.TicketView;
import de.acme.speclab.shared.NotFoundException;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/tickets")
class TicketController {
    private final TicketSystem tickets;
    private final TicketQueryService query;
    TicketController(TicketSystem tickets, TicketQueryService query) { this.tickets = tickets; this.query = query; }

    @GetMapping("/open")
    List<TicketView> open(@RequestParam(required = false) String type,
                          @RequestParam(required = false) String priority,
                          @RequestParam(required = false) String q) {
        return tickets.listOpen(type, priority, q);
    }

    @GetMapping("/{key}")
    Dtos.TicketDetail detail(@PathVariable String key) {
        TicketView t = tickets.get(key).orElseThrow(() -> new NotFoundException(key + " gibt es nicht."));
        Dtos.WikiHint hint = query.hintFor(t.moduleHint(), t.title())
                .map(p -> new Dtos.WikiHint(p.title(), p.ref(), TicketQueryService.excerpt(p.contentMd())))
                .orElse(null);
        return new Dtos.TicketDetail(t, hint);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TicketView create(@Valid @RequestBody Dtos.CreateTicketRequest r) {
        return tickets.create(new TicketDraft(r.title().trim(), r.type(), r.priority(),
                r.description() == null ? "" : r.description().trim()));
    }
}
