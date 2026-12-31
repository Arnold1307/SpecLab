package de.acme.speclab.shared.events;

import java.util.UUID;

/** Ein Paket factory-spec/v1 wurde nach bestandener Prüfung ausgeliefert. Enthält nur den Hash, nie den Inhalt. */
public record FactorySpecExported(UUID specVersionId, String actorPersonaId, String sha256) {}
