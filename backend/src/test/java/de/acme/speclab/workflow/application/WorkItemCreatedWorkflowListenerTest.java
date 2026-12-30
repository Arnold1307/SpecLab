package de.acme.speclab.workflow.application;

import de.acme.speclab.shared.events.WorkItemCreated;
import de.acme.speclab.workflow.domain.WorkflowInstance;
import de.acme.speclab.workflow.infrastructure.WorkflowInstanceRepository;
import de.acme.speclab.workflow.infrastructure.WorkflowTemplateRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkItemCreatedWorkflowListenerTest {

    @Mock private WorkflowQueryService queryService;
    @Mock private WorkflowInstanceRepository instanceRepository;
    @Mock private WorkflowTemplateRepository templateRepository;

    private WorkItemCreatedWorkflowListener listener;

    private final UUID workItemId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        listener = new WorkItemCreatedWorkflowListener(queryService, instanceRepository, templateRepository);
    }

    @Test
    void initializesStandardApprovalTemplateForFeatureCategory() {
        WorkItemCreated event = new WorkItemCreated(workItemId, "PROJ-400", "FEATURE", "lena");
        when(instanceRepository.findByWorkItemId(workItemId)).thenReturn(Optional.empty());
        when(templateRepository.existsByTemplateKey("standard-approval")).thenReturn(true);

        listener.onWorkItemCreated(event);

        verify(queryService).startWorkflow(workItemId, "standard-approval");
    }

    @Test
    void initializesSecurityReviewTemplateForSecurityCategory() {
        WorkItemCreated event = new WorkItemCreated(workItemId, "PROJ-401", "SECURITY", "lena");
        when(instanceRepository.findByWorkItemId(workItemId)).thenReturn(Optional.empty());
        when(templateRepository.existsByTemplateKey("security-review")).thenReturn(true);

        listener.onWorkItemCreated(event);

        verify(queryService).startWorkflow(workItemId, "security-review");
    }

    @Test
    void initializesFastTrackTemplateForBugfixCategory() {
        WorkItemCreated event = new WorkItemCreated(workItemId, "PROJ-402", "BUGFIX", "lena");
        when(instanceRepository.findByWorkItemId(workItemId)).thenReturn(Optional.empty());
        when(templateRepository.existsByTemplateKey("fast-track")).thenReturn(true);

        listener.onWorkItemCreated(event);

        verify(queryService).startWorkflow(workItemId, "fast-track");
    }

    @Test
    void fallsBackToStandardApprovalWhenCategorySpecificTemplateMissing() {
        WorkItemCreated event = new WorkItemCreated(workItemId, "PROJ-403", "SECURITY", "lena");
        when(instanceRepository.findByWorkItemId(workItemId)).thenReturn(Optional.empty());
        when(templateRepository.existsByTemplateKey("security-review")).thenReturn(false);
        when(templateRepository.existsByTemplateKey("standard-approval")).thenReturn(true);

        listener.onWorkItemCreated(event);

        verify(queryService).startWorkflow(workItemId, "standard-approval");
    }

    @Test
    void skipsInitializationWhenWorkflowInstanceAlreadyExists() {
        WorkItemCreated event = new WorkItemCreated(workItemId, "PROJ-404", "FEATURE", "lena");
        WorkflowInstance existing = new WorkflowInstance(
                UUID.randomUUID(), workItemId, UUID.randomUUID(), "draft",
                Instant.now(), Instant.now(), Instant.now()
        );
        when(instanceRepository.findByWorkItemId(workItemId)).thenReturn(Optional.of(existing));

        listener.onWorkItemCreated(event);

        verifyNoInteractions(templateRepository, queryService);
    }

    @Test
    void swallowsExceptionsWhenStartWorkflowFails() {
        WorkItemCreated event = new WorkItemCreated(workItemId, "PROJ-405", "FEATURE", "lena");
        when(instanceRepository.findByWorkItemId(workItemId)).thenReturn(Optional.empty());
        when(templateRepository.existsByTemplateKey("standard-approval")).thenReturn(true);
        doThrow(new RuntimeException("Simulated failure"))
                .when(queryService).startWorkflow(workItemId, "standard-approval");

        assertThatCode(() -> listener.onWorkItemCreated(event)).doesNotThrowAnyException();
    }
}
