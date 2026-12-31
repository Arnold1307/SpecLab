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

    // Q-1: Gate 1 braucht Reviewer und PO; RE und DEV allein reichen nicht.
    @Test void pendingUntilReviewerAndPo() {
        assertThat(policy.outcome(List.of())).isEqualTo(PENDING);
        assertThat(policy.missingRoles(List.of())).containsExactly(REVIEWER, PO);
        var reviewer = Approval.approve(v, "rita", REVIEWER, null);
        assertThat(policy.outcome(List.of(reviewer))).isEqualTo(PENDING);
        assertThat(policy.missingRoles(List.of(reviewer))).containsExactly(PO);
        assertThat(policy.outcome(List.of(reviewer, Approval.approve(v, "paul", PO, null)))).isEqualTo(APPROVED);
    }

    @Test void reAndDevDoNotApprove() {
        var re = Approval.approve(v, "lena", RE, null);
        var dev = Approval.approve(v, "tom", DEV, null);
        assertThat(policy.outcome(List.of(re, dev))).isEqualTo(PENDING);
        assertThat(policy.missingRoles(List.of(re, dev))).containsExactly(REVIEWER, PO);
    }

    @Test void anyChangeRequestWins() {
        assertThat(policy.outcome(List.of(Approval.approve(v, "lena", RE, null),
                Approval.requestChanges(v, "tom", DEV, "Grenze fehlt")))).isEqualTo(CHANGES_REQUESTED);
    }
}
