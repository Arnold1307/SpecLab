package de.acme.speclab.integration;

/** Public seam for the settings module: applies new Jira connection values without restart. */
public interface JiraConnectionUpdater {
    /** Switches the running Jira client. Refused when Jira was not enabled at startup. Keeps the old one on failure. */
    void apply(String baseUrl, String email, String apiToken, String projectKey);
}
