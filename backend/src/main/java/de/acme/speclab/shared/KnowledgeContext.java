package de.acme.speclab.shared;

import java.util.Set;
import java.util.UUID;

/** Öffentliche Schnittstelle für KI-Funktionen: liefert die Wissensquellen eines Projekts als Prompt-Block. */
public interface KnowledgeContext {

    /** Zeichenbudget pro KI-Aufruf für alle Wissensquellen zusammen. */
    int DEFAULT_MAX_CHARS = 40_000;

    /**
     * @return Block {@code <wissensbasis>…</wissensbasis>} mit den neuesten Quellen bis zum Zeichenbudget,
     *         oder ein leerer String, wenn das Projekt keine Quellen hat.
     */
    String forProject(UUID projectId, int maxChars);

    /**
     * @return IDs der angenommenen Wissensquellen des Projekts. Die Standardimplementierung liefert nichts,
     *         sodass Quellenangaben ohne echte Quelle verworfen werden.
     */
    default Set<UUID> acceptedIds(UUID projectId) {
        return Set.of();
    }
}
