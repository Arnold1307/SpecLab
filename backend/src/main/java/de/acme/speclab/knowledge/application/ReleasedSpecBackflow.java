package de.acme.speclab.knowledge.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.knowledge.infrastructure.KnowledgeSourceRepository;
import de.acme.speclab.release.ReleaseSummary;
import de.acme.speclab.release.Releases;
import de.acme.speclab.shared.events.SpecReleased;
import de.acme.speclab.spec.SpecSummary;
import de.acme.speclab.spec.Specs;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/** Übernimmt eine freigegebene Spec nach dem Release als Wissensquelle (Art SPEC). Idempotent pro Release. */
@Component
class ReleasedSpecBackflow {

    static final String SYSTEM_AUTHOR = "system";

    private final KnowledgeSourceRepository sources;
    private final WorkItems workItems;
    private final Specs specs;
    private final Releases releases;

    ReleasedSpecBackflow(KnowledgeSourceRepository sources, WorkItems workItems, Specs specs, Releases releases) {
        this.sources = sources;
        this.workItems = workItems;
        this.specs = specs;
        this.releases = releases;
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void on(SpecReleased e) {
        if (sources.existsByOriginReleaseId(e.releaseId())) {
            return;
        }
        WorkItemView item = workItems.getById(e.workItemId());
        SpecSummary spec = specs.latestFor(e.workItemId()).orElse(null);
        if (spec == null) {
            return;
        }
        ReleaseSummary release = releases.traceSummary(e.workItemId())
                .filter(r -> r.id().equals(e.releaseId()))
                .orElse(null);
        String text = specs.renderedMarkdown(spec.id());
        var source = new KnowledgeSource(item.projectId(), item.key() + ": " + item.title(),
                KnowledgeKind.SPEC, null, text, SYSTEM_AUTHOR);
        source.attachOrigin(item.id(), spec.id(), e.releaseId(), spec.mergeRequestRef(),
                release == null ? null : release.mergeCommitSha());
        sources.save(source);
    }
}
