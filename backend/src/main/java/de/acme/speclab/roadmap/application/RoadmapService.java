package de.acme.speclab.roadmap.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.roadmap.domain.Milestone;
import de.acme.speclab.roadmap.domain.MilestoneItem;
import de.acme.speclab.roadmap.infrastructure.MilestoneItemRepository;
import de.acme.speclab.roadmap.infrastructure.MilestoneRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Stage;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Roadmap je Projekt: Meilensteine mit Zieltermin und den Tickets, die dorthin führen. */
@Service
@Transactional
public class RoadmapService {
    static final Set<Stage> DONE = Set.of(Stage.PRODUCTION, Stage.RELEASED, Stage.ARCHIVED);

    public record Item(String key, String title, String stage, String stageHint) {}
    public record Progress(int total, int done, int percent) {}
    public record MilestoneView(UUID id, String name, String description, LocalDate targetOn, Progress progress, List<Item> items) {}

    private final MilestoneRepository milestones;
    private final MilestoneItemRepository links;
    private final de.acme.speclab.feature.WorkItems items;

    public RoadmapService(MilestoneRepository milestones, MilestoneItemRepository links, de.acme.speclab.feature.WorkItems items) {
        this.milestones = milestones;
        this.links = links;
        this.items = items;
    }

    @Transactional(readOnly = true)
    public List<MilestoneView> roadmap(UUID projectId, List<WorkItemView> visible) {
        Map<UUID, UUID> milestoneOf = new HashMap<>();
        for (MilestoneItem l : links.findByWorkItemIdIn(visible.stream().map(WorkItemView::id).toList())) {
            milestoneOf.put(l.getWorkItemId(), l.getMilestoneId());
        }
        List<MilestoneView> result = new ArrayList<>();
        for (Milestone m : milestones.findByProjectIdOrderByTargetOnAsc(projectId)) {
            List<Item> rows = visible.stream()
                    .filter(w -> m.getId().equals(milestoneOf.get(w.id())))
                    .map(w -> new Item(w.key(), w.title(), w.stage().name(), w.stageHint()))
                    .toList();
            result.add(new MilestoneView(m.getId(), m.getName(), m.getDescription(), m.getTargetOn(), progress(rows), rows));
        }
        return result;
    }

    public Milestone create(UUID projectId, String name, String description, LocalDate targetOn) {
        validate(name, targetOn);
        return milestones.save(new Milestone(projectId, name.trim(), clean(description), targetOn));
    }

    public void change(UUID id, String name, String description, LocalDate targetOn) {
        validate(name, targetOn);
        get(id).change(name.trim(), clean(description), targetOn);
    }

    /** Ordnet ein Ticket einem Meilenstein zu, oder entfernt die Zuordnung mit milestoneId = null. */
    public void assign(String key, UUID milestoneId) {
        WorkItemView w = items.get(key);
        var existing = links.findById(w.id());
        if (milestoneId == null) {
            existing.ifPresent(links::delete);
            return;
        }
        Milestone m = get(milestoneId);
        if (!m.getProjectId().equals(w.projectId())) {
            throw new DomainRuleViolation("Der Meilenstein gehört zu einem anderen Projekt.");
        }
        if (existing.isPresent()) existing.get().moveTo(milestoneId);
        else links.save(new MilestoneItem(w.id(), milestoneId));
    }

    @Transactional(readOnly = true)
    public UUID projectOf(UUID milestoneId) {
        return get(milestoneId).getProjectId();
    }

    /** Fortschritt in Prozent: erledigte Tickets zählen voll, begonnene nicht (anders als bei Zyklen). */
    static Progress progress(List<Item> rows) {
        int total = rows.size();
        int done = (int) rows.stream().filter(r -> DONE.contains(Stage.valueOf(r.stage()))).count();
        int percent = total == 0 ? 0 : (int) Math.round(done * 100.0 / total);
        return new Progress(total, done, percent);
    }

    private Milestone get(UUID id) {
        return milestones.findById(id).orElseThrow(() -> new NotFoundException("Meilenstein nicht gefunden."));
    }

    private static void validate(String name, LocalDate targetOn) {
        if (name == null || name.isBlank()) throw new DomainRuleViolation("Bitte einen Namen angeben.");
        if (targetOn == null) throw new DomainRuleViolation("Bitte einen Zieltermin angeben.");
    }

    private static String clean(String description) {
        return description == null || description.isBlank() ? null : description.trim();
    }
}
