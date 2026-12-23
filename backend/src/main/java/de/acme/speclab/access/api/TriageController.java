package de.acme.speclab.access.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.feature.Triage;
import de.acme.speclab.persona.CurrentPersona;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/triage")
class TriageController {
    /** Wer neue Tickets in den Posteingang legen darf: alle Projektrollen außer VIEWER. */
    private static final String[] INTAKE_ROLES = {"RE", "PO", "BA", "DEV", "QA", "REVIEWER", "PROJECT_ADMIN"};
    /** Wer über den Posteingang entscheidet. */
    private static final String[] TRIAGE_ROLES = {"RE", "PO"};

    private final Triage triage;
    private final WorkItems items;
    private final WorkItemAccessService access;
    private final CurrentPersona persona;

    TriageController(Triage triage, WorkItems items, WorkItemAccessService access, CurrentPersona persona) {
        this.triage = triage;
        this.items = items;
        this.access = access;
        this.persona = persona;
    }

    record IntakeRequest(
            @NotBlank(message = "Bitte einen Titel angeben.") @Size(max = 200, message = "Höchstens 200 Zeichen.") String title,
            @NotBlank @Pattern(regexp = "Story|Task|Bug|Epic", message = "Unbekannter Typ.") String type,
            @NotBlank @Pattern(regexp = "HIGH|MEDIUM|LOW", message = "Unbekannte Priorität.") String priority,
            @Size(max = 4000, message = "Höchstens 4000 Zeichen.") String description,
            UUID projectId) {}
    record ReasonRequest(@NotBlank(message = "Bitte einen Grund angeben.") @Size(max = 300, message = "Höchstens 300 Zeichen.") String reason) {}
    record DuplicateRequest(@NotBlank(message = "Bitte das Original-Ticket angeben.") String ofKey) {}
    record TriageCard(String key, String title, String description, String category, String priority,
                      UUID projectId, String createdBy, Instant createdAt) {}

    /** Offene Einträge im Posteingang, nur aus Projekten, in denen die Person Mitglied ist. */
    @GetMapping
    List<TriageCard> open(@RequestParam(required = false) UUID projectId) {
        Set<UUID> open = items.triageOpenIds();
        return access.visibleIncludingTriage(projectId).stream()
                .filter(w -> open.contains(w.id()))
                .sorted(java.util.Comparator.comparing(WorkItemView::createdAt).reversed())
                .map(TriageController::card)
                .toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    TriageCard intake(@Valid @RequestBody IntakeRequest r) {
        UUID projectId = r.projectId() != null ? r.projectId() : WorkItemView.DEFAULT_PROJECT_ID;
        access.requireProject(projectId, INTAKE_ROLES);
        WorkItemView created = triage.intake(r.title().trim(), r.type(), r.priority(),
                r.description() == null ? "" : r.description().trim(), persona.get(), projectId);
        return card(created);
    }

    @PostMapping("/{key}/accept")
    void accept(@PathVariable String key) {
        access.require(key, TRIAGE_ROLES);
        triage.accept(key, persona.get().id());
    }

    @PostMapping("/{key}/decline")
    void decline(@PathVariable String key, @Valid @RequestBody ReasonRequest r) {
        access.require(key, TRIAGE_ROLES);
        triage.decline(key, r.reason().trim(), persona.get().id());
    }

    @PostMapping("/{key}/duplicate")
    void duplicate(@PathVariable String key, @Valid @RequestBody DuplicateRequest r) {
        access.require(key, TRIAGE_ROLES);
        triage.duplicate(key, r.ofKey().trim(), persona.get().id());
    }

    private static TriageCard card(WorkItemView w) {
        return new TriageCard(w.key(), w.title(), w.description(), w.category(), w.priority(), w.projectId(), w.createdBy(), w.createdAt());
    }
}
