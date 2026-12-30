package de.acme.speclab.shared.events;
import java.util.UUID;
public record SpecSubmitted(UUID workItemId, UUID specVersionId) {}
