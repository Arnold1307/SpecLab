package de.acme.speclab.feature.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.domain.StageTransition;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.StageTransitionRepository;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.shared.events.StageChanged;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

// Task 2 (approval-Modul): systemMove(...) ist der einzige Weg, einen system-getriebenen
// Stage-Wechsel auszulösen (StageTransition-Historie + StageChanged-Event inklusive). Der
// WorkItems-Port (feature-Modul-Root) deckt das nicht ab (nur get/all/transitions/
// updateStageHint). Statt das ganze feature.application-Package zu öffnen, wird hier gezielt nur
// diese eine Klasse per typbezogenem @NamedInterface freigegeben (Spring Modulith 2.1+).
@NamedInterface
@Service
@Transactional
public class StageService {
    private final WorkItemRepository repo;
    private final StageTransitionRepository transitions;
    private final StageRules rules;
    private final ApplicationEventPublisher events;

    public StageService(WorkItemRepository repo, StageTransitionRepository transitions,
                        StageRules rules, ApplicationEventPublisher events) {
        this.repo = repo; this.transitions = transitions; this.rules = rules; this.events = events;
    }

    public WorkItemView move(String key, Stage to, PersonaView who, boolean mayMove, String reason) {
        WorkItem w = repo.findByKey(key).orElseThrow(() -> new NotFoundException(key + " gibt es nicht."));
        rules.checkManualMove(w.getStage(), to, mayMove, reason);
        return apply(w, to, who.id(), reason);
    }

    public WorkItemView systemMove(UUID id, Stage to, String personaId, String reason) {
        WorkItem w = repo.findById(id).orElseThrow(() -> new NotFoundException("Unbekanntes Feature."));
        if (w.getStage() == to) return w.view();
        return apply(w, to, personaId, reason);
    }

    // Task 3 (acceptance-Modul): AcceptanceService.accept(...) muss vor dem Erfassen einer
    // Abnahme prüfen, ob das zugehörige WorkItem gerade in Stage.IN_ACCEPTANCE ist (Brief:
    // "spec.getWorkItem().getStage() != Stage.IN_ACCEPTANCE"). SpecVersion kennt aber nur
    // getWorkItemId(): UUID, keine getWorkItem()-Assoziation, und WorkItemRepository ist
    // feature-intern. Statt die ganze feature.infrastructure zu öffnen, ergänzt dieser
    // Lesezugriff die bereits als @NamedInterface freigegebene StageService gezielt um genau
    // diese eine Abfrage.
    @Transactional(readOnly = true)
    public Stage currentStage(UUID workItemId) {
        return repo.findById(workItemId).orElseThrow(() -> new NotFoundException("Unbekanntes Feature.")).getStage();
    }

    private WorkItemView apply(WorkItem w, Stage to, String personaId, String reason) {
        Stage from = w.getStage();
        w.moveTo(to);
        transitions.save(new StageTransition(w.getId(), personaId, from, to, reason));
        events.publishEvent(new StageChanged(w.getId(), w.getKey(), from, to, personaId));
        return w.view();
    }
}
