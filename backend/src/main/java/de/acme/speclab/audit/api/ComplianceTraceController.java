package de.acme.speclab.audit.api;

import de.acme.speclab.audit.application.ComplianceTraceService;
import de.acme.speclab.audit.application.WorkItemTraceView;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/compliance/trace")
public class ComplianceTraceController {
    private final ComplianceTraceService traces;
    public ComplianceTraceController(ComplianceTraceService traces) { this.traces = traces; }

    @GetMapping("/{key}")
    public WorkItemTraceView trace(@PathVariable String key) { return traces.generateTrace(key); }

    @GetMapping("/{key}/export")
    public ResponseEntity<String> export(@PathVariable String key) {
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/markdown;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"compliance-trace.md\"")
                .body(traces.exportTraceAsMarkdown(key));
    }
}
