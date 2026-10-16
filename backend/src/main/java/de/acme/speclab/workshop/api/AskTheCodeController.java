package de.acme.speclab.workshop.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.workshop.application.AskTheCodeService;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/specs/{specId}/ask-code")
class AskTheCodeController {
    private final AskTheCodeService askCode;
    private final CurrentPersona persona;

    AskTheCodeController(AskTheCodeService askCode, CurrentPersona persona) {
        this.askCode = askCode;
        this.persona = persona;
    }

    @PostMapping
    AskTheCodeService.AskCodeResponse ask(@PathVariable UUID specId, @RequestBody AskCodeRequest request) {
        return askCode.ask(specId, persona.get().id(), request.question());
    }

    record AskCodeRequest(String question) {}
}
