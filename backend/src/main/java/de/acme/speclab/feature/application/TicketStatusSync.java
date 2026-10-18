package de.acme.speclab.feature.application;

import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.shared.events.StageChanged;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

// Runs inside the stage move's transaction. A Jira failure must not roll the SpecLab stage change back;
// the adapter records the failure, so it stays visible in GET /api/integrations/jira/status.
@Component
class TicketStatusSync {
    private static final Logger log = LoggerFactory.getLogger(TicketStatusSync.class);

    private final TicketSystem tickets;
    TicketStatusSync(TicketSystem tickets) { this.tickets = tickets; }

    @EventListener
    void on(StageChanged e) {
        try {
            tickets.updateStatus(e.key(), e.to().jiraStatus());
        } catch (RuntimeException ex) {
            log.warn("Jira status for {} not written, SpecLab stage kept: {}", e.key(), ex.getMessage());
        }
    }
}
