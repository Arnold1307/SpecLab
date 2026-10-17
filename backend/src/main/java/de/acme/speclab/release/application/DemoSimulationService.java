package de.acme.speclab.release.application;

import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.LlmPurpose;
import de.acme.speclab.ai.LlmRequest;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.release.domain.DemoPhase;
import de.acme.speclab.release.domain.Release;
import de.acme.speclab.release.infrastructure.DemoPhaseRepository;
import de.acme.speclab.release.infrastructure.ReleaseRepository;
import de.acme.speclab.release.infrastructure.SpecVersionLookupRepository;
import de.acme.speclab.release.infrastructure.WorkItemLookupRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Stage;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Lazy;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

// Hinweise zu Abweichungen vom task-4-brief.md-Codebeispiel (siehe task-4-report.md für Details):
// - StageService.systemMove(...) braucht 4 statt 3 Argumente (personaId), wie schon in Task 2/3.
// - WorkItem hat kein getTitle()/getLatestSpec() (nur getId/getKey/getStage) - Titel-Text ersetzt
//   durch getKey(), die "letzte Spec" kommt über SpecVersionLookupRepository (siehe dort).
// - LlmGateway hat keine call(...)-Methode/LlmRequest(prompt, purpose)-Konstruktor; die reale API
//   ist complete(LlmRequest): String mit dem 7-Parameter-LlmRequest-Record aus Stufe 1
//   (purpose, system, user, workItemId, personaId, timeout, hints). Neuer LlmPurpose.DEMO_SIMULATE
//   ergänzt (nicht-brechende Erweiterung, siehe LlmPurpose.java).
// - "scripted"-Modus wird über den injizierten @Value("${speclab.ai.provider}") gelesen statt über
//   System.getenv(...) direkt: speclab.ai.provider ist im echten application.yml bereits
//   ${SPECLAB_AI_PROVIDER:anthropic} (siehe AiConfig), System.getenv(...) läuft daran vorbei und
//   ist in Tests über @TestPropertySource nicht kontrollierbar/nicht deterministisch.
// - Idempotenz (Brief-Vorgabe: "idempotent if called twice"): startDemoSimulation(WorkItem) prüft
//   zuerst, ob für dieses WorkItem schon ein Release existiert (release.work_item_id ist in V3
//   UNIQUE) und kehrt in dem Fall no-op zurück, statt eine DataIntegrityViolationException zu
//   riskieren.
// - Self-Invocation/@Async: startDemoSimulation(WorkItem) selbst ist NICHT @Async (siehe unten,
//   Abschnitt "Warum @Async nicht direkt auf startDemoSimulation liegt").
@Service
public class DemoSimulationService {
    private final ReleaseRepository releases;
    private final DemoPhaseRepository phases;
    private final WorkItemLookupRepository workItems;
    private final SpecVersionLookupRepository specVersions;
    private final StageService stages;
    private final LlmGateway llm;
    private final String aiProvider;
    private final DemoSimulationService self;
    private final Random random = new Random();

    public DemoSimulationService(
            ReleaseRepository releases,
            DemoPhaseRepository phases,
            WorkItemLookupRepository workItems,
            SpecVersionLookupRepository specVersions,
            StageService stages,
            LlmGateway llm,
            @Value("${speclab.ai.provider}") String aiProvider,
            @Lazy DemoSimulationService self) {
        this.releases = releases;
        this.phases = phases;
        this.workItems = workItems;
        this.specVersions = specVersions;
        this.stages = stages;
        this.llm = llm;
        this.aiProvider = aiProvider;
        this.self = self;
    }

    /** REST-Einstieg: löst die WorkItem-Id in eine echte, geladene Entity auf und delegiert an die
        entity-basierte, brief-literale Methode (die auch der Test direkt aufruft). */
    public void startDemoSimulation(UUID workItemId) {
        WorkItem item = workItems.findById(workItemId)
                .orElseThrow(() -> new NotFoundException("Unbekanntes Feature."));
        startDemoSimulation(item);
    }

    // Warum @Async nicht direkt auf dieser Methode liegt: der Brief-Test ruft
    // startDemoSimulation(item) direkt auf und erwartet in throwsIfNotApproved() eine SYNCHRONE
    // DomainRuleViolation (assertThatThrownBy ohne await()). Ein @Async void-Methodenaufruf über den
    // Proxy gibt aber sofort zurück, ohne auf den Methodenkörper zu warten - eine dort geworfene
    // Exception würde nur den stillen AsyncUncaughtExceptionHandler erreichen, nie den Aufrufer.
    // Deshalb bleibt die Validierung + das schnelle Anlegen von Release/IN_DEMO synchron (jeder
    // einzelne Repository-/StageService-Aufruf ist für sich bereits transaktional), und nur die
    // eigentliche 3-Phasen-Simulation (die langsame, ggf. mehrere Sekunden dauernde Arbeit) wird an
    // die @Async-Methode runPhases(...) delegiert - über self (siehe Feld oben), weil Spring AOP
    // Self-Invocation (this.runPhases(...) statt proxy.runPhases(...)) sonst stillschweigend
    // synchron ausführen würde und @Async wirkungslos bliebe.
    public void startDemoSimulation(WorkItem item) {
        if (releases.findByWorkItemId(item.getId()).isPresent()) {
            return; // idempotent: Demo für dieses Feature läuft bereits oder ist schon fertig
        }
        if (item.getStage() != Stage.APPROVED && item.getStage() != Stage.IMPLEMENTATION) {
            throw new DomainRuleViolation("Nur APPROVED oder IMPLEMENTATION Specs können simuliert werden");
        }
        var spec = specVersions.findTopByWorkItemIdOrderByVersionNoDesc(item.getId())
                .orElseThrow(() -> new DomainRuleViolation("Keine Spec-Version für dieses Feature gefunden"));
        var release = new Release(item, spec);
        release.setStatus(Release.Status.IN_DEMO);
        releases.save(release);

        stages.systemMove(item.getId(), Stage.IN_DEMO, null, "Demo simulation started");

        self.runPhases(release);
    }

    @Async
    public void runPhases(Release release) {
        simulatePhase(release, DemoPhase.Phase.DESIGN_REVIEW);
        simulatePhase(release, DemoPhase.Phase.BUILD);
        simulatePhase(release, DemoPhase.Phase.DEPLOY);

        release.setStatus(Release.Status.DEMO_DONE);
        releases.save(release);
        stages.systemMove(release.getWorkItem().getId(), Stage.DEMO_DONE, null, "Demo simulation complete");
    }

    private void simulatePhase(Release release, DemoPhase.Phase phase) {
        // DemoPhase(release, phase)-Konstruktor setzt startedAt bereits selbst (kein
        // setStartedAt(...) vorhanden, anders als im Brief angenommen).
        var demoPhase = new DemoPhase(release, phase);
        phases.save(demoPhase);

        if (scriptedMode()) {
            try {
                Thread.sleep(2000 + random.nextInt(3000));
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            demoPhase.setCompletedAt(LocalDateTime.now());
            demoPhase.setSimulatorNotes(phaseMessage(phase));
        } else {
            var request = new LlmRequest(
                    LlmPurpose.DEMO_SIMULATE,
                    "Du bist der Demo-Simulator von SpecLab. Antworte in einem kurzen Satz, als wäre diese Phase gerade erfolgreich abgeschlossen.",
                    "Simuliere die Phase " + phase + " für \"" + release.getWorkItem().getKey() + "\".",
                    release.getWorkItem().getId(), null, Duration.ofSeconds(30), Map.of());
            String response = llm.complete(request);
            demoPhase.setCompletedAt(LocalDateTime.now());
            demoPhase.setSimulatorNotes(response);
        }
        phases.save(demoPhase);
    }

    private boolean scriptedMode() {
        return "scripted".equals(aiProvider);
    }

    private String phaseMessage(DemoPhase.Phase phase) {
        return switch (phase) {
            case DESIGN_REVIEW -> "✓ Design-Review: Klasse Payment mit Retry-Logik genehmigt";
            case BUILD -> "✓ Build: Unit-Tests bestanden, Code-Coverage 87 %";
            case DEPLOY -> "✓ Deploy: MergeRequest !483 nach main, CI grün";
        };
    }

    public List<DemoPhase> getPhases(UUID releaseId) {
        return phases.findByReleaseId(releaseId);
    }
}
