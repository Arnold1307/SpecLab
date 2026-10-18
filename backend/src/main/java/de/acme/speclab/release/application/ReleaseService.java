package de.acme.speclab.release.application;

import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.release.domain.Release;
import de.acme.speclab.release.infrastructure.ReleaseRepository;
import de.acme.speclab.release.infrastructure.WorkItemLookupRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.shared.events.SpecReleased;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

// Hinweise zu Abweichungen vom task-4-brief.md-Codebeispiel (siehe task-4-report.md):
// - StageService.systemMove(...) braucht 4 statt 3 Argumente (personaId) - wie in Task 2/3, hier
//   mit personaId=null für den systemgetriebenen Übergang (gleiche Konvention wie
//   SpecLifecycleListener).
// - releases.findByWorkItemId(...).orElseThrow(() -> new RuntimeException(...)) ersetzt durch
//   NotFoundException, damit GlobalExceptionHandler automatisch auf 404/ProblemDetail mappt statt
//   auf einen nackten 500er.
// - Event: de.acme.speclab.shared.events.SpecReleased (Record, wie alle anderen Domain-Events in
//   diesem Package: SpecApproved, StageChanged, SpecSubmitted, ChangesRequested,
//   DecisionsChanged) statt einer neuen, package-privaten SpecReleasedEvent-Klasse direkt in
//   release.application - folgt der bereits etablierten Konvention, damit ein späterer Task (siehe
//   progress.md: "ReleaseService.releaseToProduction triggert SpecReleased event (Task 5)") den
//   Event-Typ am gewohnten Ort findet.
@Service
@Transactional
public class ReleaseService implements de.acme.speclab.release.Releases {
    private final ReleaseRepository releases;
    private final WorkItemLookupRepository workItems;
    private final StageService stages;
    private final ApplicationEventPublisher events;

    public ReleaseService(
            ReleaseRepository releases,
            WorkItemLookupRepository workItems,
            StageService stages,
            ApplicationEventPublisher events) {
        this.releases = releases;
        this.workItems = workItems;
        this.stages = stages;
        this.events = events;
    }

    /** REST-Einstieg: löst die WorkItem-Id auf, wie DemoSimulationService.startDemoSimulation(UUID). */
    public void releaseToProduction(UUID workItemId) {
        WorkItem item = workItems.findById(workItemId)
                .orElseThrow(() -> new NotFoundException("Unbekanntes Feature."));
        releaseToProduction(item);
    }

    public void releaseToProduction(WorkItem item) {
        if (item.getStage() != Stage.ACCEPTED) {
            throw new DomainRuleViolation("Nur ACCEPTED Specs können freigegeben werden");
        }
        var release = releases.findByWorkItemId(item.getId())
                .orElseThrow(() -> new NotFoundException("Kein Release für dieses Feature gefunden"));
        release.setStatus(Release.Status.RELEASED);
        release.setReleasedAt(LocalDateTime.now());
        release.setDeployedToProdAt(LocalDateTime.now());
        releases.save(release);

        stages.systemMove(item.getId(), Stage.RELEASED, null, "Released to production");
        events.publishEvent(new SpecReleased(item.getId(), release.getId()));
    }

    @Transactional(readOnly = true)
    public Release getStatus(UUID releaseId) {
        return releases.findById(releaseId)
                .orElseThrow(() -> new NotFoundException("Release nicht gefunden"));
    }

    @Transactional(readOnly = true)
    public Optional<Release> findByWorkItem(UUID workItemId) {
        return releases.findByWorkItemId(workItemId);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<de.acme.speclab.release.ReleaseSummary> traceSummary(UUID workItemId) {
        return releases.findByWorkItemId(workItemId).map(r -> new de.acme.speclab.release.ReleaseSummary(
                r.getId(), r.getStatus().name(), r.getReleasedAt(), r.getDeployedToProdAt(), r.getMergeCommitSha()));
    }
}
