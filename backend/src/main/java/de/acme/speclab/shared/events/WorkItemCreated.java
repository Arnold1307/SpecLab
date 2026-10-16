package de.acme.speclab.shared.events;

import java.util.UUID;

public record WorkItemCreated(UUID workItemId, String key, String category, String createdBy) {}
