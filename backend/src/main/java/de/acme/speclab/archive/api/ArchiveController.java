package de.acme.speclab.archive.api;

import de.acme.speclab.archive.application.ArchiveService;
import de.acme.speclab.persona.CurrentPersona;
import de.acme.speclab.shared.WorkItemAccess;
import de.acme.speclab.spec.Specs;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/specs/{specId}/archive")
class ArchiveController {
    private final ArchiveService archive;
    private final Specs specs;
    private final CurrentPersona persona;
    private final WorkItemAccess access;

    ArchiveController(ArchiveService archive, Specs specs, CurrentPersona persona, WorkItemAccess access) {
        this.access = access;
        this.archive = archive;
        this.specs = specs;
        this.persona = persona;
    }

    @PostMapping
    List<ChangelogView> archive(@PathVariable UUID specId, @RequestBody ArchiveRequest request) {
        access.contribute(specs.summary(specId).workItemId());
        archive.archiveSpec(specId, persona.get().id(), request.summary());
        return archive.changelogFor(specId);
    }

    @GetMapping("/changelog")
    List<ChangelogView> changelog(@PathVariable UUID specId) {
        access.read(specs.summary(specId).workItemId());
        return archive.changelogFor(specId);
    }

    record ArchiveRequest(String summary) {}
}
