package de.acme.speclab.audit.application;

import de.acme.speclab.audit.domain.AuditLogEntry;
import de.acme.speclab.feature.TransitionView;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.spec.SpecSummary;
import java.time.Instant;
import java.util.List;

public record WorkItemTraceView(
        WorkItemView workItem,
        List<SpecSummary> specVersions,
        List<TraceSpecVersion> specProvenance,
        List<TransitionView> transitions,
        List<de.acme.speclab.workshop.DecisionView> workshopDecisions,
        List<de.acme.speclab.workshop.WorkshopExchange> workshopTranscript,
        List<TraceApproval> approvals,
        de.acme.speclab.release.ReleaseSummary release,
        List<AuditLogEntry> auditEvents,
        List<ComplianceGap> gaps,
        String auditHeadHash,
        Instant generatedAt
) {}
