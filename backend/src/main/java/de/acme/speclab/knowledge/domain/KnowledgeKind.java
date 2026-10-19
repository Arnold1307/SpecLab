package de.acme.speclab.knowledge.domain;

public enum KnowledgeKind {
    FILE,
    TEXT,
    /** Freigegebene und gemergte Spec, automatisch nach dem Release übernommen. */
    SPEC
}
