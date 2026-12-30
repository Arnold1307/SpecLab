package de.acme.speclab.spec;

import java.util.UUID;

/** Current stored content of a version; author is unknown for versions predating provenance capture. */
public record SpecProvenance(UUID specVersionId, int versionNo, String authorPersonaId,
        String authorName, String content) {}
