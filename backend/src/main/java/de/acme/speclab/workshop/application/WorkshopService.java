package de.acme.speclab.workshop.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.events.DecisionsChanged;
import de.acme.speclab.shared.events.KbProposalsSuggested;
import de.acme.speclab.workshop.DecisionView;
import de.acme.speclab.workshop.WorkshopDecisions;
import de.acme.speclab.workshop.WorkshopSummary;
import de.acme.speclab.workshop.domain.*;
import de.acme.speclab.workshop.infrastructure.*;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Instant;
import java.util.*;

@Service
public class WorkshopService implements WorkshopDecisions {
    /** Merkt sich in der Sitzung, ob die letzte KI-Frage "bereit für den nächsten Schritt" war. */
    private final de.acme.speclab.ai.ModelChoices modelChoices;
    private final Map<UUID, Boolean> ready = new java.util.concurrent.ConcurrentHashMap<>();

    private final WorkshopSessionRepository sessions;
    private final WorkshopMessageRepository messages;
    private final DecisionRepository decisions;
    private final WorkItems workItems;
    private final Personas personas;
    private final QuestionEngine engine;
    private final ApplicationEventPublisher events;
    private final TransactionTemplate tx;

    public WorkshopService(WorkshopSessionRepository sessions, WorkshopMessageRepository messages,
                           DecisionRepository decisions, WorkItems workItems, Personas personas,
                           QuestionEngine engine, ApplicationEventPublisher events, TransactionTemplate tx,
                           de.acme.speclab.ai.ModelChoices modelChoices) {
        this.sessions = sessions; this.messages = messages; this.decisions = decisions; this.workItems = workItems;
        this.personas = personas; this.engine = engine; this.events = events; this.tx = tx; this.modelChoices = modelChoices;
    }

    public SessionView start(String key, PersonaView who) {
        WorkItemView item = workItems.get(key);
        return tx.execute(s -> {
            WorkshopSession session = sessions.findByWorkItemId(item.id())
                    .orElseGet(() -> sessions.save(new WorkshopSession(item.id())));
            return view(session);
        });
    }

    public SessionView view(UUID sessionId) {
        return tx.execute(s -> view(session(sessionId)));
    }

    public void recordAnswer(UUID sessionId, UUID questionId, String text, PersonaView who) {
        tx.executeWithoutResult(s -> {
            WorkshopSession session = session(sessionId);
            WorkshopMessage last = messages.findTopBySessionIdOrderBySeqDesc(sessionId)
                    .orElseThrow(() -> new DomainRuleViolation("Diese Frage ist nicht mehr aktuell."));
            if (messages.claimAnswer(questionId) == 0) {
                String by = answeredBy(sessionId, questionId);
                throw new DomainRuleViolation(by == null ? "Diese Frage ist nicht mehr aktuell."
                        : "Diese Frage wurde gerade von " + by + " beantwortet.");
            }
            if (!last.getId().equals(questionId)) throw new DomainRuleViolation("Diese Frage ist nicht mehr aktuell.");
            messages.save(WorkshopMessage.user(sessionId, last.getSeq() + 1, session.getStep(), who.id(), text.trim()));
        });
    }

    public TurnResult nextQuestion(UUID sessionId, PersonaView who) {
        return nextQuestion(sessionId, who, false);
    }

    /** {@code withDocs}: Modus „mit Doku“ (/grill-with-docs), liefert Wissensvorschläge zusätzlich zur Frage. */
    public TurnResult nextQuestion(UUID sessionId, PersonaView who, boolean withDocs) {
        // 1) Kontext lesen (kurze Transaktion)
        record Prep(TurnResult existing, TurnContext ctx, UUID lastUserMessageId) {}
        Prep prep = tx.execute(s -> {
            WorkshopSession session = session(sessionId);
            if (session.getStep() == Step.GENERATE || session.getStep() == Step.HANDOVER)
                throw new DomainRuleViolation("In diesem Schritt stellt die KI keine Fragen.");
            List<WorkshopMessage> all = messages.findBySessionIdOrderBySeqAsc(sessionId);
            WorkshopMessage last = all.isEmpty() ? null : all.get(all.size() - 1);
            if (last != null && last.isAi() && !last.isAnswered()) {
                return new Prep(result(session, last), null, null);
            }
            WorkItemView item = workItems.getById(session.getWorkItemId());
            int turnIndex = (int) all.stream().filter(m -> m.isAi() && m.getStep() == session.getStep()).count();
            WorkshopMessage lastAi = all.stream().filter(WorkshopMessage::isAi).reduce((a, b) -> b).orElse(null);
            boolean answeredInThisStep = last != null && !last.isAi() && last.getStep() == session.getStep();
            TurnContext ctx = new TurnContext(item.id(), item.key(), item.title(), item.description(), session.getStep(),
                    decisionViews(sessionId), session.getChallengeAreasDone(), turnIndex,
                    lastAi == null ? null : lastAi.getContent(),
                    answeredInThisStep ? last.getContent() : null, who.id(), item.projectId(), withDocs);
            return new Prep(null, ctx, answeredInThisStep ? last.getId() : null);
        });
        if (prep.existing() != null) return prep.existing();

        // 2) KI außerhalb der Transaktion
        var selected = modelChoices.selected(who.id(), de.acme.speclab.ai.LlmPurpose.GRILL);
        ValidatedTurn turn = engine.next(prep.ctx(), selected);

        // 3) Ergebnis speichern (kurze Transaktion)
        return tx.execute(s -> {
            WorkshopSession session = session(sessionId);
            boolean changed = false;
            var resolved = turn.resolvesOpenPointId() == null ? java.util.Optional.<Decision>empty()
                    : decisions.findById(turn.resolvesOpenPointId()).filter(Decision::isOpen);
            if (resolved.isPresent()) {
                // Offener Punkt wird zur Entscheidung – keine zweite, doppelte Entscheidung anlegen
                resolved.get().resolve(prep.lastUserMessageId(),
                        turn.decision() == null ? null : turn.decision().topic(),
                        turn.decision() == null ? prep.ctx().lastAnswer() : turn.decision().text());
                changed = true;
            } else if (turn.decision() != null) {
                decisions.save(Decision.decided(sessionId, prep.lastUserMessageId(), turn.decision().topic(), turn.decision().text()));
                changed = true;
            }
            for (String p : turn.newOpenPoints()) { decisions.save(Decision.open(sessionId, p)); changed = true; }
            session.markAreaDone(turn.challengeAreaDone());
            int seq = messages.findTopBySessionIdOrderBySeqDesc(sessionId).map(WorkshopMessage::getSeq).orElse(0) + 1;
            WorkshopMessage q = messages.save(WorkshopMessage.ai(sessionId, seq, session.getStep(),
                    turn.question(), turn.choices(), turn.sources(), turn.recommendedAnswer()));
            q.recordModel(selected);
            session.countQuestion();
            ready.put(sessionId, turn.readyForNextStep());
            workItems.updateStageHint(session.getWorkItemId(), hint(session, sessionId));
            if (changed) events.publishEvent(new DecisionsChanged(session.getWorkItemId()));
            if (withDocs && !turn.kbProposals().isEmpty()) {
                events.publishEvent(new KbProposalsSuggested(session.getWorkItemId(), prep.ctx().projectId(),
                        turn.kbProposals().stream().map(p -> new KbProposalsSuggested.Proposal(p.kind(), p.title(), p.text()))
                                .toList(), who.id()));
            }
            return result(session, q);
        });
    }

    public SessionView changeStep(UUID sessionId, Step target, PersonaView who) {
        return tx.execute(s -> {
            WorkshopSession session = session(sessionId);
            Step current = session.getStep();
            boolean next = target.ordinal() == current.ordinal() + 1;
            boolean back = target.ordinal() < current.ordinal() && target != Step.HANDOVER;
            if (!next && !back) throw new DomainRuleViolation("Bitte die Schritte der Reihe nach gehen.");
            // Erst die Sitzung ändern: claimAnswer räumt danach den Persistenzkontext (clearAutomatically), das
            // würde eine noch ungeflushte Änderung an session sonst stillschweigend verwerfen.
            session.goTo(target);
            messages.findTopBySessionIdOrderBySeqDesc(sessionId)
                    .filter(m -> m.isAi() && !m.isAnswered())
                    .ifPresent(m -> messages.claimAnswer(m.getId()));   // offene Frage überspringen
            ready.remove(sessionId);
            workItems.updateStageHint(session.getWorkItemId(), hint(session, sessionId));
            return view(session);
        });
    }

    public DecisionView editDecision(UUID sessionId, UUID decisionId, String text, PersonaView who) {
        return tx.execute(s -> {
            WorkshopSession session = session(sessionId);
            Decision d = decisions.findById(decisionId).filter(x -> x.getSessionId().equals(sessionId))
                    .orElseThrow(() -> new NotFoundException("Diese Entscheidung gibt es nicht."));
            d.edit(text.trim());
            events.publishEvent(new DecisionsChanged(session.getWorkItemId()));
            return d.view();
        });
    }

    // ---- WorkshopDecisions ----
    @Override
    public String workItemKeyForSession(UUID sessionId) {
        return tx.execute(s -> workItems.getById(session(sessionId).getWorkItemId()).key());
    }
    @Override
    public List<DecisionView> decisionsFor(UUID workItemId) {
        return tx.execute(s -> sessions.findByWorkItemId(workItemId).map(x -> decisionViews(x.getId())).orElse(List.of()));
    }

    @Override
    public List<de.acme.speclab.workshop.WorkshopExchange> transcript(UUID workItemId) {
        return tx.execute(s -> sessions.findByWorkItemId(workItemId).map(session ->
                messages.findBySessionIdOrderBySeqAsc(session.getId()).stream()
                        .map(m -> new de.acme.speclab.workshop.WorkshopExchange(m.getId(), m.getSeq(), m.getSender(),
                                m.getContent(), m.getPersonaId(), personas.find(m.getPersonaId())
                                        .map(PersonaView::name).orElse(null), m.getCreatedAt())).toList()).orElse(List.of()));
    }

    @Override
    public int challengeAreasDone(UUID workItemId) {
        return tx.execute(s -> sessions.findByWorkItemId(workItemId).map(x -> x.getChallengeAreasDone().size()).orElse(0));
    }

    @Override
    public Optional<WorkshopSummary> summary(UUID workItemId) {
        return tx.execute(s -> sessions.findByWorkItemId(workItemId).map(x -> {
            Instant last = messages.findTopBySessionIdOrderBySeqDesc(x.getId()).map(WorkshopMessage::getCreatedAt).orElse(null);
            return new WorkshopSummary(x.getId(), x.getStep().name(), x.getQuestionCount(), x.getChallengeAreasDone().size(), last);
        }));
    }

    // ---- intern ----
    private WorkshopSession session(UUID id) {
        return sessions.findById(id).orElseThrow(() -> new NotFoundException("Diese Werkstatt gibt es nicht."));
    }

    private List<DecisionView> decisionViews(UUID sessionId) {
        return decisions.findBySessionIdOrderByCreatedAtAsc(sessionId).stream().map(Decision::view).toList();
    }

    private String answeredBy(UUID sessionId, UUID questionId) {
        List<WorkshopMessage> all = messages.findBySessionIdOrderBySeqAsc(sessionId);
        for (int i = 0; i < all.size() - 1; i++) {
            if (all.get(i).getId().equals(questionId) && !all.get(i + 1).isAi())
                return personas.find(all.get(i + 1).getPersonaId()).map(PersonaView::name).orElse("jemand anderem");
        }
        return null;
    }

    private String hint(WorkshopSession session, UUID sessionId) {
        return switch (session.getStep()) {
            case UNDERSTAND -> "Frage " + messages.findBySessionIdOrderBySeqAsc(sessionId).stream()
                    .filter(m -> m.isAi() && m.getStep() == Step.UNDERSTAND).count();
            case CHALLENGE -> "Prüfen " + session.getChallengeAreasDone().size() + "/6";
            case GENERATE -> "Spec wird erzeugt";
            case HANDOVER -> "Bereit zum Einreichen";
        };
    }

    private MessageView messageView(WorkshopMessage m) {
        String name = m.getPersonaId() == null ? null : personas.find(m.getPersonaId()).map(PersonaView::name).orElse(null);
        return new MessageView(m.getId(), m.getSeq(), m.getStep().name(), m.getSender(), m.getContent(), m.getChoices(),
                m.getSources(), m.isAnswered(), m.getPersonaId(), name, m.getCreatedAt(), m.getRecommendedAnswer(), m.getModelRef());
    }

    private TurnResult result(WorkshopSession session, WorkshopMessage q) {
        return new TurnResult(messageView(q), decisionViews(session.getId()), session.getChallengeAreasDone(),
                ready.getOrDefault(session.getId(), false));
    }

    private SessionView view(WorkshopSession session) {
        List<WorkshopMessage> all = messages.findBySessionIdOrderBySeqAsc(session.getId());
        UUID pending = all.isEmpty() ? null : all.get(all.size() - 1).isAi() && !all.get(all.size() - 1).isAnswered()
                ? all.get(all.size() - 1).getId() : null;
        return new SessionView(session.getId(), workItems.getById(session.getWorkItemId()).key(), session.getStep().name(),
                session.getQuestionCount(), session.getChallengeAreasDone(), all.stream().map(this::messageView).toList(),
                decisionViews(session.getId()), pending, ready.getOrDefault(session.getId(), false));
    }
}
