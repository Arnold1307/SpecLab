package de.acme.speclab.knowledge.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import de.acme.speclab.ai.LlmGateway;
import de.acme.speclab.ai.LlmPurpose;
import de.acme.speclab.ai.LlmRequest;
import de.acme.speclab.ai.ModelChoices;
import de.acme.speclab.ai.ModelRef;
import de.acme.speclab.feature.WorkItemView;
import de.acme.speclab.feature.WorkItems;
import de.acme.speclab.knowledge.domain.KnowledgeKind;
import de.acme.speclab.knowledge.domain.KnowledgeSource;
import de.acme.speclab.knowledge.application.WorkflowProposalService.Draft;
import de.acme.speclab.knowledge.application.WorkflowProposalService.ProposalDraft;
import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.KnowledgeContext;
import de.acme.speclab.workshop.WorkshopDecisions;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class WorkflowProposalServiceTest {

    @Mock WorkItems items;
    @Mock WorkshopDecisions workshop;
    @Mock KnowledgeService knowledge;
    @Mock LlmGateway llm;
    @Mock ModelChoices choices;

    private WorkflowProposalService service;

    private final UUID workItemId = UUID.randomUUID();
    private final UUID projectId = UUID.randomUUID();
    private final ModelRef selected = new ModelRef("anthropic", "claude-sonnet-5");
    private final WorkItemView item = new WorkItemView(workItemId, projectId, "SPEC-7", "FEATURE", null, null,
            "Export", "Beschreibung", null, null, null, null, null, null, null, null);

    @BeforeEach
    void setUp() {
        service = new WorkflowProposalService(items, workshop, knowledge, llm, choices,
                new TransactionTemplate(mock(PlatformTransactionManager.class)));
        org.mockito.Mockito.lenient().when(items.get("SPEC-7")).thenReturn(item);
        org.mockito.Mockito.lenient().when(workshop.transcript(workItemId)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(workshop.decisionsFor(workItemId)).thenReturn(List.of());
        org.mockito.Mockito.lenient().when(knowledge.forProject(projectId, KnowledgeContext.DEFAULT_MAX_CHARS))
                .thenReturn("");
        org.mockito.Mockito.lenient().when(choices.selected("sarah", LlmPurpose.GRILL)).thenReturn(selected);
    }

    @Test
    void persistsValidGlossaryAndDecisionProposalsAsProposals() {
        when(llm.structured(any(LlmRequest.class), eq(Draft.class))).thenReturn(new Draft("Lücke: Export-Format",
                List.of(new ProposalDraft("Export", KnowledgeKind.GLOSSARY, "Datei-Export als CSV"),
                        new ProposalDraft("CSV statt XLSX", KnowledgeKind.DECISION, "Entschieden im Workshop"))));
        KnowledgeSource saved = mock(KnowledgeSource.class);
        when(saved.getId()).thenReturn(UUID.randomUUID());
        when(saved.getTitle()).thenReturn("Export");
        when(saved.getKind()).thenReturn(KnowledgeKind.GLOSSARY);
        when(saved.getContent()).thenReturn("Datei-Export als CSV");
        when(knowledge.propose(eq(projectId), anyString(), any(KnowledgeKind.class), anyString(), eq("sarah"),
                eq(workItemId), isNull())).thenReturn(saved);

        WorkflowProposalService.Result result = service.generate("SPEC-7", "sarah", null);

        assertThat(result.modelRef()).isEqualTo(selected);
        assertThat(result.summary()).isEqualTo("Lücke: Export-Format");
        assertThat(result.proposals()).hasSize(2);
        verify(knowledge, org.mockito.Mockito.times(2)).propose(eq(projectId), anyString(),
                any(KnowledgeKind.class), anyString(), eq("sarah"), eq(workItemId), isNull());
    }

    @Test
    void explicitModelIsValidatedThroughChoices() {
        ModelRef requested = new ModelRef("anthropic", "claude-haiku-5-5");
        when(choices.choose("sarah", LlmPurpose.GRILL, requested)).thenReturn(requested);
        when(llm.structured(any(LlmRequest.class), eq(Draft.class))).thenReturn(new Draft("ok", List.of()));

        WorkflowProposalService.Result result = service.generate("SPEC-7", "sarah", requested);

        assertThat(result.modelRef()).isEqualTo(requested);
        verify(choices).choose("sarah", LlmPurpose.GRILL, requested);
    }

    @Test
    void onlyGlossaryAndDecisionAreAllowed() {
        for (KnowledgeKind kind : List.of(KnowledgeKind.STANDARD, KnowledgeKind.REPO_DOC, KnowledgeKind.SPEC,
                KnowledgeKind.TEXT, KnowledgeKind.FILE)) {
            when(llm.structured(any(LlmRequest.class), eq(Draft.class))).thenReturn(new Draft("s",
                    List.of(new ProposalDraft("T", kind, "x"))));

            assertThatThrownBy(() -> service.generate("SPEC-7", "sarah", null))
                    .as("kind %s", kind)
                    .isInstanceOf(DomainRuleViolation.class);
        }
        verify(knowledge, never()).propose(any(), anyString(), any(), anyString(), anyString(), any(), any());
    }

    @Test
    void moreThanFiveProposalsAreRejectedBeforeAnythingIsSaved() {
        List<ProposalDraft> six = java.util.stream.IntStream.range(0, 6)
                .mapToObj(i -> new ProposalDraft("T" + i, KnowledgeKind.GLOSSARY, "x")).toList();
        when(llm.structured(any(LlmRequest.class), eq(Draft.class))).thenReturn(new Draft("s", six));

        assertThatThrownBy(() -> service.generate("SPEC-7", "sarah", null)).isInstanceOf(DomainRuleViolation.class);
        verify(knowledge, never()).propose(any(), anyString(), any(), anyString(), anyString(), any(), any());
    }

    @Test
    void blankTitleOrContentIsRejected() {
        when(llm.structured(any(LlmRequest.class), eq(Draft.class))).thenReturn(new Draft("s",
                List.of(new ProposalDraft(" ", KnowledgeKind.GLOSSARY, "x"))));
        assertThatThrownBy(() -> service.generate("SPEC-7", "sarah", null)).isInstanceOf(DomainRuleViolation.class);

        when(llm.structured(any(LlmRequest.class), eq(Draft.class))).thenReturn(new Draft("s",
                List.of(new ProposalDraft("T", KnowledgeKind.DECISION, null))));
        assertThatThrownBy(() -> service.generate("SPEC-7", "sarah", null)).isInstanceOf(DomainRuleViolation.class);
    }

    @Test
    void unusableModelAnswerIsRejected() {
        when(llm.structured(any(LlmRequest.class), eq(Draft.class))).thenReturn(null);
        assertThatThrownBy(() -> service.generate("SPEC-7", "sarah", null)).isInstanceOf(DomainRuleViolation.class);

        when(llm.structured(any(LlmRequest.class), eq(Draft.class))).thenReturn(new Draft(null, List.of()));
        assertThatThrownBy(() -> service.generate("SPEC-7", "sarah", null)).isInstanceOf(DomainRuleViolation.class);

        verify(knowledge, never()).propose(any(), anyString(), any(), anyString(), anyString(), any(), any());
    }

    @Test
    void workItemWithoutDescriptionDoesNotLeakTheWordNullIntoThePrompt() {
        WorkItemView bare = new WorkItemView(workItemId, projectId, "SPEC-7", "FEATURE", null, null,
                "Export", null, null, null, null, null, null, null, null, null);
        when(items.get("SPEC-7")).thenReturn(bare);
        when(llm.structured(any(LlmRequest.class), eq(Draft.class))).thenReturn(new Draft("s", List.of()));

        service.generate("SPEC-7", "sarah", null);

        org.mockito.ArgumentCaptor<LlmRequest> captor = org.mockito.ArgumentCaptor.forClass(LlmRequest.class);
        verify(llm).structured(captor.capture(), eq(Draft.class));
        assertThat(captor.getValue().user()).doesNotContain("null").startsWith("Ticket: SPEC-7 Export");
    }

    @Test
    void requestCarriesTheWorkItemAsOriginAndPurposeGrill() {
        when(llm.structured(any(LlmRequest.class), eq(Draft.class))).thenReturn(new Draft("s", List.of()));

        service.generate("SPEC-7", "sarah", null);

        org.mockito.ArgumentCaptor<LlmRequest> captor = org.mockito.ArgumentCaptor.forClass(LlmRequest.class);
        verify(llm).structured(captor.capture(), eq(Draft.class));
        assertThat(captor.getValue().purpose()).isEqualTo(LlmPurpose.GRILL);
        assertThat(captor.getValue().hints()).containsEntry("ticketKey", "SPEC-7");
        assertThat(captor.getValue().user()).contains("SPEC-7").contains("Export");
    }
}
