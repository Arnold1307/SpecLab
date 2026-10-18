package de.acme.speclab.integration;

/** Eintrag der Dokumentliste ohne Inhalt, mit Stand gegenüber der Wissensbasis. */
public record KnowledgeEntry(String path, String title, String contentHash, KnowledgeStatus status) {}
