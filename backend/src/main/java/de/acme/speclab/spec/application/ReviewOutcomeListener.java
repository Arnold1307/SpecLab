package de.acme.speclab.spec.application;

import de.acme.speclab.integration.CodeRepository;
import de.acme.speclab.shared.events.ChangesRequested;
import de.acme.speclab.shared.events.SpecApproved;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class ReviewOutcomeListener {
    private final SpecService specs;
    private final CodeRepository repository;
    ReviewOutcomeListener(SpecService specs, CodeRepository repository) { this.specs = specs; this.repository = repository; }

    @EventListener
    void on(SpecApproved e) {
        if (e.specVersionId() == null) return;
        specs.markApproved(e.specVersionId());
        String mr = specs.mergeRequestOf(e.specVersionId());
        if (mr != null && mr.startsWith("!")) repository.merge(Integer.parseInt(mr.substring(1)));
    }

    @EventListener
    void on(ChangesRequested e) {
        if (e.specVersionId() == null) return;
        try {
            specs.reviseAfterChanges(e.specVersionId());
        } catch (de.acme.speclab.shared.NotFoundException ignored) {
            // Spec version may have been deleted or never existed in event sourcing scenarios
        }
    }
}
