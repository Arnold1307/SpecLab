package de.acme.speclab.subissue.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.subissue.domain.SubIssue;
import de.acme.speclab.subissue.infrastructure.SubIssueRepository;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Teilaufgaben: ein Ticket gehört zu höchstens einem Eltern-Ticket im selben Projekt, und eine Kette
 * darf nicht im Kreis laufen. Der Fortschritt zählt die Teilaufgaben, die die Phase „erledigt“ erreicht haben.
 */
@Service
@Transactional
public class SubIssueService {
    static final Set<Stage> DONE = Set.of(Stage.PRODUCTION, Stage.RELEASED, Stage.ARCHIVED);

    public record Item(String key, String title, String stage, String stageHint) {}
    public record View(Item parent, List<Item> children, int total, int done) {}

    private final SubIssueRepository links;
    private final WorkItems items;

    public SubIssueService(SubIssueRepository links, WorkItems items) {
        this.links = links;
        this.items = items;
    }

    @Transactional(readOnly = true)
    public View view(WorkItemView item) {
        Optional<SubIssue> parentLink = links.findById(item.id());
        Item parent = parentLink.map(l -> item(items.getById(l.getParentId()))).orElse(null);
        List<Item> children = links.findByParentId(item.id()).stream()
                .map(l -> item(items.getById(l.getWorkItemId()))).toList();
        int done = (int) children.stream().filter(c -> DONE.contains(Stage.valueOf(c.stage()))).count();
        return new View(parent, children, children.size(), done);
    }

    /** Legt ein neues Ticket als Teilaufgabe unter parent an. Es liegt im Projekt des Elternteils. */
    public Item createChild(WorkItemView parent, String title, String type, String priority, String description, PersonaView who) {
        WorkItemView child = items.create(title, type, priority, description, who, parent.projectId());
        links.save(new SubIssue(child.id(), parent.id()));
        return item(child);
    }

    /** Hängt ein Ticket unter parent, oder löst die Zuordnung mit parent = null. */
    public void attach(WorkItemView child, WorkItemView parent) {
        if (parent == null) {
            links.findById(child.id()).ifPresent(links::delete);
            return;
        }
        if (child.id().equals(parent.id())) throw new DomainRuleViolation("Ein Ticket kann nicht sein eigenes Elternteil sein.");
        if (!child.projectId().equals(parent.projectId())) {
            throw new DomainRuleViolation("Teilaufgaben müssen im selben Projekt liegen.");
        }
        // Kreis verhindern: läuft die Kette vom Elternteil aufwärts durch das Ticket, wäre es sein eigener Vorfahr.
        UUID cursor = parent.id();
        while (cursor != null) {
            if (cursor.equals(child.id())) throw new DomainRuleViolation("Das würde einen Kreis aus Teilaufgaben bilden.");
            cursor = links.findById(cursor).map(SubIssue::getParentId).orElse(null);
        }
        links.findById(child.id()).ifPresentOrElse(
                l -> l.reparent(parent.id()),
                () -> links.save(new SubIssue(child.id(), parent.id())));
    }

    private static Item item(WorkItemView w) {
        return new Item(w.key(), w.title(), w.stage().name(), w.stageHint());
    }
}
