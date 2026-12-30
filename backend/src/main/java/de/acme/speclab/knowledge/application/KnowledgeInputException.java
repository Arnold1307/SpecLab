package de.acme.speclab.knowledge.application;

/** Ungültige Eingabe für eine Wissensquelle (Titel, Inhalt, Dateiformat, Größe). Wird als 400 gemeldet. */
public class KnowledgeInputException extends RuntimeException {
    public KnowledgeInputException(String message) { super(message); }
}
