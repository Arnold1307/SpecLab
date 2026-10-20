package de.acme.speclab.workshop;

import de.acme.speclab.ai.AiStatus;
import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.LlmRequest;
import de.acme.speclab.integration.CodeWiki;
import de.acme.speclab.integration.WikiPage;
import de.acme.speclab.shared.AiUnavailableException;
import de.acme.speclab.workshop.application.*;
import de.acme.speclab.workshop.domain.ChallengeArea;
import de.acme.speclab.workshop.domain.Step;
import org.junit.jupiter.api.Test;
import java.util.*;
import static org.assertj.core.api.Assertions.*;

class QuestionEngineTest {
    static final UUID OPEN_ID = UUID.randomUUID();

    static class FakeGateway implements LlmGateway {
        final Deque<QuestionTurn> answers = new ArrayDeque<>();
        final List<LlmRequest> requests = new ArrayList<>();
        public String complete(LlmRequest r) { throw new UnsupportedOperationException(); }
        @SuppressWarnings("unchecked")
        public <T> T structured(LlmRequest r, Class<T> type) { requests.add(r); return (T) answers.pop(); }
        public AiStatus status() { return new AiStatus("fake", "fake", false, "fake"); }
    }

    static class FakeWiki implements CodeWiki {
        public List<WikiPage> search(String q, String b, int l) {
            return List.of(new WikiPage("openwiki/payment.md", "dev", "Zahlung", "Circuit Breaker", "a3f9c2", null));
        }
        public Optional<WikiPage> get(String p, String b) { return Optional.empty(); }
        public boolean exists(String ref) { return ref.equals("openwiki/payment.md@a3f9c2"); }
    }

    final FakeGateway gw = new FakeGateway();
    final QuestionEngine engine = new QuestionEngine(gw, new WikiContextService(new FakeWiki()), new FakeWiki(),
            (projectId, maxChars) -> "");

    static TurnContext ctx(int turn) {
        return new TurnContext(UUID.randomUUID(), "PROJ-347", "Payment-Retry", "Zahlungen wiederholen",
                Step.CHALLENGE, List.of(new DecisionView(OPEN_ID, "Doppelbestellung?", "Doppelbestellung?", "OPEN")),
                List.of(), turn, "Welche Anbieter?", "Stripe", "lena", UUID.randomUUID());
    }

    static QuestionTurn turn(String question, List<String> choices, List<String> sources, String resolves, String area) {
        return new QuestionTurn(new QuestionTurn.DecisionDraft("Anbieter", "Stripe"), resolves, List.of(" neu ", ""),
                area, question, choices, sources, false, null);
    }

    @Test
    void keepsTrimmedRecommendedAnswer() {
        gw.answers.push(new QuestionTurn(null, null, List.of(), null, "Wie viele Versuche?", List.of("1", "2"),
                List.of(), false, " 3 Versuche "));
        assertThat(engine.next(ctx(1)).recommendedAnswer()).isEqualTo("3 Versuche");
    }

    @Test
    void keepsOnlyGlossaryAndDecisionProposalsUpToThree() {
        gw.answers.push(new QuestionTurn(null, null, List.of(), null, "Frage?", List.of("a", "b"), List.of(), false, null,
                List.of(new QuestionTurn.KbProposal("GLOSSARY", "Retry", "Wiederholung"),
                        new QuestionTurn.KbProposal("FILE", "Ignoriert", "x"),
                        new QuestionTurn.KbProposal("DECISION", "Timeout", "30 s"),
                        new QuestionTurn.KbProposal("GLOSSARY", " ", "leer"),
                        new QuestionTurn.KbProposal("DECISION", "A", "a"),
                        new QuestionTurn.KbProposal("DECISION", "B", "b"))));
        assertThat(engine.next(ctx(1)).kbProposals()).extracting(QuestionTurn.KbProposal::title)
                .containsExactly("Retry", "Timeout", "A");
    }

    @Test
    void dropsProposalsThatWouldExceedKnowledgeLimits() {
        String longTitle = "T".repeat(201);
        gw.answers.push(new QuestionTurn(null, null, List.of(), null, "Frage?", List.of("a", "b"), List.of(), false, null,
                List.of(new QuestionTurn.KbProposal("GLOSSARY", longTitle, "zu langer Titel"),
                        new QuestionTurn.KbProposal("GLOSSARY", "Retry", "x".repeat(10_001)),
                        new QuestionTurn.KbProposal("DECISION", "Timeout", "30 s"))));
        assertThat(engine.next(ctx(1)).kbProposals()).extracting(QuestionTurn.KbProposal::title)
                .containsExactly("Timeout");
    }

    @Test
    void blankRecommendedAnswerBecomesNull() {
        gw.answers.push(new QuestionTurn(null, null, List.of(), null, "Wie viele Versuche?", List.of("1", "2"),
                List.of(), false, "   "));
        assertThat(engine.next(ctx(1)).recommendedAnswer()).isNull();
    }

    @Test
    void removesInventedSourcesAndLimitsChoices() {
        gw.answers.push(turn("Wie viele Versuche?", List.of("1", "2", "3", "4", "5", " ", "2"),
                List.of("openwiki/payment.md@a3f9c2", "openwiki/erfunden.md@000"), null, null));
        ValidatedTurn t = engine.next(ctx(1));
        assertThat(t.sources()).containsExactly("openwiki/payment.md@a3f9c2");
        assertThat(t.choices()).containsExactly("1", "2", "3", "4");
        assertThat(t.newOpenPoints()).containsExactly("neu");
    }

    @Test
    void resolvesFirstOpenPlaceholderAndIgnoresUnknownIdsAndAreas() {
        gw.answers.push(turn("Frage?", List.of("a", "b"), List.of(), "FIRST_OPEN", "RANDFAELLE"));
        assertThat(engine.next(ctx(1)).resolvesOpenPointId()).isEqualTo(OPEN_ID);
        assertThat(engine.next(ctxWith(turn("Frage?", List.of("a"), List.of(), UUID.randomUUID().toString(), "QUATSCH")))
                .resolvesOpenPointId()).isNull();
    }

    private TurnContext ctxWith(QuestionTurn next) { gw.answers.push(next); return ctx(1); }

    @Test
    void mapsChallengeArea() {
        gw.answers.push(turn("Frage?", List.of("a", "b"), List.of(), null, "PERFORMANCE"));
        assertThat(engine.next(ctx(1)).challengeAreaDone()).isEqualTo(ChallengeArea.PERFORMANCE);
    }

    @Test
    void firstTurnHasNoDecisionEvenIfModelInventsOne() {
        gw.answers.push(turn("Erste Frage?", List.of("a", "b"), List.of(), null, null));
        assertThat(engine.next(ctx(0)).decision()).isNull();
    }

    @Test
    void emptyQuestionIsRetriedOnceWithCorrectionHint() {
        gw.answers.addLast(turn("  ", List.of("a"), List.of(), null, null));
        gw.answers.addLast(turn("Jetzt richtig?", List.of("a", "b"), List.of(), null, null));
        assertThat(engine.next(ctx(1)).question()).isEqualTo("Jetzt richtig?");
        assertThat(gw.requests.get(1).user()).contains("Deine letzte Antwort war ungültig");
    }

    @Test
    void twoInvalidAnswersBecomeFriendlyError() {
        gw.answers.addLast(turn("", List.of(), List.of(), null, null));
        gw.answers.addLast(turn("", List.of(), List.of(), null, null));
        assertThatThrownBy(() -> engine.next(ctx(1))).isInstanceOf(AiUnavailableException.class);
    }

    @Test
    void promptMarksTicketAndWikiAsDataAndPassesScriptHints() {
        gw.answers.push(turn("Frage?", List.of("a", "b"), List.of(), null, null));
        engine.next(ctx(2));
        LlmRequest r = gw.requests.get(0);
        assertThat(r.user()).contains("<ticket>").contains("<wiki>").contains("[OFFEN id=" + OPEN_ID + "]");
        assertThat(r.system()).contains("Auf Herz & Nieren prüfen");
        assertThat(r.hints()).containsEntry("turnIndex", "2").containsEntry("step", "CHALLENGE")
                .containsEntry("lastAnswer", "Stripe").containsEntry("ticketKey", "PROJ-347");
    }
}
