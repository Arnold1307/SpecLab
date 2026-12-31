package de.acme.speclab.feature.application;

import de.acme.speclab.feature.*;
import de.acme.speclab.feature.domain.StageTransition;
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
import de.acme.speclab.shared.events.WorkItemCreated;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class WorkItemService implements WorkItems {
    private final WorkItemRepository repo;
    private final StageTransitionRepository transitions;
    private final TicketSystem tickets;
    private final ApplicationEventPublisher events;
    private final TriageItemRepository triage;

    public WorkItemService(WorkItemRepository repo, StageTransitionRepository transitions, TicketSystem tickets,
                           ApplicationEventPublisher events, TriageItemRepository triage) {
        this.repo = repo; this.transitions = transitions; this.tickets = tickets; this.events = events; this.triage = triage;
    }

    @Override @Transactional(readOnly = true)
    public Set<UUID> triageOpenIds() {
        return triage.findByState("OPEN").stream().map(de.acme.speclab.feature.domain.TriageItem::getWorkItemId)
                .collect(java.util.stream.Collectors.toSet());
    }

    public WorkItemView createFromTicket(String ticketKey, PersonaView who) {
        return createFromTicket(ticketKey, who, WorkItemView.DEFAULT_PROJECT_ID);
    }

    public WorkItemView createFromTicket(String ticketKey, PersonaView who, UUID projectId) {
        if (repo.existsByKey(ticketKey)) throw new DomainRuleViolation("Zu " + ticketKey + " gibt es schon ein Feature.");
        TicketView t = tickets.get(ticketKey).orElseThrow(() -> new NotFoundException(ticketKey + " gibt es nicht."));
        String category = "Bug".equals(t.type()) ? "BUGFIX" : "FEATURE";
        WorkItem w = repo.save(WorkItem.fromTicket(t.key(), t.title(), t.description(), category,
                t.priority(), changeName(t.title()), who.id(), projectId != null ? projectId : WorkItemView.DEFAULT_PROJECT_ID));
        transitions.save(new StageTransition(w.getId(), who.id(), null, w.getStage(), "Aus " + t.key() + " angelegt"));
        tickets.link(t.key());
        if (events != null) {
            events.publishEvent(new WorkItemCreated(w.getId(), w.getKey(), w.getCategory(), who.id()));
        }
        return w.view();
    }

    @Override
    public WorkItemView create(String title, String type, String priority, String description, PersonaView who, UUID projectId) {
        TicketView t = tickets.create(new TicketDraft(title, type, priority, description));
        return createFromTicket(t.key(), who, projectId);
    }

    @Override
    public WorkItemView createFromIdea(String ideaRef, String title, String description, String createdBy, UUID projectId) {
        if (ideaRef == null || !ideaRef.matches("IDEA-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
                || title == null || title.isBlank() || createdBy == null || createdBy.isBlank() || projectId == null) {
            throw new DomainRuleViolation("Die importierte Idee enthält ungültige Work-Item-Daten.");
        }
        String normalizedRef = ideaRef.substring("IDEA-".length()).replace("-", "").toUpperCase(java.util.Locale.ROOT);
        String key = "LD-" + normalizedRef.substring(0, 24);
        if (repo.existsByKey(key)) {
            throw new DomainRuleViolation("Zu " + ideaRef + " gibt es schon ein Feature.");
        }
        WorkItem w = repo.save(WorkItem.fromAcceptedIdea(key, title, description, changeName(title), createdBy, projectId));
        transitions.save(new StageTransition(w.getId(), createdBy, null, w.getStage(), "Aus Lodestar importiert: " + ideaRef));
        if (events != null) {
            events.publishEvent(new WorkItemCreated(w.getId(), w.getKey(), w.getCategory(), createdBy));
        }
        return w.view();
    }

    /** "Payment-Retry bei fehlgeschlagenen Transaktionen" → "payment-retry-bei-fehlgeschlagenen" */
    static String changeName(String title) {
        String ascii = Normalizer.normalize(title.toLowerCase()
                        .replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss"), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
        return Arrays.stream(ascii.split("[^a-z0-9]+")).filter(s -> !s.isBlank()).limit(4)
                .collect(Collectors.joining("-"));
    }

    @Override @Transactional(readOnly = true)
    public WorkItemView get(String key) { return entity(key).view(); }

    @Override @Transactional(readOnly = true)
    public boolean exists(String key) { return repo.existsByKey(key); }

    @Override @Transactional(readOnly = true)
    public WorkItemView getById(UUID id) {
        return repo.findById(id).orElseThrow(() -> new NotFoundException("Unbekanntes Feature.")).view();
    }

    @Override @Transactional(readOnly = true)
    public List<WorkItemView> all() {
        return repo.findAll().stream().map(WorkItem::view)
                .sorted(Comparator.comparing(WorkItemView::updatedAt).reversed()).toList();
    }

    @Override @Transactional(readOnly = true)
    public List<WorkItemView> findByProjectId(UUID projectId) {
        if (projectId == null) {
            return List.of();
        }
        return repo.findByProjectId(projectId).stream().map(WorkItem::view)
                .sorted(Comparator.comparing(WorkItemView::updatedAt).reversed()).toList();
    }

    @Override @Transactional(readOnly = true)
    public List<TransitionView> transitions(UUID workItemId) {
        return transitions.findByWorkItemIdOrderByAtAsc(workItemId).stream().map(StageTransition::view).toList();
    }

    @Override
    public void updateStageHint(UUID workItemId, String hint) {
        repo.findById(workItemId).ifPresent(w -> {
            w.hint(hint);
            repo.save(w);
        });
    }

    WorkItem entity(String key) {
        return repo.findByKey(key).orElseThrow(() -> new NotFoundException(key + " gibt es nicht."));
    }
}
