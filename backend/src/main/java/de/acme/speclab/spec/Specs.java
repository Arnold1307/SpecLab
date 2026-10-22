package de.acme.speclab.spec;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface Specs {
    SpecSummary summary(UUID specVersionId);
    Optional<SpecSummary> latestFor(UUID workItemId);
    List<SpecSummary> versionsOf(UUID workItemId);
    List<SpecProvenance> provenanceOf(UUID workItemId);
    List<SpecQuestionSummary> questionsOf(UUID workItemId);
    /** Spec-Version als Markdown-Text, z. B. für die Wissensbasis. */
    String renderedMarkdown(UUID specVersionId);
}
