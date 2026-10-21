package de.acme.speclab.knowledge;

import java.util.Collection;
import java.util.Map;
import java.util.UUID;

/** Öffentliche Schnittstelle der Wissensbasis für Vorschläge aus der Retro. */
public interface KnowledgeProposals {

    /** Verweis auf den Wissenseintrag; {@code reused} ist true, wenn ein offener Vorschlag wiederverwendet wurde. */
    record ProposalRef(UUID knowledgeId, boolean reused) {}

    /**
     * Stellt einen Vorschlag (Status PROPOSED) mit Herkunft Ticket und Retro ein. Existiert zum selben Ticket
     * bereits ein offener Vorschlag gleichen Titels, wird dieser unverändert wiederverwendet.
     * Erlaubte Arten: GLOSSARY, DECISION, STANDARD, RETRO.
     */
    ProposalRef proposeFromRetro(UUID projectId, UUID workItemId, UUID retroId, String kind, String title,
                                 String text, String personaId);

    /** Zustand je Eintrag: PROPOSED oder ACCEPTED; abgelehnte (gelöschte) Einträge fehlen in der Map. */
    Map<UUID, String> states(UUID projectId, Collection<UUID> ids);
}
