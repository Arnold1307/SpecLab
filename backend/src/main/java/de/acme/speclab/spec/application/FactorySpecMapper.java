package de.acme.speclab.spec.application;

import de.acme.speclab.shared.KnowledgeContext;
import de.acme.speclab.spec.application.FactorySpecDocument.Decision;
import de.acme.speclab.spec.application.FactorySpecDocument.KnowledgeItem;
import de.acme.speclab.spec.application.FactorySpecDocument.PlanItem;
import de.acme.speclab.spec.application.FactorySpecDocument.Requirement;
import de.acme.speclab.spec.application.FactorySpecDocument.Scenario;
import de.acme.speclab.spec.application.SpecPackageRenderer.DecisionEntry;
import de.acme.speclab.spec.domain.SpecVersion;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Wandelt eine Spec-Version in das Paketmodell um. Ohne I/O; Reihenfolge ist fest, damit der Hash stabil bleibt. */
@Component
public class FactorySpecMapper {
    private final CriterionIdResolver criterionIdResolver;

    public FactorySpecMapper() {
        this(new CriterionIdResolver());
    }

    public FactorySpecMapper(CriterionIdResolver criterionIdResolver) {
        this.criterionIdResolver = criterionIdResolver;
    }

    public FactorySpecDocument map(String workItemKey, String title, SpecVersion v, List<DecisionEntry> decisions,
                                   List<KnowledgeContext.AcceptedEntry> knowledge,
                                   List<de.acme.speclab.spec.application.PlanItem> ticketPlan) {
        return map(workItemKey, title, v, List.of(v), decisions, knowledge, ticketPlan);
    }

    public FactorySpecDocument map(String workItemKey, String title, SpecVersion v, List<SpecVersion> history,
                                   List<DecisionEntry> decisions,
                                   List<KnowledgeContext.AcceptedEntry> knowledge,
                                   List<de.acme.speclab.spec.application.PlanItem> ticketPlan) {
        Map<UUID, String> criterionIds = criterionIdResolver.resolve(v, history);
        List<Requirement> requirements = v.getRequirements().stream()
                .sorted(Comparator.comparingInt(r -> r.getSeq()))
                .map(r -> new Requirement(
                        r.getRequirementKey(),
                        r.getTitle(),
                        nz(r.getText()),
                        List.copyOf(r.getSources()),
                        List.copyOf(r.getDependsOn()),
                        r.getScenarios().stream()
                                .sorted(Comparator.comparingInt(s -> s.getSeq()))
                                .map(s -> new Scenario(
                                        criterionIds.getOrDefault(s.getId(), "AK-1"),
                                        s.getTitle(),
                                        nz(s.getGiven()),
                                        nz(s.getWhen()),
                                        nz(s.getThen())))
                                .toList()))
                .toList();
        return new FactorySpecDocument(
                FactorySpecDocument.FORMAT,
                workItemKey,
                nz(title),
                v.getId(),
                v.getVersionNo(),
                v.getStatus().name(),
                nz(v.getWhy()),
                nz(v.getWhat()),
                nz(v.getDesignMd()),
                List.copyOf(v.getAssumptions()),
                requirements,
                decisions.stream()
                        .sorted(Comparator.comparing(DecisionEntry::topic))
                        .map(d -> new Decision(d.topic(), d.status(), nz(d.text())))
                        .toList(),
                knowledge.stream()
                        .sorted(Comparator.comparing(KnowledgeContext.AcceptedEntry::kind)
                                .thenComparing(KnowledgeContext.AcceptedEntry::title))
                        .map(k -> new KnowledgeItem(k.kind(), k.title(), nz(k.text())))
                        .toList(),
                mapTicketPlan(ticketPlan, requirements));
    }

    /** Aktion create/link, Szenarien als AK-n, Blocker als TP-n in Planreihenfolge. */
    private static List<PlanItem> mapTicketPlan(List<de.acme.speclab.spec.application.PlanItem> ticketPlan,
                                                List<Requirement> requirements) {
        Map<String, Map<String, String>> akByReqAndTitle = new HashMap<>();
        for (Requirement requirement : requirements) {
            Map<String, String> byTitle = new HashMap<>();
            for (Scenario scenario : requirement.scenarios()) {
                byTitle.putIfAbsent(scenario.title(), scenario.criterionId());
            }
            akByReqAndTitle.put(requirement.key().toString(), byTitle);
        }
        Map<String, String> tpByTitle = new LinkedHashMap<>();
        for (int i = 0; i < ticketPlan.size(); i++) {
            tpByTitle.putIfAbsent(ticketPlan.get(i).title(), "TP-" + (i + 1));
        }
        return ticketPlan.stream()
                .map(p -> new PlanItem(
                        p.requirementKey(),
                        p.title(),
                        p.scenarioTitles().stream()
                                .map(title -> akByReqAndTitle
                                        .getOrDefault(p.requirementKey(), Map.of())
                                        .getOrDefault(title, title))
                                .toList(),
                        p.blockedBy().stream()
                                .map(title -> tpByTitle.getOrDefault(title, title))
                                .toList(),
                        mapAction(p.action()),
                        nz(p.ticketKey())))
                .toList();
    }

    private static String mapAction(TicketAction action) {
        return action == TicketAction.CREATE ? "create" : "link";
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
