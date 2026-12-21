package de.acme.speclab.overview.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.overview.application.MyDayService;
import de.acme.speclab.persona.CurrentPersona;
import java.util.UUID;
import org.springframework.web.bind.annotation.*;

@RestController
class MyDayController {
    private final MyDayService myDay;
    private final CurrentPersona persona;
    private final WorkItemAccessService access;

    MyDayController(MyDayService myDay, CurrentPersona persona, WorkItemAccessService access) {
        this.myDay = myDay;
        this.persona = persona;
        this.access = access;
    }

    /** Mein Tag eines Projekts: Aufgaben nach den Projektrollen der Person in diesem Projekt. */
    @GetMapping("/api/my-day")
    Dtos.MyDayView myDay(@RequestParam(required = false) UUID projectId) {
        return myDay.forPersona(persona.get(), access.visibleItems(projectId),
                projectId == null ? java.util.Set.of() : access.rolesIn(projectId));
    }
}
