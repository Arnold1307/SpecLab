package de.acme.speclab.ai;

import java.time.Instant;
import java.util.List;

public interface AiAudit {
    List<AuditEntry> recent();
    int purgePromptsOlderThan(Instant threshold);
}
