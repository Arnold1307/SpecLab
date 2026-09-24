package de.acme.speclab.demo.api;

import de.acme.speclab.ai.AiAudit;
import de.acme.speclab.ai.AiStatus;
import de.acme.speclab.ai.AuditEntry;
import de.acme.speclab.ai.LlmGateway;
import org.flywaydb.core.Flyway;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
@RequestMapping("/api/demo")
class DemoController {
    record DemoStatus(AiStatus ai, List<AuditEntry> recentCalls) {}

    private final LlmGateway llm;
    private final AiAudit audit;
    private final Flyway flyway;

    DemoController(LlmGateway llm, AiAudit audit, Flyway flyway) {
        this.llm = llm;
        this.audit = audit;
        this.flyway = flyway;
    }

    @GetMapping("/status")
    DemoStatus status() {
        return new DemoStatus(llm.status(), audit.recent());
    }

    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    synchronized void reset() {
        flyway.clean();
        flyway.migrate();
    }
}
