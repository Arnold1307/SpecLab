package de.acme.speclab.spec.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.shared.WorkItemAccess;
import de.acme.speclab.spec.application.SpecService;
import de.acme.speclab.workshop.AskTheCodeService;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/specs/{specId}/ask-code")
class AskTheCodeController {
    private final AskTheCodeService askCode;
    private final SpecService specs;
    private final CurrentPersona persona;
    private final WorkItemAccess access;

    AskTheCodeController(AskTheCodeService askCode, SpecService specs, CurrentPersona persona, WorkItemAccess access) {
        this.askCode = askCode;
        this.specs = specs;
        this.persona = persona;
        this.access = access;
    }

    @PostMapping
    AskTheCodeService.AskCodeResponse ask(@PathVariable UUID specId, @RequestBody AskCodeRequest request) {
        var summary = specs.summary(specId);
        access.require(summary.workItemId(), "VIEWER", "BA", "RE", "DEV", "QA", "PO", "PROJECT_ADMIN");
        access.requireTokenScope("spec:read");
        return askCode.ask(specId, persona.get().id(), request.question(), specs.renderedMarkdown(specId), request.modelRef());
    }

    record AskCodeRequest(String question, de.acme.speclab.ai.ModelRef modelRef) {}
}
