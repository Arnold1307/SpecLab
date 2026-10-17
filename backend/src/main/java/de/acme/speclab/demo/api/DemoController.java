package de.acme.speclab.demo.api;

import de.acme.speclab.ai.AiAudit;
import de.acme.speclab.ai.AiStatus;
import de.acme.speclab.ai.AuditEntry;
import de.acme.speclab.ai.LlmGateway;
import org.springframework.web.bind.annotation.*;
import java.util.List;

/** Demo status (AI mode, recent AI calls). The reset lives in {@link DemoResetController} (demo profile only). */
@RestController
@RequestMapping("/api/demo")
class DemoController {
    record DemoStatus(AiStatus ai, List<AuditEntry> recentCalls) {}

    private final LlmGateway llm;
    private final AiAudit audit;

    DemoController(LlmGateway llm, AiAudit audit) {
        this.llm = llm;
        this.audit = audit;
    }

    @GetMapping("/status")
    DemoStatus status() {
        return new DemoStatus(llm.status(), audit.recent());
    }
}
