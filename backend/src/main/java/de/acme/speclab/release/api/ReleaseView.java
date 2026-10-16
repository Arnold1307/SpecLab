package de.acme.speclab.release.api;

import de.acme.speclab.release.domain.DemoPhase;

import java.time.LocalDateTime;
import java.util.UUID;

public record ReleaseView(
    UUID id,
    String phase,
    LocalDateTime startedAt,
    LocalDateTime completedAt,
    String simulatorNotes
) {
    public static ReleaseView from(DemoPhase demoPhase) {
        return new ReleaseView(
            demoPhase.getId(),
            demoPhase.getPhase().name(),
            demoPhase.getStartedAt(),
            demoPhase.getCompletedAt(),
            demoPhase.getSimulatorNotes()
        );
    }
}
