package de.acme.speclab.feature.application;

import de.acme.speclab.feature.Triage;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.domain.StageTransition;
import de.acme.speclab.feature.domain.TriageItem;
import de.acme.speclab.feature.domain.WorkItem;
import de.acme.speclab.feature.infrastructure.StageTransitionRepository;
import de.acme.speclab.feature.infrastructure.TriageItemRepository;
import de.acme.speclab.feature.infrastructure.WorkItemRepository;
import de.acme.speclab.integration.TicketDraft;
import de.acme.speclab.integration.TicketSystem;
import de.acme.speclab.integration.TicketView;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Stage;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Posteingang: neue Tickets landen zuerst hier. Angenommen wird das Ticket ins Team-Board übernommen (Phase Entwurf),
 * abgelehnt oder als Duplikat markiert wird es archiviert. Jede Entscheidung steht in der Phasen-Historie.
 */
@Service
@Transactional
public class TriageService implements Triage {
    private final WorkItemRepository items;
    private final TriageItemRepository triage;
    private final StageTransitionRepository transitions;
    private final TicketSystem tickets;
    private final WorkItemService workItems;

    public TriageService(WorkItemRepository items, TriageItemRepository triage, StageTransitionRepository transitions,
                         TicketSystem tickets, WorkItemService workItems) {
        this.items = items;
        this.triage = triage;
        this.transitions = transitions;
        this.tickets = tickets;
        this.workItems = workItems;
    }

    /** Legt ein Ticket an und stellt es direkt in den Posteingang. */
    @Override
    public WorkItemView intake(String title, String type, String priority, String description, PersonaView who, UUID projectId) {
        TicketView ticket = tickets.create(new TicketDraft(title, type, priority, description));
        WorkItemView created = workItems.createFromTicket(ticket.key(), who, projectId);
        triage.save(new TriageItem(created.id()));
        return created;
    }

    @Override
    public void accept(String key, String personaId) {
        WorkItem item = entity(key);
        decide(item, "ACCEPTED", personaId, null, null);
        item.hint("Im Posteingang angenommen");
        items.save(item);
    }

    @Override
    public void decline(String key, String reason, String personaId) {
        WorkItem item = entity(key);
        decide(item, "DECLINED", personaId, reason, null);
        archive(item, personaId, "Abgelehnt: " + reason);
    }

    @Override
    public void duplicate(String key, String ofKey, String personaId) {
        if (key.equals(ofKey)) {
            throw new DomainRuleViolation("Ein Ticket kann nicht sein eigenes Duplikat sein.");
        }
        WorkItem target = items.findByKey(ofKey).orElseThrow(() -> new NotFoundException(ofKey + " gibt es nicht."));
        WorkItem item = entity(key);
        decide(item, "DUPLICATE", personaId, "Duplikat von " + target.getKey(), target.getKey());
        archive(item, personaId, "Duplikat von " + target.getKey());
    }

    private void decide(WorkItem item, String newState, String personaId, String reason, String duplicateOf) {
        TriageItem entry = triage.findById(item.getId())
                .orElseThrow(() -> new NotFoundException(item.getKey() + " ist nicht im Posteingang."));
        if (!"OPEN".equals(entry.getState())) {
            throw new DomainRuleViolation("Dieses Ticket ist nicht mehr im Posteingang.");
        }
        entry.decide(newState, personaId, reason, duplicateOf);
        triage.save(entry);
    }

    private void archive(WorkItem item, String personaId, String reason) {
        Stage from = item.getStage();
        item.moveTo(Stage.ARCHIVED);
        items.save(item);
        transitions.save(new StageTransition(item.getId(), personaId, from, Stage.ARCHIVED, reason));
    }

    private WorkItem entity(String key) {
        return items.findByKey(key).orElseThrow(() -> new NotFoundException(key + " gibt es nicht."));
    }
}
