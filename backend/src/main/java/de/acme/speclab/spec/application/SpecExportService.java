package de.acme.speclab.spec.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.ApiClientContext;
import de.acme.speclab.shared.KnowledgeContext;
import de.acme.speclab.spec.application.SpecPackageRenderer.DecisionEntry;
import de.acme.speclab.spec.application.SpecPackageRenderer.PackageInput;
import de.acme.speclab.spec.application.SpecPackageRenderer.RequirementEntry;
import de.acme.speclab.spec.application.SpecPackageRenderer.ScenarioEntry;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.workshop.WorkshopDecisions;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Export und MCP lesen über diesen Dienst, damit beide dieselbe Fassung liefern. */
@Service
@Transactional(readOnly = true)
public class SpecExportService {
    private static final Set<String> KNOWLEDGE_KINDS = Set.of("GLOSSARY", "STANDARD");

    private final SpecExportAccess access;
    private final WorkItems workItems;
    private final WorkshopDecisions decisions;
    private final KnowledgeContext knowledge;
    private final SpecPackageRenderer renderer;

    public SpecExportService(SpecExportAccess access, WorkItems workItems, WorkshopDecisions decisions,
                             KnowledgeContext knowledge, SpecPackageRenderer renderer) {
        this.access = access; this.workItems = workItems; this.decisions = decisions;
        this.knowledge = knowledge; this.renderer = renderer;
    }

    public String render(UUID specVersionId, ApiClientContext client) {
        SpecVersion v = access.check(specVersionId, client);
        WorkItemView item = workItems.getById(v.getWorkItemId());
        List<RequirementEntry> requirements = v.getRequirements().stream()
                .map(r -> new RequirementEntry(r.getRequirementKey(), r.getTitle(), r.getText(), r.getSources(), r.getDependsOn(),
                        r.getScenarios().stream()
                                .map(s -> new ScenarioEntry(s.getTitle(), s.getGiven(), s.getWhen(), s.getThen())).toList()))
                .toList();
        List<DecisionEntry> decisionEntries = decisions.decisionsFor(v.getWorkItemId()).stream()
                .map(d -> new DecisionEntry(d.topic(), d.status(), d.text())).toList();
        return renderer.render(new PackageInput(item.key(), v.getId(), v.getVersionNo(), v.getStatus().name(),
                v.getWhy(), v.getWhat(), v.getAssumptions(), requirements, decisionEntries,
                knowledge.acceptedOfKinds(item.projectId(), KNOWLEDGE_KINDS)));
    }

    public List<UUID> exportableFor(ApiClientContext client) {
        return access.exportable(client).stream().map(SpecVersion::getId).toList();
    }
}
