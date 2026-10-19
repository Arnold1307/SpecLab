package de.acme.speclab.knowledge.domain;

public enum KnowledgeKind {
    FILE,
    TEXT,
    /** Freigegebene und gemergte Spec, automatisch nach dem Release übernommen. */
    SPEC,
    /** Importierte Dokumentation aus dem Projekt-Repository. */
    REPO_DOC,
    /** Fachbegriff und verbindliche Definition. */
    GLOSSARY,
    /** Architekturelle oder fachliche Entscheidung mit Kontext und Begründung. */
    DECISION,
    /** Verbindlicher Entwicklungs- und Architektur-Standard. */
    STANDARD,
    /** Erkenntnis aus einer Retrospektive. */
    RETRO
}
