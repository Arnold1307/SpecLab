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
    private final de.acme.speclab.workshop.WorkshopDecisions workshop;
    private final de.acme.speclab.review.Reviews reviews;
    private final de.acme.speclab.release.Releases releases;

    public ComplianceTraceService(WorkItems workItems,
                                  Specs specs,
                                  AuditLogRepository auditLogRepository,
                                  de.acme.speclab.workshop.WorkshopDecisions workshop,
                                  de.acme.speclab.review.Reviews reviews,
                                  de.acme.speclab.release.Releases releases) {
        this.workItems = workItems;
        this.specs = specs;
        this.auditLogRepository = auditLogRepository;
        this.workshop = workshop;
        this.reviews = reviews;
        this.releases = releases;
    }

    public WorkItemTraceView generateTrace(String workItemKey) {
        WorkItemView workItem = workItems.get(workItemKey);
        List<SpecSummary> specVersions = specs.versionsOf(workItem.id());
        List<TransitionView> transitions = workItems.transitions(workItem.id());
        List<AuditLogEntry> auditEvents = auditLogRepository.findByTargetTypeAndTargetIdOrderBySeqAsc(
                "WORK_ITEM", workItem.id().toString());

        List<ComplianceGap> gaps = detectGaps(workItem, specVersions, auditEvents);
        List<TraceSpecVersion> provenance = new ArrayList<>();
        String previousContent = "";
        int previousVersion = 0;
        for (var version : specs.provenanceOf(workItem.id()).stream()
                .sorted(java.util.Comparator.comparingInt(de.acme.speclab.spec.SpecProvenance::versionNo)).toList()) {
            provenance.add(new TraceSpecVersion(version.specVersionId(), version.versionNo(), version.authorPersonaId(),
                    version.authorName(), AuditHasher.sha256Hex(version.content()),
                    TraceContentDiff.between(previousContent, version.content(), previousVersion, version.versionNo())));
            previousContent = version.content();
            previousVersion = version.versionNo();
        }
        if (provenance.stream().anyMatch(v -> v.authorPersonaId() == null) || provenance.size() < specVersions.size()) {
            gaps.add(new ComplianceGap("GAP_SPEC_AUTHOR_UNKNOWN", "Für mindestens eine Spec-Version ist kein Autor dokumentiert.", "WARNING"));
        }
        var decisions = workshop.decisionsFor(workItem.id());
        var approvals = specVersions.stream().flatMap(s -> reviews.approvalsFor(s.id()).stream()
                .map(a -> new TraceApproval(s.id(), s.versionNo(), a))).toList();
        var release = releases.traceSummary(workItem.id()).orElse(null);
        if (decisions.isEmpty()) gaps.add(new ComplianceGap("GAP_NO_WORKSHOP_DECISIONS",
                "Keine Workshop-Entscheidungen dokumentiert.", "WARNING"));
        if (workItem.stage() == Stage.RELEASED && release == null) gaps.add(new ComplianceGap("GAP_NO_RELEASE",
                "Kein Release-Nachweis vorhanden.", "CRITICAL"));

        String headHash = auditLogRepository.findTopByOrderBySeqDesc()
                .map(AuditLogEntry::getHash)
                .orElse(GENESIS_HASH);

        return new WorkItemTraceView(
                workItem,
                specVersions,
                provenance,
                transitions,
                decisions,
                workshop.transcript(workItem.id()),
                approvals,
                release,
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
            SpecSummary latest = specVersions.stream().max(java.util.Comparator.comparingInt(SpecSummary::versionNo)).orElseThrow();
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

        boolean unknownRole = false;
        boolean invalidRole = false;
        for (AuditLogEntry event : auditEvents) {
            if (!"GATE_APPROVED".equals(event.getAction())) continue;
            var details = tools.jackson.databind.json.JsonMapper.builder().build().readTree(event.getDetails());
            if (!details.has("effectiveRoles") || !details.has("requiredRoles")) {
                unknownRole = true;
                continue;
            }
            var roles = new java.util.HashSet<String>();
            details.get("effectiveRoles").forEach(r -> {
                switch (r.asText()) {
                    case "DEV" -> roles.add("role:lead-engineer");
                    case "PO" -> roles.add("role:product-owner");
                    case "REVIEWER" -> roles.add("role:reviewer");
                    case "QA" -> roles.add("role:qa");
                    default -> { }
                }
            });
            boolean matched = false;
            for (var required : details.get("requiredRoles")) if (roles.contains(required.asText())) matched = true;
            if (!matched) invalidRole = true;
        }
        if (unknownRole) gaps.add(new ComplianceGap("GAP_GATE_ROLE_UNKNOWN",
                "Für ältere Gate-Freigaben ist die damalige Projektrolle nicht dokumentiert.", "WARNING"));
        if (invalidRole) gaps.add(new ComplianceGap("GAP_GATE_ROLE_VIOLATION",
                "Eine Gate-Freigabe enthält keine der erforderlichen Projektrollen.", "CRITICAL"));

        return gaps;
    }

    public String exportAuditEntriesAsCsv(UUID projectId, String action) {
        List<AuditLogEntry> entries = auditLogRepository.search(projectId, action, Pageable.unpaged()).getContent();
        return csv(entries);
    }

    public String exportAuditEntriesAsCsv(UUID projectId, String action, Instant from, Instant to) {
        return csv(auditLogRepository.searchPeriod(projectId, action, from, to, Pageable.unpaged()).getContent());
    }

    private String csv(List<AuditLogEntry> entries) {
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

        sb.append("\n## Spec-Autoren und Inhaltsdiffs\n");
        trace.specProvenance().forEach(v -> sb.append("\n### v").append(v.versionNo()).append("\nAutor: ")
                .append(v.authorName() == null ? "nicht dokumentiert" : v.authorName()).append("\nInhalts-Hash: `")
                .append(v.contentHash()).append("`\n\n").append(v.diff().isEmpty() ? "Keine Inhaltsänderungen.\n" : v.diff()).append("\n"));
        sb.append("\n## Workshop-Entscheidungen\n");
        trace.workshopDecisions().forEach(d -> sb.append("- ").append(d.topic()).append(": ").append(d.text()).append("\n"));
        sb.append("\n## Workshop-Fragen und Antworten\n");
        trace.workshopTranscript().forEach(m -> sb.append("- ").append(m.createdAt()).append(" | ")
                .append(m.sender()).append(" | ").append(m.personaName()).append(": ").append(m.content()).append("\n"));
        sb.append("\n## Freigaben je Spec-Version\n");
        trace.approvals().forEach(a -> sb.append("- v").append(a.versionNo()).append(" | ")
                .append(a.approval().personaName()).append(" | ").append(a.approval().role()).append(" | ")
                .append(a.approval().verdict()).append(" | ").append(a.approval().at()).append("\n"));
        sb.append("\n## Release\n");
        sb.append(trace.release() == null ? "Kein Release-Nachweis vorhanden.\n" : trace.release().toString() + "\n");
        sb.append("\n## Stufenhistorie\n");
        trace.transitions().forEach(t -> sb.append("- ").append(t.at()).append(" | ").append(t.from())
                .append(" → ").append(t.to()).append(" | ").append(t.personaId()).append("\n"));
        sb.append("\n## Audit-Ereignisse\n");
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
