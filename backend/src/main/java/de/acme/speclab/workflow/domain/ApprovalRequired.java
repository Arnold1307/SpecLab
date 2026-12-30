package de.acme.speclab.workflow.domain;

import java.util.List;
import java.util.UUID;

public record ApprovalRequired(UUID workflowInstanceId, List<String> personaIds) {}
