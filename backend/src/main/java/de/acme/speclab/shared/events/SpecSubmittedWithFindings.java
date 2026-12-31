package de.acme.speclab.shared.events;

import java.util.UUID;

/** A spec was submitted although quality findings remained; the reviewer's justification is kept for audit. */
public record SpecSubmittedWithFindings(UUID specVersionId, String actorPersonaId, String reason, String findingCodes) {}
