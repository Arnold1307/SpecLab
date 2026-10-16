package de.acme.speclab.ai.application;

import de.acme.speclab.ai.AiAudit;
import de.acme.speclab.ai.AuditEntry;
import de.acme.speclab.ai.infrastructure.LlmCallRepository;
import org.springframework.stereotype.Service;
import java.util.List;

@Service
class AiAuditService implements AiAudit {
    private final LlmCallRepository calls;

    AiAuditService(LlmCallRepository calls) {
        this.calls = calls;
    }

    @Override
    public List<AuditEntry> recent() {
        return calls.findTop10ByOrderByCreatedAtDesc().stream()
                .map(c -> new AuditEntry(c.getPurpose(), c.getStatus(), c.getLatencyMs(), c.getCreatedAt())).toList();
    }
}
