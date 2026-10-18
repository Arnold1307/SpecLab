package de.acme.speclab.integration;

/** Stand einer Repository-Datei gegenüber der Wissensbasis. */
public enum KnowledgeStatus {
    /** Noch nicht in der Wissensbasis. */
    NEW,
    /** In der Wissensbasis, mit dem aktuellen Inhalt. */
    CURRENT,
    /** In der Wissensbasis, der Repository-Inhalt hat sich seither geändert. */
    OUTDATED
}
