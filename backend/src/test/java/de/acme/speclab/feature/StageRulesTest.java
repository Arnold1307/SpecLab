package de.acme.speclab.feature;

import de.acme.speclab.feature.application.StageRules;
import de.acme.speclab.shared.DomainRuleViolation;
import org.junit.jupiter.api.Test;
import static de.acme.speclab.shared.Role.*;
import static de.acme.speclab.shared.Stage.*;
import static org.assertj.core.api.Assertions.*;

class StageRulesTest {
    final StageRules rules = new StageRules();

    @Test void poMayNotMoveCards() {
        assertThatThrownBy(() -> rules.checkManualMove(IMPLEMENTATION, DEV_TEST, false, null))
            .isInstanceOf(DomainRuleViolation.class).hasMessage("Das Board ist für deine Rolle in diesem Projekt nur lesbar.");
    }
    @Test void approvalOnlyViaSubmit() {
        assertThatThrownBy(() -> rules.checkManualMove(DRAFT, APPROVAL, true, null))
            .hasMessage("In die Freigabe kommt eine Karte nur über „Zur Freigabe einreichen“.");
    }
    @Test void implementationOnlyAfterGate1() {
        assertThatThrownBy(() -> rules.checkManualMove(APPROVAL, IMPLEMENTATION, true, null))
            .hasMessage("Erst nach Freigabe durch RE und Dev möglich.");
        assertThatThrownBy(() -> rules.checkManualMove(DRAFT, DEV_TEST, true, null))
            .hasMessage("Erst nach Freigabe durch RE und Dev möglich.");
    }
    @Test void backToDraftOnlyViaChangesRequested() {
        assertThatThrownBy(() -> rules.checkManualMove(APPROVAL, DRAFT, true, "x"))
            .hasMessage("Zurück in den Entwurf geht es nur über „Änderungen anfordern“ in der Freigabe.");
        assertThatThrownBy(() -> rules.checkManualMove(DEV_TEST, DRAFT, true, "x"))
            .hasMessage("Zurück in den Entwurf geht es nur über „Änderungen anfordern“ in der Freigabe.");
    }
    @Test void stagingAndProductionOnlyViaDeployAndRelease() {
        assertThatThrownBy(() -> rules.checkManualMove(DEV_TEST, STAGING, true, null))
            .hasMessage("Auf Dev-Staging kommt eine Karte nur über „Auf Staging deployen“.");
        assertThatThrownBy(() -> rules.checkManualMove(STAGING, PRODUCTION, true, null))
            .hasMessage("Production erreicht eine Karte nur mit einem Release.");
    }
    @Test void forwardFromImplementationToDevTestIsFree() {
        assertThatCode(() -> rules.checkManualMove(IMPLEMENTATION, DEV_TEST, true, null)).doesNotThrowAnyException();
    }
    @Test void backwardInDeliveryNeedsReason() {
        assertThatThrownBy(() -> rules.checkManualMove(DEV_TEST, IMPLEMENTATION, true, "  "))
            .hasMessage("Bitte einen Grund für den Schritt zurück angeben.");
        assertThatCode(() -> rules.checkManualMove(STAGING, IMPLEMENTATION, true, "Bug gefunden")).doesNotThrowAnyException();
    }
    @Test void sameStageIsRejectedAsNoOp() {
        assertThatThrownBy(() -> rules.checkManualMove(DEV_TEST, DEV_TEST, true, null))
            .hasMessage("Die Karte ist bereits in dieser Spalte.");
    }
}
