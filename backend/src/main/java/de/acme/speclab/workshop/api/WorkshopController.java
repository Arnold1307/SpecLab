package de.acme.speclab.workshop.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.SseSupport;
import de.acme.speclab.workshop.DecisionView;
import de.acme.speclab.workshop.application.SessionView;
import de.acme.speclab.workshop.application.WorkshopService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.UUID;

@RestController
class WorkshopController {
    private final WorkshopService workshop;
    private final CurrentPersona persona;
    private final SseSupport sse;

    WorkshopController(WorkshopService workshop, CurrentPersona persona, SseSupport sse) {
        this.workshop = workshop; this.persona = persona; this.sse = sse;
    }

    @PostMapping("/api/work-items/{key}/workshop")
    SessionView start(@PathVariable String key) { return workshop.start(key, persona.get()); }

    @GetMapping("/api/workshops/{id}")
    SessionView view(@PathVariable UUID id) { return workshop.view(id); }

    @PostMapping("/api/workshops/{id}/next")
    SseEmitter next(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean withDocs) {
        PersonaView who = persona.get();
        return sse.run(status -> {
            status.accept("liest Ticket und Code-Wissen …");
            return workshop.nextQuestion(id, who, withDocs);
        });
    }

    @PostMapping("/api/workshops/{id}/answers")
    SseEmitter answer(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean withDocs,
                      @Valid @RequestBody Dtos.AnswerRequest r) {
        PersonaView who = persona.get();
        workshop.recordAnswer(id, r.questionId(), r.text(), who);   // 400/409 als JSON, bevor der Stream startet
        return sse.run(status -> {
            status.accept("Antwort gespeichert – KI denkt nach …");
            return workshop.nextQuestion(id, who, withDocs);
        });
    }

    @PostMapping("/api/workshops/{id}/step")
    SessionView step(@PathVariable UUID id, @Valid @RequestBody Dtos.StepRequest r) {
        return workshop.changeStep(id, r.step(), persona.get());
    }

    @PatchMapping("/api/workshops/{id}/decisions/{decisionId}")
    DecisionView edit(@PathVariable UUID id, @PathVariable UUID decisionId, @Valid @RequestBody Dtos.EditDecisionRequest r) {
        return workshop.editDecision(id, decisionId, r.text(), persona.get());
    }
}
