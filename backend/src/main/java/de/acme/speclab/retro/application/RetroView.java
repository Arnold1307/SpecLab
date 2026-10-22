package de.acme.speclab.retro.application;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record RetroView(UUID id, Instant createdAt, String startedBy, String startedByName, String model,
                        List<NoteView> notes, List<FindingView> findings) {
    public record NoteView(UUID id, String text, String source) {}

    public record FindingView(UUID id, String text, List<RefView> refs, ProposalView proposal) {}

    public record RefView(String ref, String label) {}

    /** state: OPEN, ALREADY_PROPOSED, ACCEPTED oder GONE. */
    public record ProposalView(String kind, String title, UUID knowledgeId, String state) {}
}
