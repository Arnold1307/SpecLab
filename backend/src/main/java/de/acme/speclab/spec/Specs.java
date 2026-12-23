package de.acme.speclab.spec;

import de.acme.speclab.shared.ApiClientContext;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface Specs {
    SpecSummary summary(UUID specVersionId);
    Optional<SpecSummary> latestFor(UUID workItemId);
    List<SpecSummary> versionsOf(UUID workItemId);
    List<SpecProvenance> provenanceOf(UUID workItemId);
    List<SpecQuestionSummary> questionsOf(UUID workItemId);
    /**
     * Anforderungskennung und Version einer Spec-Version, wenn das API-Token sie exportieren darf.
     * Sonst wie beim Export: fremd oder nicht übergabefähig heißt „nicht gefunden“.
     */
    SpecExportRef exportRef(UUID specVersionId, ApiClientContext client);

    /** Spec-Version als Markdown-Text, z. B. für die Wissensbasis. */
    String renderedMarkdown(UUID specVersionId);
}
