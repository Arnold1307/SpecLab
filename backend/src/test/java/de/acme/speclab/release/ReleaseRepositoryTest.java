package de.acme.speclab.release;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.feature.application.StageRules;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.release.application.ReleaseService;
import de.acme.speclab.release.domain.DemoPhase;
import de.acme.speclab.release.domain.Release;
import de.acme.speclab.release.infrastructure.DemoPhaseRepository;
import de.acme.speclab.release.infrastructure.ReleaseRepository;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jpa.test.autoconfigure.TestEntityManager;
import org.springframework.context.annotation.Import;

import static org.assertj.core.api.Assertions.assertThat;

// Hinweis: WorkItem hat keinen öffentlichen Konstruktor mit Feldern (nur die statische
// Fabrikmethode fromTicket(...)); SpecVersion wird über (workItemId, versionNo) erzeugt,
// nicht über (WorkItem, ...). Beides an die tatsächliche Stufe-1-Domäne angepasst,
// die Testlogik selbst entspricht dem Vorgabe-Brief.
@DataJpaTest
@Import({TestcontainersConfig.class, ReleaseService.class, StageService.class, StageRules.class})
class ReleaseRepositoryTest {
    @Autowired ReleaseRepository releases;
    @Autowired DemoPhaseRepository phases;
    @Autowired WorkItemRepository workItems;
    @Autowired SpecVersionRepository specs;
    @Autowired ReleaseService releaseService;
    @Autowired StageService stages;
    @Autowired TestEntityManager em;

    private WorkItem newWorkItem(String key) {
        return workItems.save(WorkItem.fromTicket(key, "Testkarte " + key, "Beschreibung", "FEATURE", "MEDIUM", "test-change", "lena"));
    }

    @Test void findsReleaseByWorkItemId() {
        var item = newWorkItem("REL-TEST-1");
        var spec = specs.save(new SpecVersion(item.getId(), 1));
        releases.save(new Release(item, spec));

        assertThat(releases.findByWorkItemId(item.getId())).isPresent();
    }

    @Test void cascadeDeletesPhases() {
        var item = newWorkItem("REL-TEST-2");
        var spec = specs.save(new SpecVersion(item.getId(), 1));
        var release = releases.save(new Release(item, spec));
        var phase = phases.save(new DemoPhase(release, DemoPhase.Phase.DESIGN_REVIEW));
        var releaseId = release.getId();
        var phaseId = phase.getId();

        // Persistenzkontext leeren, bevor wir das Release löschen: sonst hängt "phase" als
        // gemanagte Instanz weiter am (jetzt entfernten) Release und Hibernate meldet beim
        // Flush eine "transient instance"-Inkonsistenz, obwohl die Löschung selbst korrekt
        // über das DB-seitige ON DELETE CASCADE erfolgt.
        em.flush();
        em.clear();

        releases.deleteById(releaseId);
        em.flush();

        assertThat(phases.findById(phaseId)).isEmpty();
    }

    @Test void findsPhasesByReleaseIdAndPhase() {
        var item = newWorkItem("REL-TEST-3");
        var spec = specs.save(new SpecVersion(item.getId(), 1));
        var release = releases.save(new Release(item, spec));
        var phase = phases.save(new DemoPhase(release, DemoPhase.Phase.BUILD));

        assertThat(phases.findByReleaseIdAndPhase(release.getId(), DemoPhase.Phase.BUILD))
                .isPresent()
                .contains(phase);
    }

    @Test void releaseToProductionLeavesMergeCommitShaNull() {
        var item = newWorkItem("REL-TEST-4");
        stages.systemMove(item.getId(), Stage.ACCEPTED, null, "test");
        var spec = specs.save(new SpecVersion(item.getId(), 1));
        releases.save(new Release(item, spec));
        item = workItems.findById(item.getId()).orElseThrow();

        releaseService.releaseToProduction(item);

        var released = releases.findByWorkItemId(item.getId()).orElseThrow();
        assertThat(released.getStatus()).isEqualTo(Release.Status.RELEASED);
        assertThat(released.getMergeCommitSha()).isNull();
    }

    @Test void gate3StatusReturnsPendingBeforeApprovalAndApprovedAfterAcceptance() {
        var item = newWorkItem("REL-GATE3-1");
        var spec = specs.save(new SpecVersion(item.getId(), 1));
        var release = new Release(item, spec);
        release.setMergeCommitSha("abcdef1234567890abcdef1234567890abcdef12");
        release = releases.save(release);

        var pending = releaseService.gate3Status("REL-GATE3-1");
        assertThat(pending.status()).isEqualTo("pending");
        assertThat(pending.gate()).isEqualTo(3);
        assertThat(pending.releaseId()).isEqualTo(release.getId());

        stages.systemMove(item.getId(), Stage.ACCEPTED, null, "qa-approved");
        em.flush();
        em.clear();

        assertThat(releaseService.gate3Status("REL-GATE3-1").status()).isEqualTo("approved");
        assertThat(releaseService.gate3Status(release.getId().toString()).status()).isEqualTo("approved");
        assertThat(releaseService.gate3Status("abcdef1234567890abcdef1234567890abcdef12").status()).isEqualTo("approved");
    }

    @Test void gate3StatusThrowsNotFoundForUnknownVersion() {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> releaseService.gate3Status("v99.99.99-unknown"))
                .isInstanceOf(de.acme.speclab.shared.NotFoundException.class);
    }
}
