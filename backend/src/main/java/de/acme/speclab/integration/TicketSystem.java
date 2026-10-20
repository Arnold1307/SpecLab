package de.acme.speclab.integration;

import java.util.List;
import java.util.Optional;

public interface TicketSystem {
    List<TicketView> listOpen(String type, String priority, String query);
    Optional<TicketView> get(String key);
    TicketView create(TicketDraft draft);
    void updateStatus(String key, String status);
    void link(String key);
    /** Sucht das Ticket, dessen Beschreibung den Marker enthält. */
    Optional<TicketView> findByMarker(String marker);
    TicketView update(String key, TicketDraft draft);
}
