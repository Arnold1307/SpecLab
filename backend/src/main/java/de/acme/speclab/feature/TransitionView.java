package de.acme.speclab.feature;

import de.acme.speclab.shared.Stage;
import java.time.Instant;

public record TransitionView(java.util.UUID id, Stage from, Stage to, String personaId, String reason, Instant at) {}
