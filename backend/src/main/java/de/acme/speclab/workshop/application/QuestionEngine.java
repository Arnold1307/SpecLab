package de.acme.speclab.workshop.application;

import de.acme.speclab.ai.*;
import de.acme.speclab.shared.KnowledgeContext;
import de.acme.speclab.shared.AiUnavailableException;
import de.acme.speclab.workshop.DecisionView;
import de.acme.speclab.workshop.domain.ChallengeArea;
import de.acme.speclab.workshop.domain.Step;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class QuestionEngine {
    private final LlmGateway llm;
    private final KnowledgeContext knowledge;
    private final ModelChoices modelChoices;
    private Duration timeout = Duration.ofSeconds(30);

    public QuestionEngine(LlmGateway llm, KnowledgeContext knowledge, ModelChoices modelChoices) {
        this.llm = llm; this.knowledge = knowledge; this.modelChoices = modelChoices;
    }

    @Value("${speclab.ai.question-timeout:30s}")
    void setTimeout(Duration timeout) { this.timeout = timeout; }

    public ValidatedTurn next(TurnContext ctx) {
        return next(ctx, modelChoices == null ? null : modelChoices.selected(ctx.personaId(), LlmPurpose.GRILL));
    }
    public ValidatedTurn next(TurnContext ctx, ModelRef selected) {
        // The legacy wiki search has no project scope. Do not send another project's documents.
        String system = ctx.step() == Step.CHALLENGE
                ? PromptTemplates.render("challenge", Map.of("areasDone", areasText(ctx.areasDone())))
                : PromptTemplates.render("understand", Map.of());
        String kb = knowledge.forProject(ctx.projectId(), KnowledgeContext.DEFAULT_MAX_CHARS);
        String user = (kb.isEmpty() ? "" : kb + "\n") + userPrompt(ctx)
            + "\nProjektbezogener Code-/Wiki-Kontext ist nicht verfuegbar. Keine Code-Belege erfinden.";
        LlmPurpose purpose = ctx.step() == Step.CHALLENGE ? LlmPurpose.WORKSHOP_CHALLENGE : LlmPurpose.WORKSHOP_UNDERSTAND;
        Map<String, String> hints = Map.of("ticketKey", ctx.ticketKey(), "step", ctx.step().name(),
                "turnIndex", String.valueOf(ctx.turnIndex()), "lastAnswer", nz(ctx.lastAnswer()));

        QuestionTurn raw = llm.structured(new LlmRequest(purpose, system, user, ctx.workItemId(), ctx.personaId(), timeout, hints, selected), QuestionTurn.class);
        Optional<ValidatedTurn> ok = validate(raw, ctx, kb);
        if (ok.isPresent()) return ok.get();

        String retryUser = user + "\n\nDeine letzte Antwort war ungültig: Sie enthielt keine Frage. "
                + "Antworte erneut als JSON mit genau einer Frage im Feld \"question\".";
        raw = llm.structured(new LlmRequest(purpose, system, retryUser, ctx.workItemId(), ctx.personaId(), timeout, hints, selected), QuestionTurn.class);
        return validate(raw, ctx, kb).orElseThrow(() -> new AiUnavailableException(
                "Der KI-Partner hat keine verwertbare Frage geliefert. Deine Antworten sind gespeichert.", null));
    }

    Optional<ValidatedTurn> validate(QuestionTurn t, TurnContext ctx) {
        return validate(t, ctx, "");
    }
    private Optional<ValidatedTurn> validate(QuestionTurn t, TurnContext ctx, String suppliedKnowledge) {
        if (t == null || t.question() == null || t.question().isBlank()) return Optional.empty();
        List<String> choices = clean(t.choices(), 4);
        List<String> sources = clean(t.sources(), 5).stream()
                .filter(source -> source.matches("kb:[0-9a-fA-F-]{36}") && suppliedKnowledge.contains("[" + source + "]")).toList();
        List<String> openPoints = clean(t.newOpenPoints(), 3);
        QuestionTurn.DecisionDraft decision = ctx.turnIndex() == 0 || t.decision() == null
                || blank(t.decision().topic()) || blank(t.decision().text()) ? null : t.decision();
        return Optional.of(new ValidatedTurn(decision, resolveOpenPoint(t.resolvesOpenPointId(), ctx.decisions()),
                openPoints, area(t.challengeAreaDone()), t.question().trim(), choices, sources, t.readyForNextStep(), blank(t.recommendedAnswer()) ? null : t.recommendedAnswer().trim().substring(0, Math.min(t.recommendedAnswer().trim().length(), 2000))));
    }

    private static UUID resolveOpenPoint(String id, List<DecisionView> decisions) {
        if (id == null) return null;
        List<DecisionView> open = decisions.stream().filter(d -> "OPEN".equals(d.status())).toList();
        if ("FIRST_OPEN".equals(id)) return open.isEmpty() ? null : open.get(0).id();
        return open.stream().map(DecisionView::id).filter(u -> u.toString().equals(id)).findFirst().orElse(null);
    }

    private static ChallengeArea area(String code) {
        if (code == null) return null;
        try { return ChallengeArea.valueOf(code); } catch (IllegalArgumentException e) { return null; }
    }

    private static List<String> clean(List<String> in, int max) {
        if (in == null) return List.of();
        return in.stream().filter(Objects::nonNull).map(String::trim).filter(s -> !s.isEmpty())
                .distinct().limit(max).toList();
    }

    private static String userPrompt(TurnContext ctx) {
        String decisions = ctx.decisions().stream().map(d -> "OPEN".equals(d.status())
                        ? "- [OFFEN id=" + d.id() + "] " + d.text()
                        : "- [ENTSCHIEDEN] " + d.topic() + ": " + d.text())
                .collect(Collectors.joining("\n"));
        return "<ticket>\n" + ctx.ticketKey() + ": " + ctx.title() + "\n" + nz(ctx.description()) + "\n</ticket>\n"
                + "<wiki>\nCode- und Wiki-Kontext nicht verfuegbar.\n</wiki>\n"
                + "<entscheidungen>\n" + decisions + "\n</entscheidungen>\n"
                + "Letzte Frage: " + nz(ctx.lastQuestion()) + "\n"
                + "Letzte Antwort: " + nz(ctx.lastAnswer()) + "\n"
                + "Bisher gestellte Fragen in diesem Schritt: " + ctx.turnIndex();
    }

    private static String areasText(List<String> done) {
        return done.isEmpty() ? "noch keiner" : String.join(", ", done);
    }
    private static boolean blank(String s) { return s == null || s.isBlank(); }
    private static String nz(String s) { return s == null ? "" : s; }
}
