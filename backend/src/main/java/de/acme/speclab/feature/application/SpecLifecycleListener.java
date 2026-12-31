package de.acme.speclab.feature.application;

import de.acme.speclab.shared.Stage;
import de.acme.speclab.shared.events.ChangesRequested;
import de.acme.speclab.shared.events.SpecApproved;
import de.acme.speclab.shared.events.SpecHandoffAccepted;
import de.acme.speclab.shared.events.SpecSubmitted;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class SpecLifecycleListener {
    private final StageService stages;
    SpecLifecycleListener(StageService stages) { this.stages = stages; }

    @EventListener void on(SpecSubmitted e) { stages.systemMove(e.workItemId(), Stage.APPROVAL, null, "Spec eingereicht"); }
    // Q-3: Gate 1 setzt APPROVED. IMPLEMENTATION folgt erst mit der Empfangsbestätigung (SpecHandoffAccepted).
    @EventListener void on(SpecApproved e) {
        if (stages.currentStage(e.workItemId()) == Stage.APPROVAL) {
            stages.systemMove(e.workItemId(), Stage.APPROVED, null, "Gate 1: Reviewer und PO haben freigegeben");
        }
    }
    @EventListener void on(SpecHandoffAccepted e) {
        if (stages.currentStage(e.workItemId()) == Stage.APPROVED) {
            stages.systemMove(e.workItemId(), Stage.IMPLEMENTATION, null,
                    "Empfangsbestätigung accepted" + (e.specRef() == null ? "" : " (" + e.specRef() + ")"));
        }
    }
    @EventListener void on(ChangesRequested e) {
        if (stages.currentStage(e.workItemId()) == Stage.APPROVAL) {
            stages.systemMove(e.workItemId(), Stage.DRAFT, e.personaId(), "Änderungen angefordert: " + e.comment());
        }
    }
}
