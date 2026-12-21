package de.acme.speclab.access.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.application.StageService;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.shared.Stage;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

/**
 * Features eines Projekts (Liste) und Verschieben im Board. Liegt in der Access-Schicht,
 * weil beides die Projektmitgliedschaft der Person braucht.
 */
@RestController
@RequestMapping("/api/work-items")
class WorkItemListController {
    private final WorkItemAccessService access;
    private final StageService stages;
    private final CurrentPersona persona;

    WorkItemListController(WorkItemAccessService access, StageService stages, CurrentPersona persona) {
        this.access = access;
        this.stages = stages;
        this.persona = persona;
    }

    /** Ohne projectId: alle Features aus den Projekten, in denen die Person Mitglied ist. */
    @GetMapping
    List<WorkItemView> all(@RequestParam(required = false) UUID projectId) {
        return access.visibleItems(projectId);
    }

    @PatchMapping("/{key}/stage")
    WorkItemView move(@PathVariable String key, @Valid @RequestBody MoveRequest r) {
        WorkItemView item = access.read(key);
        boolean mayMove = access.mayMoveCards(item.projectId());
        return stages.move(key, r.stage(), persona.get(), mayMove, r.reason());
    }

    record MoveRequest(@NotNull(message = "Bitte eine Spalte wählen.") Stage stage,
                       @Size(max = 300, message = "Höchstens 300 Zeichen.") String reason) {}
}
