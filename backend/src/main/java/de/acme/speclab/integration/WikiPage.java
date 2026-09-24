package de.acme.speclab.integration;

import java.time.Instant;

public record WikiPage(String path, String branch, String title, String contentMd, String commitHash, Instant updatedAt) {
    public String ref() { return path + "@" + commitHash; }
}
