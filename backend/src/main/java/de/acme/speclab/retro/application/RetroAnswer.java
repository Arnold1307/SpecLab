package de.acme.speclab.retro.application;

import java.util.List;

/** Strukturierte Antwort der KI: Befunde mit Verweisen auf die Spur und optionalem Wissensvorschlag. */
public record RetroAnswer(List<Finding> findings) {
    public record Finding(String text, List<String> refs, Proposal proposal) {}

    public record Proposal(String kind, String title, String text) {}
}
