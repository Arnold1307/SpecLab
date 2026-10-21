package de.acme.speclab.spec.application;

import java.util.List;

/** Eine Zeile der Ticket-Vorschau. {@code blockedBy} sind die Titel der blockierenden Anforderungen. */
public record PlanItem(String requirementKey, String title, List<String> scenarioTitles, List<String> blockedBy,
                       TicketAction action, String ticketKey) {}
