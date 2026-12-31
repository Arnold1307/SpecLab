package de.acme.speclab.review.application;

import de.acme.speclab.review.domain.Approval;
import de.acme.speclab.shared.Role;
import io.github.arnold1307.rulewright.ContractAutoConfiguration;
import io.github.arnold1307.rulewright.test.ContractApproval;
import io.github.arnold1307.rulewright.test.ContractTest;
import io.github.arnold1307.rulewright.test.TestValueSource;
import org.springframework.aop.framework.autoproxy.InfrastructureAdvisorAutoProxyCreator;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.List;
import java.util.UUID;

import static de.acme.speclab.shared.Role.*;

@SpringBootTest(classes = {ApprovalPolicyContractTest.Config.class, ApprovalPolicy.class})
class ApprovalPolicyContractTest {

    private static final UUID VERSION_ID = UUID.fromString("00000000-0000-0000-0000-000000000001");

    @TestConfiguration(proxyBeanMethods = false)
    @Import(ContractAutoConfiguration.class)
    static class Config {
        @Bean
        static InfrastructureAdvisorAutoProxyCreator rulewrightAutoProxyCreator() {
            var creator = new InfrastructureAdvisorAutoProxyCreator();
            creator.setProxyTargetClass(true);
            return creator;
        }

        /** Negative example: approves Gate 1 as soon as RE approved without waiting for DEV. */
        @Bean(defaultCandidate = false)
        ApprovalPolicyContract approvesWithSingleRole(ApprovalPolicy delegate) {
            return new ApprovalPolicyContract() {
                @Override
                public ApprovalPolicy.Outcome outcome(List<Approval> approvals) {
                    if (approvals.stream().noneMatch(a -> !a.isApproved())
                            && approvals.stream().anyMatch(a -> a.isApproved() && a.getRole() == RE)) {
                        return ApprovalPolicy.Outcome.APPROVED;
                    }
                    return delegate.outcome(approvals);
                }

                @Override
                public List<Role> missingRoles(List<Approval> approvals) {
                    return delegate.missingRoles(approvals);
                }
            };
        }
    }

    @TestValueSource
    List<Approval> approvals() {
        return List.of(
                Approval.approve(VERSION_ID, "re-1", RE, "ok"),
                Approval.approve(VERSION_ID, "dev-1", DEV, "ok"),
                Approval.requestChanges(VERSION_ID, "re-2", RE, "gap"),
                Approval.requestChanges(VERSION_ID, "dev-2", DEV, "gap"),
                Approval.approve(VERSION_ID, "po-1", PO, "ok"),
                Approval.approve(VERSION_ID, "qa-1", QA, "ok")
        );
    }

    @ContractApproval(ApprovalPolicyContract.class)
    void contractIsApproved() {}

    @ContractTest(value = ApprovalPolicyContract.class, bean = "approvalPolicy")
    void approvalPolicyKeepsContract() {}

    @ContractTest(value = ApprovalPolicyContract.class, bean = "approvesWithSingleRole", expectViolation = true)
    void contractDetectsSingleRoleApproval() {}
}
