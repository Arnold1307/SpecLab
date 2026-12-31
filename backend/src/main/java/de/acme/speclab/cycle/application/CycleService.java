package de.acme.speclab.cycle.application;

import de.acme.speclab.cycle.domain.Cycle;
import de.acme.speclab.cycle.domain.CycleAssignment;
import de.acme.speclab.cycle.infrastructure.CycleAssignmentRepository;
import de.acme.speclab.cycle.infrastructure.CycleRepository;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.NotFoundException;
import de.acme.speclab.shared.Stage;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Zyklen (Sprints) je Projekt. Ein Zyklus ist geplant, aktiv oder abgeschlossen; höchstens einer ist aktiv.
 * Beim Abschließen wandern offene Tickets in den nächsten geplanten Zyklus, sonst zurück ins Backlog.
 */
@Service
@Transactional
public class CycleService {
    /** Phasen, in denen ein Ticket als erledigt zählt. */
    static final Set<Stage> DONE = Set.of(Stage.PRODUCTION, Stage.RELEASED, Stage.ARCHIVED);
    static final int MIN_DAYS = 7;
    static final int MAX_DAYS = 56;

    private final CycleRepository cycles;
    private final CycleAssignmentRepository assignments;
    private final de.acme.speclab.feature.WorkItems items;

    public CycleService(CycleRepository cycles, CycleAssignmentRepository assignments,
                        de.acme.speclab.feature.WorkItems items) {
        this.cycles = cycles;
        this.assignments = assignments;
        this.items = items;
    }

    public record Stats(int total, int done, int inProgress, int progress) {}
    public record ItemRow(String key, String title, String stage, String stageHint, UUID cycleId) {}
    public record CycleView(UUID id, String name, LocalDate startsOn, LocalDate endsOn, String state, Stats stats, List<ItemRow> items) {}
    public record CycleBoard(List<CycleView> cycles, List<ItemRow> backlog) {}
    public record CloseResult(int moved, int released, String nextCycle) {}

    @Transactional(readOnly = true)
    public CycleBoard board(UUID projectId, List<WorkItemView> visible) {
        List<Cycle> all = cycles.findByProjectIdOrderByStartsOnAsc(projectId);
        Map<UUID, UUID> cycleOf = new HashMap<>();
        for (CycleAssignment a : assignments.findByWorkItemIdIn(visible.stream().map(WorkItemView::id).toList())) {
            cycleOf.put(a.getWorkItemId(), a.getCycleId());
        }
        List<CycleView> views = new ArrayList<>();
        for (Cycle c : all) {
            List<ItemRow> rows = visible.stream().filter(w -> c.getId().equals(cycleOf.get(w.id()))).map(w -> row(w, c.getId())).toList();
            views.add(new CycleView(c.getId(), c.getName(), c.getStartsOn(), c.getEndsOn(), c.getState(), stats(rows), rows));
        }
        List<ItemRow> backlog = visible.stream()
                .filter(w -> !cycleOf.containsKey(w.id()) && !DONE.contains(w.stage()))
                .map(w -> row(w, null)).toList();
        return new CycleBoard(views, backlog);
    }

    public Cycle create(UUID projectId, String name, LocalDate startsOn, LocalDate endsOn) {
        if (name == null || name.isBlank()) throw new DomainRuleViolation("Bitte einen Namen angeben.");
        long days = ChronoUnit.DAYS.between(startsOn, endsOn);
        if (days < MIN_DAYS || days > MAX_DAYS) {
            throw new DomainRuleViolation("Ein Zyklus dauert zwischen einer und acht Wochen.");
        }
        for (Cycle other : cycles.findByProjectIdOrderByStartsOnAsc(projectId)) {
            if ("CLOSED".equals(other.getState())) continue;
            boolean overlaps = !startsOn.isAfter(other.getEndsOn()) && !endsOn.isBefore(other.getStartsOn());
            if (overlaps) throw new DomainRuleViolation("Der Zeitraum überschneidet sich mit „" + other.getName() + "“.");
        }
        return cycles.save(new Cycle(projectId, name.trim(), startsOn, endsOn));
    }

    public void start(UUID cycleId) {
        Cycle c = get(cycleId);
        if (!"PLANNED".equals(c.getState())) throw new DomainRuleViolation("Nur geplante Zyklen können gestartet werden.");
        if (cycles.findFirstByProjectIdAndState(c.getProjectId(), "ACTIVE").isPresent()) {
            throw new DomainRuleViolation("Schließe zuerst den laufenden Zyklus ab.");
        }
        c.start();
    }

    public CloseResult close(UUID cycleId) {
        Cycle c = get(cycleId);
        if (!"ACTIVE".equals(c.getState())) throw new DomainRuleViolation("Nur der laufende Zyklus kann abgeschlossen werden.");
        Cycle next = cycles.findByProjectIdOrderByStartsOnAsc(c.getProjectId()).stream()
                .filter(o -> "PLANNED".equals(o.getState()) && o.getStartsOn().isAfter(c.getStartsOn()))
                .findFirst().orElse(null);
        int moved = 0;
        int released = 0;
        for (CycleAssignment a : assignments.findByCycleId(c.getId())) {
            WorkItemView w = items.getById(a.getWorkItemId());
            if (DONE.contains(w.stage())) continue;
            if (next != null) {
                a.moveTo(next.getId());
                moved++;
            } else {
                assignments.delete(a);
                released++;
            }
        }
        c.close();
        return new CloseResult(moved, released, next == null ? null : next.getName());
    }

    /** Ordnet ein Ticket einem Zyklus zu, oder entfernt die Zuordnung mit cycleId = null (zurück ins Backlog). */
    public void assign(String key, UUID cycleId) {
        WorkItemView w = items.get(key);
        var existing = assignments.findById(w.id());
        if (cycleId == null) {
            existing.ifPresent(assignments::delete);
            return;
        }
        Cycle c = get(cycleId);
        if (!c.getProjectId().equals(w.projectId())) throw new DomainRuleViolation("Der Zyklus gehört zu einem anderen Projekt.");
        if ("CLOSED".equals(c.getState())) throw new DomainRuleViolation("Abgeschlossene Zyklen nehmen keine Tickets mehr auf.");
        if (existing.isPresent()) existing.get().moveTo(cycleId);
        else assignments.save(new CycleAssignment(w.id(), cycleId));
    }

    /** Projekt eines Zyklus, damit der Controller die Projektrolle prüfen kann. */
    @Transactional(readOnly = true)
    public UUID projectOf(UUID cycleId) {
        return get(cycleId).getProjectId();
    }

    private Cycle get(UUID id) {
        return cycles.findById(id).orElseThrow(() -> new NotFoundException("Zyklus nicht gefunden."));
    }

    private static ItemRow row(WorkItemView w, UUID cycleId) {
        return new ItemRow(w.key(), w.title(), w.stage().name(), w.stageHint(), cycleId);
    }

    /** Fortschritt wie bei Linear: erledigt zählt 100 %, begonnen 25 %. */
    static Stats stats(List<ItemRow> rows) {
        int total = rows.size();
        int done = (int) rows.stream().filter(r -> DONE.contains(Stage.valueOf(r.stage()))).count();
        int inProgress = (int) rows.stream().filter(r -> {
            Stage s = Stage.valueOf(r.stage());
            return s.isDelivery() && !DONE.contains(s);
        }).count();
        int progress = total == 0 ? 0 : (int) Math.round((done + 0.25 * inProgress) * 100.0 / total);
        return new Stats(total, done, inProgress, progress);
    }
}
