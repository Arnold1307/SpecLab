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
import java.util.List;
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
        java.util.Map<UUID, String> criterionIds = criterionIdResolver.resolve(v, history);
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
                v.getRequirements().stream()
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
                        .toList(),
                decisions.stream()
                        .sorted(Comparator.comparing(DecisionEntry::topic))
                        .map(d -> new Decision(d.topic(), d.status(), nz(d.text())))
                        .toList(),
                knowledge.stream()
                        .sorted(Comparator.comparing(KnowledgeContext.AcceptedEntry::kind)
                                .thenComparing(KnowledgeContext.AcceptedEntry::title))
                        .map(k -> new KnowledgeItem(k.kind(), k.title(), nz(k.text())))
                        .toList(),
                ticketPlan.stream()
                        .map(p -> new PlanItem(p.requirementKey(), p.title(), List.copyOf(p.scenarioTitles()),
                                List.copyOf(p.blockedBy()), p.action().name(), nz(p.ticketKey())))
                        .toList());
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
