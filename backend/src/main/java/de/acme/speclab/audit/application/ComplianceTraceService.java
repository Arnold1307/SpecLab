package de.acme.speclab.audit.application;

import de.acme.speclab.audit.domain.AuditLogEntry;
import de.acme.speclab.audit.infrastructure.AuditLogRepository;
import de.acme.speclab.feature.TransitionView;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.SpecSummary;
import de.acme.speclab.spec.Specs;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ComplianceTraceService {

    public static final String GENESIS_HASH = "0000000000000000000000000000000000000000000000000000000000000000";

    private final WorkItems workItems;
    private final Specs specs;
    private final AuditLogRepository auditLogRepository;

    public ComplianceTraceService(WorkItems workItems,
                                  Specs specs,
                                  AuditLogRepository auditLogRepository) {
        this.workItems = workItems;
        this.specs = specs;
        this.auditLogRepository = auditLogRepository;
    }

    public WorkItemTraceView generateTrace(String workItemKey) {
        WorkItemView workItem = workItems.get(workItemKey);
        List<SpecSummary> specVersions = specs.versionsOf(workItem.id());
        List<TransitionView> transitions = workItems.transitions(workItem.id());
        List<AuditLogEntry> auditEvents = auditLogRepository.findByTargetTypeAndTargetIdOrderBySeqAsc(
                "WORK_ITEM", workItem.id().toString());

        List<ComplianceGap> gaps = detectGaps(workItem, specVersions, auditEvents);

        String headHash = auditLogRepository.findTopByOrderBySeqDesc()
                .map(AuditLogEntry::getHash)
                .orElse(GENESIS_HASH);

        return new WorkItemTraceView(
                workItem,
                specVersions,
                transitions,
                auditEvents,
                gaps,
                headHash,
                Instant.now()
        );
    }

    private List<ComplianceGap> detectGaps(WorkItemView workItem,
                                          List<SpecSummary> specVersions,
                                          List<AuditLogEntry> auditEvents) {
        List<ComplianceGap> gaps = new ArrayList<>();

        if (specVersions == null || specVersions.isEmpty()) {
            boolean earlyStage = workItem.stage() == Stage.DRAFT || workItem.stage() == Stage.APPROVAL;
            gaps.add(new ComplianceGap(
                    "GAP_NO_SPEC",
                    "Keine Spezifikationsversion für dieses Work-Item vorhanden.",
                    earlyStage ? "WARNING" : "CRITICAL"
            ));
        } else {
            SpecSummary latest = specVersions.get(specVersions.size() - 1);
            if (latest.changesRequested()) {
                gaps.add(new ComplianceGap(
                        "GAP_CHANGES_REQUESTED",
                        "Änderungsanforderungen an der aktuellen Spezifikation (v" + latest.versionNo() + ") sind noch ungelöst.",
                        "WARNING"
                ));
            }
            if (workItem.stage().isDelivery() && !"APPROVED".equalsIgnoreCase(latest.status())) {
                gaps.add(new ComplianceGap(
                        "GAP_SPEC_UNAPPROVED",
                        "Das Work-Item hat die Freigabestufe passiert (aktuell: " + workItem.stage() + "), die Spezifikation hat jedoch Status '" + latest.status() + "'.",
                        "CRITICAL"
                ));
            }
        }

        // Check audit gate decisions
        AuditLogEntry lastGateDecision = null;
        for (AuditLogEntry entry : auditEvents) {
            if ("GATE_APPROVED".equalsIgnoreCase(entry.getAction()) || "GATE_REJECTED".equalsIgnoreCase(entry.getAction())) {
                lastGateDecision = entry;
            }
        }

        if (lastGateDecision != null && "GATE_REJECTED".equalsIgnoreCase(lastGateDecision.getAction())) {
            gaps.add(new ComplianceGap(
                    "GAP_GATE_REJECTED",
                    "Das letzte dokumentierte Workflow-Gate wurde abgelehnt und bisher nicht erneut freigegeben.",
                    "CRITICAL"
            ));
        }

        if (workItem.stage().isDelivery()) {
            boolean hasApproval = auditEvents.stream()
                    .anyMatch(e -> "GATE_APPROVED".equalsIgnoreCase(e.getAction()));
            if (!hasApproval && gaps.stream().noneMatch(g -> "GAP_SPEC_UNAPPROVED".equals(g.code()))) {
                gaps.add(new ComplianceGap(
                        "GAP_MISSING_APPROVAL",
                        "Work-Item befindet sich in Auslieferung/Umsetzung (" + workItem.stage() + "), aber es liegt kein Audit-Eintrag für eine Gate-Freigabe vor.",
                        "CRITICAL"
                ));
            }
        }

        return gaps;
    }

    public String exportAuditEntriesAsCsv(UUID projectId, String action) {
        List<AuditLogEntry> entries = auditLogRepository.search(projectId, action, Pageable.unpaged()).getContent();
        StringBuilder sb = new StringBuilder();
        sb.append("seq,occurred_at,actor_account_id,actor_kind,project_id,action,target_type,target_id,details,prev_hash,hash\r\n");
        for (AuditLogEntry entry : entries) {
            sb.append(entry.getSeq()).append(",");
            sb.append(escapeCsv(entry.getOccurredAt() != null ? entry.getOccurredAt().toString() : "")).append(",");
            sb.append(escapeCsv(entry.getActorAccountId())).append(",");
            sb.append(escapeCsv(entry.getActorKind() != null ? entry.getActorKind().name() : "")).append(",");
            sb.append(escapeCsv(entry.getProjectId() != null ? entry.getProjectId().toString() : "")).append(",");
            sb.append(escapeCsv(entry.getAction())).append(",");
            sb.append(escapeCsv(entry.getTargetType())).append(",");
            sb.append(escapeCsv(entry.getTargetId())).append(",");
            sb.append(escapeCsv(entry.getDetails())).append(",");
            sb.append(escapeCsv(entry.getPrevHash())).append(",");
            sb.append(escapeCsv(entry.getHash())).append("\r\n");
        }
        return sb.toString();
    }

    public String exportTraceAsMarkdown(String workItemKey) {
        WorkItemTraceView trace = generateTrace(workItemKey);
        StringBuilder sb = new StringBuilder();
        sb.append("# Compliance Trace Report: ").append(trace.workItem().key()).append("\n\n");
        sb.append("- **Titel:** ").append(trace.workItem().title()).append("\n");
        sb.append("- **Status:** ").append(trace.workItem().stage()).append("\n");
        sb.append("- **Projekt-ID:** ").append(trace.workItem().projectId()).append("\n");
        sb.append("- **Erstellt von:** ").append(trace.workItem().createdBy()).append(" am ").append(trace.workItem().createdAt()).append("\n");
        sb.append("- **Erstellt am (Report):** ").append(trace.generatedAt()).append("\n");
        sb.append("- **Kryptografischer Kopf-Hash:** `").append(trace.auditHeadHash()).append("`\n\n");

        sb.append("## Compliance-Gaps (Prüfung)\n");
        if (trace.gaps().isEmpty()) {
            sb.append(" Keine Lücken oder Abweichungen festgestellt.\n\n");
        } else {
            for (ComplianceGap gap : trace.gaps()) {
                sb.append("- [").append(gap.severity()).append("] **").append(gap.code()).append("**: ").append(gap.message()).append("\n");
            }
            sb.append("\n");
        }

        sb.append("## Spezifikationsversionen\n");
        if (trace.specVersions().isEmpty()) {
            sb.append("Keine Versionen dokumentiert.\n\n");
        } else {
            for (SpecSummary s : trace.specVersions()) {
                sb.append("- v").append(s.versionNo()).append(" | Status: ").append(s.status())
                        .append(" | Erstellt: ").append(s.createdAt())
                        .append(" | MR: ").append(s.mergeRequestRef() != null ? s.mergeRequestRef() : "-").append("\n");
            }
            sb.append("\n");
        }

        sb.append("## Audit-Ereignisse (Work Item)\n");
        if (trace.auditEvents().isEmpty()) {
            sb.append("Keine Audit-Einträge erfasst.\n\n");
        } else {
            for (AuditLogEntry e : trace.auditEvents()) {
                sb.append("- #").append(e.getSeq()).append(" [").append(e.getOccurredAt()).append("] ")
                        .append(e.getAction()).append(" durch ").append(e.getActorAccountId())
                        .append(" (Hash: `").append(e.getHash().substring(0, 12)).append("...`)\n");
            }
            sb.append("\n");
        }

        return sb.toString();
    }

    public static String escapeCsv(String value) {
        if (value == null) return "\"\"";
        boolean mustQuote = value.contains(",") || value.contains("\"") || value.contains("\n") || value.contains("\r");
        String escaped = value.replace("\"", "\"\"");
        return mustQuote ? "\"" + escaped + "\"" : escaped;
    }
}
