package de.acme.speclab.spec.application;

import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import static org.assertj.core.api.Assertions.assertThat;

class SpecSourceFilterTest {

    @Test
    void keepsKnownKnowledgeIdsAndCodeRefsOnly() {
        UUID known = UUID.randomUUID();
        List<String> out = SpecSourceFilter.valid(
                List.of("kb:" + known, "kb:" + UUID.randomUUID(), "backend/Foo.java:42", "frei erfunden", "kb:kaputt", " ", "backend/Foo.java:42"),
                Set.of(known));
        assertThat(out).containsExactly("kb:" + known, "backend/Foo.java:42");
    }

    @Test
    void nullAndEmptyInputGiveEmptyList() {
        assertThat(SpecSourceFilter.valid(null, Set.of())).isEmpty();
    }

    @Test
    void sanitizeDropsForeignSourcesAndListsUnsourcedRequirementsAsAssumptions() {
        UUID known = UUID.randomUUID();
        var sourced = new SpecDraft.RequirementDraft("core", "Retry", "Das System SHALL retry.", List.of(),
                List.of("kb:" + known, "kb:" + UUID.randomUUID()));
        var unsourced = new SpecDraft.RequirementDraft("core", "Timeout", "Das System SHALL time out.", List.of(),
                List.of("frei erfunden"));
        SpecDraft out = SpecSourceFilter.sanitize(
                new SpecDraft("w", "x", List.of(sourced, unsourced), "", List.of("t"), List.of()), Set.of(known));
        assertThat(out.requirements().get(0).sources()).containsExactly("kb:" + known);
        assertThat(out.requirements().get(1).sources()).isEmpty();
        assertThat(out.assumptions()).containsExactly("Timeout: Das System SHALL time out.");
    }
}
