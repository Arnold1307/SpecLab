package de.acme.speclab.retention.application;

import de.acme.speclab.ai.AiAudit;
import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.AuditTrail;
import de.acme.speclab.identity.AccountPrivacy;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class RetentionService {
    private final AiAudit ai;
    private final AccountPrivacy accounts;
    private final AuditTrail audit;
    private final RetentionProperties properties;

    public RetentionService(AiAudit ai, AccountPrivacy accounts, AuditTrail audit, RetentionProperties properties) {
        this.ai = ai;
        this.accounts = accounts;
        this.audit = audit;
        this.properties = properties;
    }

    @Transactional
    public int pruneOldLlmPrompts(int days) {
        RetentionProperties.validate(days);
        int count = ai.purgePromptsOlderThan(Instant.now().minus(days, ChronoUnit.DAYS));
        audit.recordEvent("system", ActorKind.SYSTEM, null, "RETENTION_PRUNED_LLM_CALLS",
                "RETENTION", "llm_call", Map.of("count", count, "days", days));
        return count;
    }

    @Transactional
    public int pseudonymizeDepartedPersonas() {
        if (!properties.isPseudonymizationEnabled()) return 0;
        int days = properties.getPseudonymizationDays();
        int count = accounts.pseudonymizeDepartedPersonas(Instant.now().minus(days, ChronoUnit.DAYS));
        audit.recordEvent("system", ActorKind.SYSTEM, null, "RETENTION_PSEUDONYMIZED_PERSONAS",
                "RETENTION", "persona", Map.of("count", count, "days", days));
        return count;
    }
}
