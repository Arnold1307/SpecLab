package de.acme.speclab.shared.events;

import java.util.List;
import java.util.UUID;

/** Die Werkstatt im Modus „mit Doku“ schlägt Glossar- oder Entscheidungseinträge vor. Sie landen als PROPOSED in der Wissensbasis. */
public record KbProposalsSuggested(UUID workItemId, UUID projectId, List<Proposal> proposals, String personaId) {
    public record Proposal(String kind, String title, String text) {}
}
