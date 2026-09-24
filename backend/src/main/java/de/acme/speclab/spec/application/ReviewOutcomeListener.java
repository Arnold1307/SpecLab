package de.acme.speclab.spec.application;

import de.acme.speclab.shared.events.ChangesRequested;
import de.acme.speclab.shared.events.SpecApproved;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class ReviewOutcomeListener {
    private final SpecService specs;
    ReviewOutcomeListener(SpecService specs) { this.specs = specs; }

    @EventListener void on(SpecApproved e) { specs.markApproved(e.specVersionId()); }
    @EventListener void on(ChangesRequested e) { specs.reviseAfterChanges(e.specVersionId()); }
}
