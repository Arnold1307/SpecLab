package de.acme.speclab.shared.events;
import java.util.UUID;
public record SpecReleased(UUID workItemId, UUID releaseId) {}
