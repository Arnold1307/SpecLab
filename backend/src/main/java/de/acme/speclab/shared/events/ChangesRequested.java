package de.acme.speclab.shared.events;
import java.util.UUID;
public record ChangesRequested(UUID workItemId, UUID specVersionId, String personaId, String comment) {}
