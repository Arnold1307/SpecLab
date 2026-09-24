package de.acme.speclab.review;

import de.acme.speclab.review.application.ApprovalPolicy;
import de.acme.speclab.review.domain.Approval;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.UUID;
import static de.acme.speclab.review.application.ApprovalPolicy.Outcome.*;
import static de.acme.speclab.shared.Role.*;
import static org.assertj.core.api.Assertions.assertThat;

class ApprovalPolicyTest {
    final ApprovalPolicy policy = new ApprovalPolicy();
    final UUID v = UUID.randomUUID();

    @Test void pendingUntilBothRoles() {
        assertThat(policy.outcome(List.of())).isEqualTo(PENDING);
        assertThat(policy.missingRoles(List.of())).containsExactly(RE, DEV);
        var re = Approval.approve(v, "lena", RE, null);
        assertThat(policy.outcome(List.of(re))).isEqualTo(PENDING);
        assertThat(policy.missingRoles(List.of(re))).containsExactly(DEV);
        assertThat(policy.outcome(List.of(re, Approval.approve(v, "tom", DEV, null)))).isEqualTo(APPROVED);
    }

    @Test void anyChangeRequestWins() {
        assertThat(policy.outcome(List.of(Approval.approve(v, "lena", RE, null),
                Approval.requestChanges(v, "tom", DEV, "Grenze fehlt")))).isEqualTo(CHANGES_REQUESTED);
    }
}
