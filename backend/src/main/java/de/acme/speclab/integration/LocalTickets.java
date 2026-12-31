package de.acme.speclab.integration;

import java.util.Optional;

/**
 * Lokale Tickets für die Spec-Ableitung. Immer aktiv, unabhängig von der Jira-Umschaltung in {@link TicketSystem}:
 * Tickets aus Specs entstehen nur in SpecLab, nie in Jira.
 */
public interface LocalTickets {
    Optional<TicketView> findByMarker(String marker);
    TicketView create(TicketDraft draft);
    TicketView update(String key, TicketDraft draft);
    void setStatus(String key, String status);
}
