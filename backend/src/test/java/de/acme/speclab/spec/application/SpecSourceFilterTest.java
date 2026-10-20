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
}
