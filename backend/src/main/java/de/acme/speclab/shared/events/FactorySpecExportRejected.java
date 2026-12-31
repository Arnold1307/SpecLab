package de.acme.speclab.shared.events;

import java.util.UUID;

/** Ein Export factory-spec/v1 wurde abgelehnt: Validator meldet Fehler oder ist nicht eingerichtet. */
public record FactorySpecExportRejected(UUID specVersionId, String actorPersonaId, String reason, String detail) {}
