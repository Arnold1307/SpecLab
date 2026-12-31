package de.acme.speclab.shared;

public enum Stage {
    DRAFT("To Do"), APPROVAL("To Do"), IMPLEMENTATION("In Progress"),
    DEV_TEST("In Review"), STAGING("In Review"), PRODUCTION("Done"),
    // ← Neu für Stufe 2 (siehe .superpowers/sdd/2026-09-25-speclab-stufe2/task-1-brief.md):
    APPROVED("In Progress"),       // Nach Gate 1 (Reviewer + PO Freigabe); IMPLEMENTATION erst nach Empfangsbestätigung
    IN_DEMO("In Progress"),        // Demo-Simulation läuft
    DEMO_DONE("In Progress"),      // Nach Demo-Completion
    IN_ACCEPTANCE("In Review"),    // Gate 2 läuft
    ACCEPTED("In Review"),         // Nach Gate 2 (QA + RE Abnahme)
    RELEASED("Done"),              // Nach Production-Release
    ARCHIVED("Done");              // Versionslos, gelesen

    private final String jiraStatus;
    Stage(String jiraStatus) { this.jiraStatus = jiraStatus; }
    public String jiraStatus() { return jiraStatus; }
    public boolean isDelivery() { return ordinal() >= IMPLEMENTATION.ordinal(); }
}
