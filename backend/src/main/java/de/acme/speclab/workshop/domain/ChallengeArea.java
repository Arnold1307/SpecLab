package de.acme.speclab.workshop.domain;
public enum ChallengeArea {
    RANDFAELLE("Randfälle"), FEHLERPFADE("Fehlerpfade"), NEBENLAEUFIGKEIT("Nebenläufigkeit"),
    SICHERHEIT_DATENSCHUTZ("Sicherheit & Datenschutz"), PERFORMANCE("Performance"),
    CODE_WIDERSPRUECHE("Widersprüche zum Code");
    private final String label;
    ChallengeArea(String label) { this.label = label; }
    public String label() { return label; }
}
