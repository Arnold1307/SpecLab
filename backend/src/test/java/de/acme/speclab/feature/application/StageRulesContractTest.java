package de.acme.speclab.feature.application;

import de.acme.speclab.shared.Role;
import de.acme.speclab.shared.Stage;
import io.github.arnold1307.rulewright.ContractAutoConfiguration;
import io.github.arnold1307.rulewright.test.ContractApproval;
import io.github.arnold1307.rulewright.test.ContractTest;
import io.github.arnold1307.rulewright.test.TestValueSource;
import org.springframework.aop.framework.autoproxy.InfrastructureAdvisorAutoProxyCreator;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

import java.util.Arrays;
import java.util.List;

import static de.acme.speclab.shared.Stage.*;

@SpringBootTest(classes = {StageRulesContractTest.Config.class, StageRules.class})
class StageRulesContractTest {

    @TestConfiguration(proxyBeanMethods = false)
    @Import(ContractAutoConfiguration.class)
    static class Config {
        @Bean
        static InfrastructureAdvisorAutoProxyCreator rulewrightAutoProxyCreator() {
            var creator = new InfrastructureAdvisorAutoProxyCreator();
            creator.setProxyTargetClass(true);
            return creator;
        }

        /** Negative example: allows the PO role to move cards manually. */
        @Bean(defaultCandidate = false)
        StageRulesContract allowsPoMove(StageRules delegate) {
            return (from, to, role, reason) -> {
                if (role == Role.PO) {
                    return;
                }
                delegate.checkManualMove(from, to, role, reason);
            };
        }
    }

    @TestValueSource
    List<Stage> stages() {
        return List.of(DRAFT, APPROVAL, IMPLEMENTATION, DEV_TEST, STAGING, PRODUCTION, APPROVED, ACCEPTED);
    }

    @TestValueSource
    List<String> reasons() {
        return Arrays.asList(null, "", "   ", "Bug gefunden");
    }

    @ContractApproval(StageRulesContract.class)
    void contractIsApproved() {}

    @ContractTest(value = StageRulesContract.class, bean = "stageRules")
    void stageRulesKeepContract() {}

    @ContractTest(value = StageRulesContract.class, bean = "allowsPoMove", expectViolation = true)
    void contractDetectsPoMoveBypass() {}
}
