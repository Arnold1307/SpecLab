package de.acme.speclab.shared.events;
import java.util.UUID;
public record SpecApproved(UUID workItemId, UUID specVersionId) {}
