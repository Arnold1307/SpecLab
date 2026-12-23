package de.acme.speclab.overview.api;

import de.acme.speclab.access.WorkItemAccessService;
import de.acme.speclab.overview.application.InboxService;
import de.acme.speclab.persona.CurrentPersona;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/inbox")
class InboxController {
    private final InboxService inbox;
    private final CurrentPersona persona;
    private final WorkItemAccessService access;

    InboxController(InboxService inbox, CurrentPersona persona, WorkItemAccessService access) {
        this.inbox = inbox;
        this.persona = persona;
        this.access = access;
    }

    // Rollen gelten pro Projekt: nur Items aus Projekten, in denen die Person Mitglied ist, und mit deren Rollen.
    @GetMapping
    List<InboxService.InboxItem> getInbox() {
        return inbox.getInboxFor(persona.get(), access.visibleItems(null), access::rolesIn);
    }
}
