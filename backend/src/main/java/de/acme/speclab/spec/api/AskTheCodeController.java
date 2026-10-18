package de.acme.speclab.spec.api;

import de.acme.speclab.persona.CurrentPersona;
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

    AskTheCodeController(AskTheCodeService askCode, SpecService specs, CurrentPersona persona) {
        this.askCode = askCode;
        this.specs = specs;
        this.persona = persona;
    }

    @PostMapping
    AskTheCodeService.AskCodeResponse ask(@PathVariable UUID specId, @RequestBody AskCodeRequest request) {
        return askCode.ask(specId, persona.get().id(), request.question(), specs.codeQuestionContext(specId));
    }

    record AskCodeRequest(String question) {}
}
