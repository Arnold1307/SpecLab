package de.acme.speclab.integration;

import java.time.Instant;

/** Published by the Jira poller for each linked ticket that changed since the last poll. */
public record JiraStatusChanged(String ticketKey, String statusName, Instant updated) {}
