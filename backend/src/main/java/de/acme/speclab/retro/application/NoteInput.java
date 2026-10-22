package de.acme.speclab.retro.application;

import java.time.Instant;
import java.util.UUID;

/** Externe Notiz, die zusätzlich zur Spur in die Retro einfließt. */
public record NoteInput(UUID id, String text, String source, Instant at) {}
