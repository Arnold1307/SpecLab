package de.acme.speclab.workshop.application;

import de.acme.speclab.ai.*;
import de.acme.speclab.integration.CodeWiki;
import de.acme.speclab.shared.KnowledgeContext;
import de.acme.speclab.integration.WikiPage;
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
    /** Modus „mit Doku“: Vorschläge für Glossar und Entscheidungen, nur wenn sie durch die Antwort belegt sind. */
    static final int MAX_PROPOSAL_TITLE = 200;
    static final int MAX_PROPOSAL_TEXT = 10_000;
    static final String DOCS_RULE ="\n\nModus „mit Doku“: Schlage in \"kbProposals\" höchstens drei Einträge vor, "
            + "Art \"GLOSSARY\" oder \"DECISION\", mit \"title\" und \"text\". Nur, was die letzte Antwort hergibt.";

    private final LlmGateway llm;
    private final WikiContextService wikiContext;
    private final CodeWiki wiki;
    private final KnowledgeContext knowledge;
    private Duration timeout = Duration.ofSeconds(30);

    public QuestionEngine(LlmGateway llm, WikiContextService wikiContext, CodeWiki wiki, KnowledgeContext knowledge) {
        this.llm = llm; this.wikiContext = wikiContext; this.wiki = wiki; this.knowledge = knowledge;
    }

    @Value("${speclab.ai.question-timeout:30s}")
    void setTimeout(Duration timeout) { this.timeout = timeout; }

    public ValidatedTurn next(TurnContext ctx) {
        List<WikiPage> pages = wikiContext.pagesFor(ctx.title(), ctx.lastAnswer());
        String system = ctx.step() == Step.CHALLENGE
                ? PromptTemplates.render("challenge", Map.of("areasDone", areasText(ctx.areasDone())))
                : PromptTemplates.render("understand", Map.of());
        String kb = knowledge.forProject(ctx.projectId(), KnowledgeContext.DEFAULT_MAX_CHARS);
        String user = (kb.isEmpty() ? "" : kb + "\n") + userPrompt(ctx, pages)
                + (ctx.withDocs() ? DOCS_RULE : "");
        LlmPurpose purpose = ctx.step() == Step.CHALLENGE ? LlmPurpose.WORKSHOP_CHALLENGE : LlmPurpose.WORKSHOP_UNDERSTAND;
        Map<String, String> hints = Map.of("ticketKey", ctx.ticketKey(), "step", ctx.step().name(),
                "turnIndex", String.valueOf(ctx.turnIndex()), "lastAnswer", nz(ctx.lastAnswer()));

        QuestionTurn raw = llm.structured(new LlmRequest(purpose, system, user, ctx.workItemId(), ctx.personaId(), timeout, hints), QuestionTurn.class);
        Optional<ValidatedTurn> ok = validate(raw, ctx);
        if (ok.isPresent()) return ok.get();

        String retryUser = user + "\n\nDeine letzte Antwort war ungültig: Sie enthielt keine Frage. "
                + "Antworte erneut als JSON mit genau einer Frage im Feld \"question\".";
        raw = llm.structured(new LlmRequest(purpose, system, retryUser, ctx.workItemId(), ctx.personaId(), timeout, hints), QuestionTurn.class);
        return validate(raw, ctx).orElseThrow(() -> new AiUnavailableException(
                "Der KI-Partner hat keine verwertbare Frage geliefert. Deine Antworten sind gespeichert.", null));
    }

    Optional<ValidatedTurn> validate(QuestionTurn t, TurnContext ctx) {
        if (t == null || t.question() == null || t.question().isBlank()) return Optional.empty();
        List<String> choices = clean(t.choices(), 4);
        List<String> sources = clean(t.sources(), 5).stream().filter(wiki::exists).toList();
        List<String> openPoints = clean(t.newOpenPoints(), 3);
        QuestionTurn.DecisionDraft decision = ctx.turnIndex() == 0 || t.decision() == null
                || blank(t.decision().topic()) || blank(t.decision().text()) ? null : t.decision();
        return Optional.of(new ValidatedTurn(decision, resolveOpenPoint(t.resolvesOpenPointId(), ctx.decisions()),
                openPoints, area(t.challengeAreaDone()), t.question().trim(), choices, sources, t.readyForNextStep(),
                recommended(t.recommendedAnswer()), proposals(t.kbProposals())));
    }

    private static List<QuestionTurn.KbProposal> proposals(List<QuestionTurn.KbProposal> in) {
        if (in == null) return List.of();
        return in.stream().filter(Objects::nonNull)
                .filter(p -> "GLOSSARY".equals(p.kind()) || "DECISION".equals(p.kind()))
                .filter(p -> !blank(p.title()) && !blank(p.text()))
                .map(p -> new QuestionTurn.KbProposal(p.kind(), p.title().trim(), p.text().trim()))
                // Wissensgrenzen (Titel 200 Zeichen, Inhalt 200 KB); zu lange Vorschläge verwerfen, statt die Frage zu kippen
                .filter(p -> p.title().length() <= MAX_PROPOSAL_TITLE && p.text().length() <= MAX_PROPOSAL_TEXT)
                .limit(3).toList();
    }

    private static String recommended(String text) {
        if (text == null) return null;
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return null;
        return trimmed.length() > 2000 ? trimmed.substring(0, 2000) : trimmed;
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

    private static String userPrompt(TurnContext ctx, List<WikiPage> pages) {
        String wikiText = pages.stream().map(p -> "[" + p.ref() + "] " + p.title() + "\n"
                + (p.contentMd().length() > 1500 ? p.contentMd().substring(0, 1500) : p.contentMd()))
                .collect(Collectors.joining("\n\n"));
        String decisions = ctx.decisions().stream().map(d -> "OPEN".equals(d.status())
                        ? "- [OFFEN id=" + d.id() + "] " + d.text()
                        : "- [ENTSCHIEDEN] " + d.topic() + ": " + d.text())
                .collect(Collectors.joining("\n"));
        return "<ticket>\n" + ctx.ticketKey() + ": " + ctx.title() + "\n" + nz(ctx.description()) + "\n</ticket>\n"
                + "<wiki>\n" + wikiText + "\n</wiki>\n"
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
