package de.acme.speclab.overview.api;

import de.acme.speclab.overview.application.TimelineService;
import org.springframework.web.bind.annotation.*;
import java.util.List;

@RestController
class TimelineController {
    private final TimelineService timeline;

    TimelineController(TimelineService timeline) {
        this.timeline = timeline;
    }

    @GetMapping("/api/work-items/{key}/timeline")
    List<Dtos.TimelineEntry> timeline(@PathVariable String key) {
        return timeline.timeline(key);
    }
}
