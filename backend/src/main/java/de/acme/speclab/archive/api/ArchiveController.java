package de.acme.speclab.archive.api;

import de.acme.speclab.archive.application.ArchiveService;
import de.acme.speclab.persona.CurrentPersona;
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

    ArchiveController(ArchiveService archive, Specs specs, CurrentPersona persona) {
        this.archive = archive;
        this.specs = specs;
        this.persona = persona;
    }

    @PostMapping
    List<ChangelogView> archive(@PathVariable UUID specId, @RequestBody ArchiveRequest request) {
        specs.summary(specId);
        archive.archiveSpec(specId, persona.get().id(), request.summary());
        return archive.changelogFor(specId);
    }

    @GetMapping("/changelog")
    List<ChangelogView> changelog(@PathVariable UUID specId) {
        specs.summary(specId);
        return archive.changelogFor(specId);
    }

    record ArchiveRequest(String summary) {}
}
