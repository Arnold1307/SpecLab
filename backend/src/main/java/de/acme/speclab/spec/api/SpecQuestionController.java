package de.acme.speclab.spec.api;

import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.spec.application.SpecQuestionService;
import de.acme.speclab.spec.application.SpecQuestionView;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
class SpecQuestionController {
    record QuestionRequest(String text) {}
    record AnswerRequest(String answer) {}

    private final SpecQuestionService questions;
    private final CurrentPersona persona;

    SpecQuestionController(SpecQuestionService questions, CurrentPersona persona) {
        this.questions = questions; this.persona = persona;
    }

    @GetMapping("/api/specs/{vid}/questions")
    List<SpecQuestionView> list(@PathVariable UUID vid) { return questions.listFor(vid); }

    @PostMapping("/api/specs/{vid}/questions")
    @ResponseStatus(HttpStatus.CREATED)
    SpecQuestionView ask(@PathVariable UUID vid, @RequestBody QuestionRequest r) {
        return questions.ask(vid, r.text(), persona.get());
    }

    @PostMapping("/api/spec-questions/{qid}/answer")
    SpecQuestionView answer(@PathVariable UUID qid, @RequestBody AnswerRequest r) {
        return questions.answer(qid, r.answer(), persona.get());
    }
}
