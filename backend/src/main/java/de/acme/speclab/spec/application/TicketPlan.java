package de.acme.speclab.spec.application;

import java.util.List;
import java.util.UUID;

/** Vorschau für /to-tickets: Reihenfolge topologisch, Blocker zuerst. */
public record TicketPlan(UUID specVersionId, List<PlanItem> items) {}
