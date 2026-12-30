package de.acme.speclab.overview.api;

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

    InboxController(InboxService inbox, CurrentPersona persona) {
        this.inbox = inbox;
        this.persona = persona;
    }

    @GetMapping
    List<InboxService.InboxItem> getInbox() {
        return inbox.getInboxFor(persona.get());
    }
}
