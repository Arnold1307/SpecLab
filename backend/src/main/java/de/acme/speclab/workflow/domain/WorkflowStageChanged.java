package de.acme.speclab.workflow.domain;

import de.acme.speclab.workflow.domain.WorkflowEvent.TriggeredBy;
import java.util.UUID;

public record WorkflowStageChanged(UUID workflowInstanceId, String toStage, TriggeredBy triggeredBy) {}
