package de.acme.speclab.feature.application;

import de.acme.speclab.shared.Stage;
import de.acme.speclab.shared.events.ChangesRequested;
import de.acme.speclab.shared.events.SpecApproved;
import de.acme.speclab.shared.events.SpecSubmitted;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class SpecLifecycleListener {
    private final StageService stages;
    SpecLifecycleListener(StageService stages) { this.stages = stages; }

    @EventListener void on(SpecSubmitted e) { stages.systemMove(e.workItemId(), Stage.APPROVAL, null, "Spec eingereicht"); }
    @EventListener void on(SpecApproved e) {
        if (stages.currentStage(e.workItemId()) == Stage.APPROVAL) {
            stages.systemMove(e.workItemId(), Stage.IMPLEMENTATION, null, "Von RE und Dev freigegeben");
        }
    }
    @EventListener void on(ChangesRequested e) {
        if (stages.currentStage(e.workItemId()) == Stage.APPROVAL) {
            stages.systemMove(e.workItemId(), Stage.DRAFT, e.personaId(), "Änderungen angefordert: " + e.comment());
        }
    }
}
