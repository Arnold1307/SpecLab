package de.acme.speclab.feature.application;

import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.shared.events.StageChanged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class TicketStatusSync {
    private final TicketSystem tickets;
    TicketStatusSync(TicketSystem tickets) { this.tickets = tickets; }

    @EventListener
    void on(StageChanged e) { tickets.updateStatus(e.key(), e.to().jiraStatus()); }
}
