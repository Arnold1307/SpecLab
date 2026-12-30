package de.acme.speclab.workflow.domain;

import java.util.List;

// Parsed content of one workflow template JSON document (spec §4.1). Distinct from the
// persisted WorkflowTemplate entity, which only stores the raw JSON string.
public record WorkflowTemplateDefinition(String id, String name, String version, String description,
                                         List<WorkflowStage> stages) {
}
