package de.acme.speclab.spec;

import java.time.Instant;
import java.util.UUID;

public record SpecSummary(UUID id, UUID workItemId, int versionNo, String status, boolean changesRequested,
                          boolean outdated, String mergeRequestRef, Instant createdAt, String createdBy) {}
