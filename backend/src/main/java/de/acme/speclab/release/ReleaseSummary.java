package de.acme.speclab.release;

import java.time.LocalDateTime;
import java.util.UUID;

public record ReleaseSummary(UUID id, String status, LocalDateTime releasedAt,
        LocalDateTime deployedToProdAt, String mergeCommitSha) {}
