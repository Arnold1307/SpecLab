package de.acme.speclab.ai.application;

import de.acme.speclab.ai.AiAudit;
import de.acme.speclab.ai.AuditEntry;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import java.time.Instant;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
class AiAuditService implements AiAudit {
    public static final String PURGED_MARKER = "[PURGED BY RETENTION POLICY]";

    private final LlmCallRepository calls;

    AiAuditService(LlmCallRepository calls) {
        this.calls = calls;
    }

    @Override
    public List<AuditEntry> recent() {
        return calls.findTop10ByOrderByCreatedAtDesc().stream()
                .map(c -> new AuditEntry(c.getPurpose(), c.getStatus(), c.getLatencyMs(), c.getCreatedAt(), c.getProvider(), c.getModel())).toList();
    }

    @Override
    @Transactional
    public int purgePromptsOlderThan(Instant threshold) {
        return calls.purgePromptsOlderThan(threshold, PURGED_MARKER);
    }
}
