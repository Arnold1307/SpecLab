package de.acme.speclab.knowledge.domain;

public enum KnowledgeStatus {
    /** Von KI oder Nutzer vorgeschlagen, noch nicht freigegeben; fließt nicht in Prompts. */
    PROPOSED,
    /** Akzeptierter Eintrag in der aktiven Wissensbasis. */
    ACCEPTED
}
