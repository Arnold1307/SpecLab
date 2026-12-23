package de.acme.speclab.overview.application;

import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.overview.api.Dtos.*;
import de.acme.speclab.persona.PersonaView;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.review.ApprovalView;
import de.acme.speclab.review.Reviews;
import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.Specs;
import org.springframework.stereotype.Service;
import java.time.Instant;
import java.util.*;

@Service
public class BoardService {
    static final Map<Stage, String> LABELS = Map.ofEntries(
            Map.entry(Stage.DRAFT, "Entwurf"), Map.entry(Stage.APPROVAL, "Freigabe"), Map.entry(Stage.APPROVED, "Freigegeben"),
            Map.entry(Stage.IMPLEMENTATION, "Umsetzung"), Map.entry(Stage.DEV_TEST, "Dev-Test"), Map.entry(Stage.STAGING, "Dev-Staging"),
            Map.entry(Stage.IN_DEMO, "Demo läuft"), Map.entry(Stage.DEMO_DONE, "Demo abgeschlossen"),
            Map.entry(Stage.IN_ACCEPTANCE, "In Abnahme"), Map.entry(Stage.ACCEPTED, "Abgenommen"),
            Map.entry(Stage.PRODUCTION, "Production"), Map.entry(Stage.RELEASED, "Veröffentlicht"), Map.entry(Stage.ARCHIVED, "Archiviert"));

    // Das Board zeigt weiterhin nur die sechs Stufe-1-Spalten. Die mit Stufe 2 hinzugekommenen
    // Stage-Werte (Gate 2, Demo, Release, Archiv) bekommen ihre eigene Ansicht in späteren Tasks.
    static final Stage[] BOARD_STAGES = { Stage.DRAFT, Stage.APPROVAL, Stage.IMPLEMENTATION,
            Stage.DEV_TEST, Stage.STAGING, Stage.PRODUCTION };

    private final WorkItems items;
    private final Specs specs;
    private final Reviews reviews;
    private final Personas personas;
    private final Responsibility responsibility;

    public BoardService(WorkItems items, Specs specs, Reviews reviews, Personas personas, Responsibility responsibility) {
        this.items = items;
        this.specs = specs;
        this.reviews = reviews;
        this.personas = personas;
        this.responsibility = responsibility;
    }

    public BoardView board(String filter, List<WorkItemView> all) {
        return board(filter, all, LABELS);
    }

    /** Board mit den Spaltennamen des Projekts. */
    public BoardView board(String filter, List<WorkItemView> all, Map<Stage, String> labels) {
        List<WorkItemView> shown = all.stream().filter(w -> switch (filter == null ? "ALL" : filter) {
            case "FEATURES" -> w.type().equals("FEATURE");
            case "INCIDENTS" -> w.type().equals("INCIDENT");
            default -> true;
        }).toList();
        List<ColumnView> columns = Arrays.stream(BOARD_STAGES).map(s -> new ColumnView(s.name(), labels.getOrDefault(s, LABELS.get(s)), s.jiraStatus(),
                shown.stream().filter(w -> w.stage() == s).sorted(Comparator.comparing(WorkItemView::key)).map(this::card).toList())).toList();
        int incidents = (int) all.stream().filter(w -> w.type().equals("INCIDENT")).count();
        return new BoardView(columns, new Counts(all.size(), all.size() - incidents, incidents), Instant.now().minusSeconds(120));
    }

    public CardView card(WorkItemView w) {
        List<ApprovalView> approvals = w.stage() == Stage.APPROVAL
                ? specs.latestFor(w.id()).map(s -> reviews.approvalsFor(s.id())).orElse(List.of()) : List.of();
        List<PersonaView> people = responsibility.responsible(w.stage(), approvals).stream()
                .flatMap(r -> personas.all().stream().filter(p -> p.role() == r).limit(1)).toList();
        return new CardView(w.key(), w.title(), w.type(), w.category(), w.priority(), w.stageHint(), people);
    }
}
