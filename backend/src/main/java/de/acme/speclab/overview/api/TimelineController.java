package de.acme.speclab.overview.api;

import de.acme.speclab.overview.application.TimelineService;
import de.acme.speclab.shared.WorkItemAccess;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
class TimelineController {
    private final TimelineService timeline;
    private final WorkItemAccess access;

    TimelineController(TimelineService timeline, WorkItemAccess access) {
        this.timeline = timeline;
        this.access = access;
    }

    @GetMapping("/api/work-items/{key}/timeline")
    List<Dtos.TimelineEntry> timeline(@PathVariable String key) {
        access.read(key); // Projektmitgliedschaft prüfen, bevor die Zeitachse gebaut wird
        return timeline.timeline(key);
    }
}
