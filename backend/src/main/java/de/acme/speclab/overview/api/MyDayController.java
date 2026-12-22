package de.acme.speclab.overview.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.overview.application.MyDayService;
import de.acme.speclab.persona.CurrentPersona;
import java.util.List;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
class MyDayController {
    private final MyDayService myDay;
    private final CurrentPersona persona;
    private final WorkItemAccessService access;
    private final WorkItems items;

    MyDayController(MyDayService myDay, CurrentPersona persona, WorkItemAccessService access, WorkItems items) {
        this.myDay = myDay;
        this.persona = persona;
        this.access = access;
        this.items = items;
    }

    /** Mein Tag eines Projekts: Aufgaben nach den Projektrollen der Person in diesem Projekt. */
    @GetMapping("/api/my-day")
    Dtos.MyDayView myDay(@RequestParam(required = false) UUID projectId) {
        if (projectId == null) {
            return myDay.forPersona(persona.get(), access.visibleItems(null), java.util.Set.of(), List.of());
        }
        // Offene Posteingangs-Tickets nur für die Entscheidung (RE/PO); der Dienst filtert nach Rolle.
        java.util.Set<UUID> open = items.triageOpenIds();
        List<WorkItemView> triage = access.visibleIncludingTriage(projectId).stream()
                .filter(w -> open.contains(w.id())).toList();
        return myDay.forPersona(persona.get(), access.visibleItems(projectId), access.rolesIn(projectId), triage);
    }
}
