package de.acme.speclab.feature.application;

import de.acme.speclab.shared.DomainRuleViolation;
import de.acme.speclab.shared.Stage;
import org.springframework.stereotype.Component;
import static de.acme.speclab.shared.Stage.*;

@Component
public class StageRules implements StageRulesContract {
    /** mayMove: die Person hat im Projekt eine Rolle, die Karten verschieben darf (siehe WorkItemAccessService). */
    @Override
    public void checkManualMove(Stage from, Stage to, boolean mayMove, String reason) {
        if (!mayMove) throw new DomainRuleViolation("Das Board ist für deine Rolle in diesem Projekt nur lesbar.");
        if (from == to) throw new DomainRuleViolation("Die Karte ist bereits in dieser Spalte.");
        if (to == APPROVAL) throw new DomainRuleViolation("In die Freigabe kommt eine Karte nur über „Zur Freigabe einreichen“.");
        if (to == DRAFT) throw new DomainRuleViolation("Zurück in den Entwurf geht es nur über „Änderungen anfordern“ in der Freigabe.");
        if (!from.isDelivery()) throw new DomainRuleViolation("Erst nach Freigabe durch RE und Dev möglich.");
        if (to == PRODUCTION) throw new DomainRuleViolation("Production erreicht eine Karte nur mit einem Release.");
        boolean forward = to.ordinal() > from.ordinal();
        if (forward && to == STAGING) throw new DomainRuleViolation("Auf Dev-Staging kommt eine Karte nur über „Auf Staging deployen“.");
        if (!forward && (reason == null || reason.isBlank()))
            throw new DomainRuleViolation("Bitte einen Grund für den Schritt zurück angeben.");
    }
}
