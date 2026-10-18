package de.acme.speclab.integration.infrastructure;

import java.time.Instant;

record JiraIssue(String key, String summary, String description, String issueType, String priority,
                 String statusName, Instant updated) {}
