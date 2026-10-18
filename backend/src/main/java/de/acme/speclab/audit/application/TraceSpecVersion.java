package de.acme.speclab.audit.application;

import java.util.UUID;

public record TraceSpecVersion(UUID specVersionId, int versionNo, String authorPersonaId,
        String authorName, String contentHash, String diff) {}
