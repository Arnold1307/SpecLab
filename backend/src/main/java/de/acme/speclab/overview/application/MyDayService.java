package de.acme.speclab.overview.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.overview.api.Dtos.*;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.review.Reviews;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.SpecSummary;
import de.acme.speclab.spec.Specs;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

@Service
public class MyDayService {
    private final WorkItems items;
    private final Specs specs;
    private final Reviews reviews;
    private final BoardService board;

    public MyDayService(WorkItems items, Specs specs, Reviews reviews, BoardService board) {
        this.items = items;
        this.specs = specs;
        this.reviews = reviews;
        this.board = board;
    }

    /** all: Features des Projekts; roles: Rollen der Person in genau diesem Projekt. */
    public MyDayView forPersona(PersonaView p, List<WorkItemView> all, java.util.Set<Role> roles, List<WorkItemView> triage) {
        List<MyTask> tasks = new ArrayList<>();
        if (roles.contains(Role.RE) || roles.contains(Role.PO)) {
            for (WorkItemView w : triage) {
                tasks.add(new MyTask("TRIAGE", w.key(), w.title(), "Im Posteingang · annehmen, ablehnen oder zusammenführen", "/posteingang"));
            }
        }
        for (WorkItemView w : all) {
            switch (w.stage()) {
                case DRAFT -> {
                    if (roles.contains(Role.RE)) {
                        tasks.add(new MyTask("CONTINUE_WORKSHOP", w.key(), w.title(), "Werkstatt fortsetzen · " + w.stageHint(), "/items/" + w.key() + "/werkstatt"));
                    }
                }
                case APPROVAL -> {
                    if (roles.contains(Role.RE) || roles.contains(Role.DEV)) {
                        boolean voted = specs.latestFor(w.id()).map(SpecSummary::id)
                                .map(id -> reviews.approvalsFor(id).stream().anyMatch(a -> a.personaId().equals(p.id()))).orElse(true);
                        if (!voted) {
                            tasks.add(new MyTask("APPROVE", w.key(), w.title(), "Wartet auf deine Freigabe", "/items/" + w.key() + "/freigabe"));
                        }
                    } else if (roles.contains(Role.PO)) {
                        tasks.add(new MyTask("WATCH", w.key(), w.title(), "In der Freigabe", "/items/" + w.key()));
                    }
                }
                case IMPLEMENTATION -> {
                    if (roles.contains(Role.DEV)) {
                        tasks.add(new MyTask("IMPLEMENT", w.key(), w.title(), "In Umsetzung · " + w.stageHint(), "/items/" + w.key()));
                    }
                }
                case STAGING -> {
                    if (roles.contains(Role.QA) || roles.contains(Role.RE)) {
                        tasks.add(new MyTask("ACCEPT", w.key(), w.title(), "Abnahme auf Staging (ab Stufe 2)", "/items/" + w.key()));
                    }
                }
                default -> { }
            }
        }
        tasks.sort((a, b) -> Integer.compare(order(a.kind()), order(b.kind())));
        Instant weekAgo = Instant.now().minus(Duration.ofDays(7));
        Stats stats = new Stats(
                (int) all.stream().filter(w -> w.stage() == Stage.IMPLEMENTATION || w.stage() == Stage.DEV_TEST).count(),
                (int) all.stream().filter(w -> w.stage() == Stage.APPROVAL).count(),
                (int) all.stream().filter(w -> w.stage() == Stage.STAGING).count(),
                (int) all.stream().filter(w -> w.stage() == Stage.PRODUCTION && w.updatedAt().isAfter(weekAgo)).count());
        List<CardView> recent = all.stream().limit(3).map(board::card).toList();
        return new MyDayView(p, tasks, stats, recent);
    }

    private static int order(String kind) {
        return List.of("TRIAGE", "APPROVE", "CONTINUE_WORKSHOP", "ACCEPT", "IMPLEMENT", "WATCH").indexOf(kind);
    }
}
