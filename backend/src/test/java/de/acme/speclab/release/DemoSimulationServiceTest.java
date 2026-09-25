package de.acme.speclab.release;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.feature.application.StageRules;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.release.application.DemoSimulationService;
import de.acme.speclab.release.domain.Release;
import de.acme.speclab.release.infrastructure.DemoPhaseRepository;
import de.acme.speclab.release.infrastructure.ReleaseRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.domain.SpecVersion;
import de.acme.speclab.spec.infrastructure.SpecVersionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

// Hinweise zu Abweichungen vom task-4-brief.md-Codebeispiel (siehe task-4-report.md für Details):
// - org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest (Spring Boot 4.1.1
//   Paket-Split, siehe Task 1/2/3-Reports) statt org.springframework.boot.test.autoconfigure.orm.jpa.
// - @MockBean gibt es in Spring Boot 4.1.1/Spring Framework 7 nicht mehr - ersetzt durch
//   org.springframework.test.context.bean.override.mockito.MockitoBean.
// - @TestPropertySource setzt direkt speclab.ai.provider=scripted statt SPECLAB_AI_PROVIDER=scripted:
//   DemoSimulationService liest den Provider über den echten, bereits injizierten
//   @Value("${speclab.ai.provider}") (siehe AiConfig - das ist im echten application.yml
//   ${SPECLAB_AI_PROVIDER:anthropic}), nicht über System.getenv(...) direkt.
// - @Transactional(propagation = Propagation.NOT_SUPPORTED): @DataJpaTest wickelt jede Testmethode
//   sonst in EINE Transaktion, die erst am Testende zurückgerollt wird. runPhases(...) läuft aber
//   @Async auf einem ANDEREN Thread und schreibt dort (Release/DemoPhase-Inserts mit FK auf
//   work_item_id/release_id) - Postgres' FK-Prüfung blockiert in diesem Fall auf der noch offenen,
//   nicht committeten Transaktion des Testthreads, die aber ihrerseits nie committet, weil der
//   Testthread gerade in await() wartet: klassischer Deadlock. NOT_SUPPORTED sorgt dafür, dass
//   jeder Repository-Aufruf im Test einzeln (auto-)committet, bevor der Async-Thread lesen/schreiben
//   muss.
// - stages.systemMove(item.getId(), Stage.APPROVED, "test") (Brief, 3 Argumente) passt nicht zur
//   echten 4-Parameter-Signatur (id, to, personaId, reason) - personaId=null ergänzt (gleiche
//   Konvention wie SpecLifecycleListener für systemgetriebene Übergänge).
// - await()-Timeout auf 20s statt 15s: die Brief-eigene Sleep-Spanne (2000 + random.nextInt(3000)
//   ms) pro Phase kann im ungünstigsten Fall (3x knapp 5s) sehr nah an 15s herankommen; 20s gibt
//   ausreichend Puffer, ohne die Sleep-Werte selbst zu verändern.
@DataJpaTest
@EnableAsync
@Transactional(propagation = Propagation.NOT_SUPPORTED)
@TestPropertySource(properties = {"speclab.ai.provider=scripted"})
@Import({TestcontainersConfig.class, DemoSimulationService.class, StageService.class, StageRules.class})
class DemoSimulationServiceTest {
    @Autowired DemoSimulationService demo;
    @Autowired ReleaseRepository releases;
    @Autowired DemoPhaseRepository phases;
    @Autowired WorkItemRepository workItems;
    @Autowired SpecVersionRepository specs;
    @Autowired StageService stages;
    @MockitoBean LlmGateway llm;

    @Test
    void startsAndCompletesAllPhases() {
        var item = workItems.save(WorkItem.fromTicket("PROJ-993", "Test", "Test", "FEATURE", "HIGH", "test", "lena"));
        stages.systemMove(item.getId(), Stage.APPROVED, null, "test");
        specs.save(new SpecVersion(item.getId(), 1));
        // Ohne die gemeinsame Transaktion (siehe NOT_SUPPORTED oben) liefert systemMove(...) eine
        // ANDERE, frisch geladene WorkItem-Instanz zurück und mutiert nicht die hier gehaltene
        // "item"-Variable (kein gemeinsamer Persistence-Context mehr) - deshalb neu laden.
        item = workItems.findById(item.getId()).orElseThrow();
        final UUID itemId = item.getId();

        demo.startDemoSimulation(item);

        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            var release = releases.findByWorkItemId(itemId).orElseThrow();
            var demoPhases = phases.findByReleaseId(release.getId());
            assertThat(demoPhases).hasSize(3)
                    .allMatch(p -> p.getCompletedAt() != null);
            assertThat(release.getStatus()).isEqualTo(Release.Status.DEMO_DONE);
        });
    }

    @Test
    void throwsIfNotApproved() {
        var item = workItems.save(WorkItem.fromTicket("PROJ-992", "Test", "Test", "FEATURE", "HIGH", "test", "lena"));
        specs.save(new SpecVersion(item.getId(), 1));

        assertThatThrownBy(() -> demo.startDemoSimulation(item))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("APPROVED");
    }
}
