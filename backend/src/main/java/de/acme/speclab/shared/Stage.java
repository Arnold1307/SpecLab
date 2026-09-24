package de.acme.speclab.shared;

public enum Stage {
    DRAFT("To Do"), APPROVAL("To Do"), IMPLEMENTATION("In Progress"),
    DEV_TEST("In Review"), STAGING("In Review"), PRODUCTION("Done");

    private final String jiraStatus;
    Stage(String jiraStatus) { this.jiraStatus = jiraStatus; }
    public String jiraStatus() { return jiraStatus; }
    public boolean isDelivery() { return ordinal() >= IMPLEMENTATION.ordinal(); }
}
