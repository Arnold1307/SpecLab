package de.acme.speclab.knowledge.application;

import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.shared.events.KbProposalsSuggested;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Übernimmt Wissensvorschläge aus der Werkstatt. Doppelte Zustellungen erzeugen keinen zweiten Eintrag. */
@Component
class KbProposalListener {
    private final KnowledgeService knowledge;

    KbProposalListener(KnowledgeService knowledge) {
        this.knowledge = knowledge;
    }

    @EventListener
    void on(KbProposalsSuggested e) {
        for (KbProposalsSuggested.Proposal p : e.proposals()) {
            knowledge.proposeOnce(e.projectId(), p.title(), KnowledgeKind.valueOf(p.kind()), p.text(),
                    e.personaId(), e.workItemId());
        }
    }
}
