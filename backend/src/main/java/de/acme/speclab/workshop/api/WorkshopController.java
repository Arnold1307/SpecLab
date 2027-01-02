package de.acme.speclab.workshop.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.SseSupport;
import de.acme.speclab.shared.WorkItemAccess;
import de.acme.speclab.workshop.DecisionView;
import de.acme.speclab.workshop.application.SessionView;
import de.acme.speclab.workshop.application.WorkshopService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.UUID;

@RestController
class WorkshopController {
    public record ModelRequest(de.acme.speclab.ai.ModelRef modelRef) {}
    private final de.acme.speclab.ai.ModelChoices modelChoices;
    private final WorkshopService workshop;
    private final CurrentPersona persona;
    private final SseSupport sse;
    private final WorkItemAccess access;

    WorkshopController(WorkshopService workshop, CurrentPersona persona, SseSupport sse,
            de.acme.speclab.ai.ModelChoices modelChoices, WorkItemAccess access) {
        this.access = access;
        this.workshop = workshop; this.persona = persona; this.sse = sse; this.modelChoices = modelChoices;
    }

    @PostMapping("/api/work-items/{key}/workshop")
    SessionView start(@PathVariable String key) {
        access.read(key);
        return workshop.start(key, persona.get());
    }

    @GetMapping("/api/workshops/{id}")
    SessionView view(@PathVariable UUID id) {
        access.read(workshop.workItemKeyForSession(id));
        return workshop.view(id);
    }

    @PostMapping("/api/workshops/{id}/next")
    SseEmitter next(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean withDocs,
                   @RequestBody(required = false) ModelRequest request) {
        contribute(id);
        PersonaView who = persona.get();
        if (request != null && request.modelRef() != null)
            modelChoices.choose(who.id(), de.acme.speclab.ai.LlmPurpose.GRILL, request.modelRef());
        return sse.run(status -> {
            status.accept("liest Ticket und Code-Wissen …");
            return workshop.nextQuestion(id, who, withDocs);
        });
    }

    @PostMapping("/api/workshops/{id}/answers")
    SseEmitter answer(@PathVariable UUID id, @RequestParam(defaultValue = "false") boolean withDocs,
                      @Valid @RequestBody Dtos.AnswerRequest r) {
        contribute(id);
        PersonaView who = persona.get();
        if (r.modelRef() != null) modelChoices.choose(who.id(), de.acme.speclab.ai.LlmPurpose.GRILL, r.modelRef());
        workshop.recordAnswer(id, r.questionId(), r.text(), who);   // 400/409 als JSON, bevor der Stream startet
        return sse.run(status -> {
            status.accept("Antwort gespeichert – KI denkt nach …");
            return workshop.nextQuestion(id, who, withDocs);
        });
    }

    @PostMapping("/api/workshops/{id}/step")
    SessionView step(@PathVariable UUID id, @Valid @RequestBody Dtos.StepRequest r) {
        contribute(id);
        return workshop.changeStep(id, r.step(), persona.get());
    }

    @PatchMapping("/api/workshops/{id}/decisions/{decisionId}")
    DecisionView edit(@PathVariable UUID id, @PathVariable UUID decisionId, @Valid @RequestBody Dtos.EditDecisionRequest r) {
        contribute(id);
        return workshop.editDecision(id, decisionId, r.text(), persona.get());
    }

    /** Vor dem Start des Streams prüfen: Werkstätten fremder Projekte liefern 404, VIEWER lesen nur. */
    private void contribute(UUID sessionId) { access.contribute(workshop.workItemKeyForSession(sessionId)); }
}
