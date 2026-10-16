package de.acme.speclab.spec.application;

import de.acme.speclab.shared.events.DecisionsChanged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class DecisionsChangedListener {
    private final SpecService specs;
    DecisionsChangedListener(SpecService specs) { this.specs = specs; }

    @EventListener void on(DecisionsChanged e) { specs.markOutdated(e.workItemId()); }
}
