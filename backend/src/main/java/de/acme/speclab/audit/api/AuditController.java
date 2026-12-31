package de.acme.speclab.audit.api;

import de.acme.speclab.audit.application.AuditLogService;
import de.acme.speclab.audit.application.AuditVerificationResult;
import de.acme.speclab.audit.application.ComplianceTraceService;
import de.acme.speclab.audit.domain.AuditLogEntry;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

@RestController
@RequestMapping("/api/audit")
public class AuditController {
    private final AuditLogService audit;
    private final ComplianceTraceService traces;

    public AuditController(AuditLogService audit, ComplianceTraceService traces) {
        this.audit = audit;
        this.traces = traces;
    }

    @GetMapping
    public AuditPageResponse entries(@RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String action, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "25") int size) {
        if (page < 0 || size < 1 || size > 100 || (from != null && to != null && from.isAfter(to))) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Ungültige Seitengröße oder Zeitraum");
        }
        return AuditPageResponse.from(audit.findEntries(projectId, normalize(action), from, to,
                PageRequest.of(page, size)));
    }

    @PostMapping("/verify")
    public AuditVerificationResult verify() { return audit.verifyChain(); }

    @GetMapping("/export/csv")
    public ResponseEntity<String> export(@RequestParam(required = false) UUID projectId,
            @RequestParam(required = false) String action, @RequestParam(required = false) Instant from,
            @RequestParam(required = false) Instant to) {
        if (from != null && to != null && from.isAfter(to)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType("text/csv;charset=UTF-8"))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"audit-log.csv\"")
                .body(traces.exportAuditEntriesAsCsv(projectId, normalize(action), from, to));
    }

    private static String normalize(String action) { return action == null || action.isBlank() ? null : action.trim(); }
}
