package de.acme.speclab.spec.application;

import de.acme.speclab.ai.*;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.KnowledgeContext;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.AiUnavailableException;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.workshop.DecisionView;
import de.acme.speclab.workshop.WorkshopDecisions;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

@Service
public class SpecGenerationService {
    private final WorkItems workItems;
    private final WorkshopDecisions decisions;
    private final LlmGateway llm;
    private final SpecService specs;
    private final TransactionTemplate tx;
    private final KnowledgeContext knowledge;
    private final ModelChoices modelChoices;
    private Duration timeout = Duration.ofSeconds(120);

    public SpecGenerationService(WorkItems workItems, WorkshopDecisions decisions, LlmGateway llm,
                                 SpecService specs, TransactionTemplate tx, KnowledgeContext knowledge, ModelChoices modelChoices) {
        this.workItems = workItems; this.decisions = decisions; this.llm = llm; this.specs = specs; this.tx = tx;
        this.knowledge = knowledge; this.modelChoices = modelChoices;
    }

    @Value("${speclab.ai.spec-timeout:120s}")
    void setTimeout(Duration timeout) { this.timeout = timeout; }

    public SpecView generate(String key, PersonaView who, Consumer<String> status) {
        WorkItemView item = workItems.get(key);
        if (item.stage() != Stage.DRAFT) throw new DomainRuleViolation("Die Spec kann nur im Entwurf erzeugt werden.");
        List<DecisionView> all = decisions.decisionsFor(item.id());
        List<DecisionView> decided = all.stream().filter(d -> "DECIDED".equals(d.status())).toList();
        if (decided.isEmpty()) throw new DomainRuleViolation("Bitte zuerst in der Werkstatt mindestens eine Frage beantworten.");

        status.accept("Anforderungen werden formuliert …");
        String kb = knowledge.forProject(item.projectId(), KnowledgeContext.DEFAULT_MAX_CHARS);
        String user = (kb.isEmpty() ? "" : kb + "\n")
                + "<ticket source=\"ticket:" + item.key() + "\">\n" + item.key() + ": " + item.title() + "\n" + item.description() + "\n</ticket>\n"
                + "<entscheidungen>\n" + decided.stream().map(d -> "- [decision:" + d.id() + "] " + d.topic() + ": " + d.text()).collect(Collectors.joining("\n"))
                + "\n</entscheidungen>\n<offene_punkte>\n"
                + all.stream().filter(d -> "OPEN".equals(d.status())).map(d -> "- " + d.text()).collect(Collectors.joining("\n"))
                + "\n</offene_punkte>";
        LlmRequest req = new LlmRequest(LlmPurpose.SPEC_GENERATE, PromptTemplates.render("generate-spec", Map.of()), user,
                item.id(), who.id(), timeout, Map.of("ticketKey", item.key()),
                modelChoices == null ? null : modelChoices.selected(who.id(), LlmPurpose.SPEC_GENERATE));
        SpecDraft draft = llm.structured(req, SpecDraft.class);
        if (!valid(draft)) {
            status.accept("Die KI formuliert noch einmal …");
            draft = llm.structured(new LlmRequest(req.purpose(), req.system(), user
                    + "\n\nDeine letzte Antwort war unvollständig: Jede Anforderung braucht Titel, Text und mindestens ein Szenario.",
                    req.workItemId(), req.personaId(), timeout, req.hints(), req.modelRef()), SpecDraft.class);
            if (!valid(draft)) throw new AiUnavailableException("Die KI konnte keine vollständige Spec erzeugen. Bitte erneut versuchen.", null);
        }
        status.accept("Szenarien und Aufgaben werden gespeichert …");
        SpecDraft finalDraft = SpecCitations.cite(draft, kb, item, decided, req.modelRef());
        return tx.execute(s -> specs.applyDraft(item.id(), finalDraft, who.id()));
    }

    static boolean valid(SpecDraft d) {
        return d != null && d.requirements() != null && !d.requirements().isEmpty() && d.tasks() != null
                && d.requirements().stream().allMatch(r -> r.title() != null && !r.title().isBlank()
                && r.text() != null && !r.text().isBlank() && r.scenarios() != null && !r.scenarios().isEmpty());
    }
}
