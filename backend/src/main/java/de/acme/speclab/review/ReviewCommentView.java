package de.acme.speclab.review;

import java.time.Instant;
import java.util.UUID;

public record ReviewCommentView(UUID id, UUID specVersionId, String personaId, String text, boolean resolved, Instant at) {}
