package de.acme.speclab.audit.api;

import de.acme.speclab.audit.domain.AuditLogEntry;
import java.util.List;
import org.springframework.data.domain.Page;

/** Stable JSON contract for paginated audit entries. */
public record AuditPageResponse(
        List<AuditLogEntry> content,
        long totalElements,
        int totalPages,
        int size,
        int number,
        boolean first,
        boolean last,
        int numberOfElements,
        boolean empty) {

    static AuditPageResponse from(Page<AuditLogEntry> page) {
        return new AuditPageResponse(page.getContent(), page.getTotalElements(), page.getTotalPages(), page.getSize(),
                page.getNumber(), page.isFirst(), page.isLast(), page.getNumberOfElements(), page.isEmpty());
    }
}
