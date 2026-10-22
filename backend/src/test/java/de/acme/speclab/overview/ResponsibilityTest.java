package de.acme.speclab.overview;

import de.acme.speclab.overview.application.Responsibility;
import de.acme.speclab.review.ApprovalView;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import static de.acme.speclab.shared.Role.*;
import static de.acme.speclab.shared.Stage.*;
import static org.assertj.core.api.Assertions.assertThat;

class ResponsibilityTest {
    final Responsibility r = new Responsibility();

    @Test void byStage() {
        assertThat(r.responsible(DRAFT, List.of())).containsExactly(RE);
        assertThat(r.responsible(APPROVAL, List.of())).containsExactly(RE, DEV);
        assertThat(r.responsible(APPROVAL, List.of(new ApprovalView(UUID.randomUUID(), "lena", "Lena", "RE", "APPROVED", null, Instant.now()))))
                .containsExactly(DEV);
        assertThat(r.responsible(IMPLEMENTATION, List.of())).containsExactly(DEV);
        assertThat(r.responsible(STAGING, List.of())).containsExactly(QA, RE);
        assertThat(r.responsible(PRODUCTION, List.of())).isEmpty();
    }
}
