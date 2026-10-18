package de.acme.speclab.knowledge;

import java.util.UUID;

/** Öffentliche Schnittstelle für KI-Funktionen: liefert die Wissensquellen eines Projekts als Prompt-Block. */
public interface KnowledgeContext {

    /**
     * @return Block {@code <wissensbasis>…</wissensbasis>} mit den neuesten Quellen bis zum Zeichenbudget,
     *         oder ein leerer String, wenn das Projekt keine Quellen hat.
     */
    String forProject(UUID projectId, int maxChars);
}
