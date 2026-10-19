package de.acme.speclab.spec.api;

import de.acme.speclab.integration.RepoFile;
import java.util.List;
import java.util.UUID;

public record SpecHandoff(UUID specVersionId, int versionNo, String ticketKey, String markdown, List<RepoFile> files) {}
