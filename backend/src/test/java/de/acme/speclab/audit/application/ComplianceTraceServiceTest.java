package de.acme.speclab.audit.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.domain.AuditLogEntry;
import de.acme.speclab.audit.infrastructure.AuditLogRepository;
import de.acme.speclab.feature.TransitionView;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.shared.Stage;
import de.acme.speclab.spec.SpecSummary;
import de.acme.speclab.spec.Specs;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

class ComplianceTraceServiceTest {

    private WorkItems workItems;
    private Specs specs;
    private AuditLogRepository auditLogRepository;
    private ComplianceTraceService service;

    private final UUID workItemId = UUID.fromString("00000000-0000-0000-0000-000000000101");
    private final UUID projectId = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @BeforeEach
    void setUp() {
        workItems = mock(WorkItems.class);
        specs = mock(Specs.class);
        auditLogRepository = mock(AuditLogRepository.class);
        var workshop = mock(de.acme.speclab.workshop.WorkshopDecisions.class);
        when(workshop.decisionsFor(any())).thenReturn(List.of(new de.acme.speclab.workshop.DecisionView(
                UUID.randomUUID(), "Ziel", "Entscheidung", "CONFIRMED")));
        service = new ComplianceTraceService(workItems, specs, auditLogRepository, workshop,
                mock(de.acme.speclab.review.Reviews.class), mock(de.acme.speclab.release.Releases.class));
    }

    @Test
    @DisplayName("Compliant work item produces clean trace without gaps and with audit head hash watermark")
    void compliantTraceWithoutGaps() {
        WorkItemView workItem = new WorkItemView(
                workItemId, projectId, "SPEC-101", "FEATURE", "CORE", "HIGH",
                "OAuth2 Login", "Support SSO", "oauth2-login", Stage.IMPLEMENTATION,
                "Bereit", "OPEN", "JIRA", "tom", Instant.now(), Instant.now()
        );
        when(workItems.get("SPEC-101")).thenReturn(workItem);

        SpecSummary spec = new SpecSummary(
                UUID.randomUUID(), workItemId, 1, "APPROVED", false, false, "!42", Instant.now(), null
        );
        when(specs.versionsOf(workItemId)).thenReturn(List.of(spec));
        when(specs.provenanceOf(workItemId)).thenReturn(List.of(new de.acme.speclab.spec.SpecProvenance(
                spec.id(), 1, "tom", "Tom", "# Requirement\nSSO verwenden\n")));
        when(workItems.transitions(workItemId)).thenReturn(List.of(
                new TransitionView(UUID.randomUUID(), Stage.DRAFT, Stage.APPROVAL, "tom", "Start", Instant.now()),
                new TransitionView(UUID.randomUUID(), Stage.APPROVAL, Stage.IMPLEMENTATION, "sara", "Freigabe", Instant.now())
        ));

        AuditLogEntry entry = new AuditLogEntry(
                1L, UUID.randomUUID(), Instant.now(), "sara", ActorKind.USER, projectId,
                "GATE_APPROVED", "WORK_ITEM", workItemId.toString(), "{\"effectiveRoles\":[\"DEV\"],\"requiredRoles\":[\"role:lead-engineer\"],\"gateMet\":true}",
                "0000000000000000000000000000000000000000000000000000000000000000",
                "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2"
        );
        when(auditLogRepository.findByTargetTypeAndTargetIdOrderBySeqAsc("WORK_ITEM", workItemId.toString()))
                .thenReturn(List.of(entry));
        when(auditLogRepository.findTopByOrderBySeqDesc()).thenReturn(Optional.of(entry));

        WorkItemTraceView trace = service.generateTrace("SPEC-101");

        assertThat(trace.workItem().key()).isEqualTo("SPEC-101");
        assertThat(trace.specVersions()).hasSize(1);
        assertThat(trace.transitions()).hasSize(2);
        assertThat(trace.auditEvents()).hasSize(1);
        assertThat(trace.gaps()).isEmpty();
        assertThat(trace.auditHeadHash()).isEqualTo("a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2");
        assertThat(trace.generatedAt()).isNotNull();
    }

    @Test
    @DisplayName("Detects compliance gaps: unapproved spec and gate rejection")
    void detectsGapsInNonCompliantFlow() {
        WorkItemView workItem = new WorkItemView(
                workItemId, projectId, "SPEC-102", "FEATURE", "CORE", "HIGH",
                "Unapproved Item", "desc", "unapproved", Stage.IMPLEMENTATION,
                "", "OPEN", "MANUAL", "tom", Instant.now(), Instant.now()
        );
        when(workItems.get("SPEC-102")).thenReturn(workItem);

        SpecSummary spec = new SpecSummary(
                UUID.randomUUID(), workItemId, 1, "IN_REVIEW", true, false, null, Instant.now(), null
        );
        when(specs.versionsOf(workItemId)).thenReturn(List.of(spec));

        AuditLogEntry rejectEntry = new AuditLogEntry(
                1L, UUID.randomUUID(), Instant.now(), "paul", ActorKind.USER, projectId,
                "GATE_REJECTED", "WORK_ITEM", workItemId.toString(), "{}",
                "0000000000000000000000000000000000000000000000000000000000000000",
                "1111111111111111111111111111111111111111111111111111111111111111"
        );
        when(auditLogRepository.findByTargetTypeAndTargetIdOrderBySeqAsc("WORK_ITEM", workItemId.toString()))
                .thenReturn(List.of(rejectEntry));

        WorkItemTraceView trace = service.generateTrace("SPEC-102");

        assertThat(trace.gaps()).extracting(ComplianceGap::code)
                .contains("GAP_CHANGES_REQUESTED", "GAP_SPEC_UNAPPROVED", "GAP_GATE_REJECTED");
    }

    @Test
    @DisplayName("exportAuditEntriesAsCsv produces valid escaped RFC-4180 CSV")
    void exportAuditEntriesAsCsv() {
        AuditLogEntry entry = new AuditLogEntry(
                1L, UUID.randomUUID(), Instant.parse("2026-10-18T10:00:00Z"), "admin", ActorKind.USER, projectId,
                "AUTH_LOGIN_SUCCESS", "SESSION", "admin", "{\"ip\":\"127.0.0.1\",\"msg\":\"hello, world\"}",
                "0000000000000000000000000000000000000000000000000000000000000000",
                "abcdef123456abcdef123456abcdef123456abcdef123456abcdef123456abcd"
        );
        when(auditLogRepository.search(eq(projectId), any(), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(entry)));

        String csv = service.exportAuditEntriesAsCsv(projectId, null);

        assertThat(csv).startsWith("seq,occurred_at,actor_account_id,actor_kind,project_id,action,target_type,target_id,details,prev_hash,hash\r\n");
        assertThat(csv).contains("1,2026-10-18T10:00:00Z,admin,USER," + projectId + ",AUTH_LOGIN_SUCCESS,SESSION,admin,\"{\"\"ip\"\":\"\"127.0.0.1\"\",\"\"msg\"\":\"\"hello, world\"\"}\"");
    }

    @Test
    @DisplayName("exportTraceAsMarkdown generates readable report with cryptographic watermark")
    void exportTraceAsMarkdown() {
        WorkItemView workItem = new WorkItemView(
                workItemId, projectId, "SPEC-103", "FEATURE", "CORE", "HIGH",
                "Reporting Item", "desc", "reporting", Stage.DRAFT,
                "", "OPEN", "MANUAL", "tom", Instant.now(), Instant.now()
        );
        when(workItems.get("SPEC-103")).thenReturn(workItem);
        when(specs.versionsOf(workItemId)).thenReturn(List.of());
        when(auditLogRepository.findTopByOrderBySeqDesc()).thenReturn(Optional.empty());

        String md = service.exportTraceAsMarkdown("SPEC-103");

        assertThat(md).contains("# Compliance Trace Report: SPEC-103");
        assertThat(md).contains("- **Kryptografischer Kopf-Hash:** `0000000000000000000000000000000000000000000000000000000000000000`");
        assertThat(md).contains("GAP_NO_SPEC");
    }
}
