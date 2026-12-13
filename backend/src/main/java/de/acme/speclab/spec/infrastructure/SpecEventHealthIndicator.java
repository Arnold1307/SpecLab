package de.acme.speclab.spec.infrastructure;

import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.HealthIndicator;
import org.springframework.stereotype.Component;

/**
 * WS-25 A-4 / T8: Health-Anzeige „sdlcEvents“. Ist company-mcp nicht konfiguriert, meldet der Indikator
 * DOWN mit den Namen der fehlenden Einstellungen (nicht deren Werten). Die Readiness-Probe bleibt davon
 * unberührt, weil der Indikator nicht zur Readiness-Gruppe gehört.
 */
@Component("sdlcEvents")
public class SpecEventHealthIndicator implements HealthIndicator {

    private final SpecEventOutbox outbox;

    public SpecEventHealthIndicator(SpecEventOutbox outbox) {
        this.outbox = outbox;
    }

    @Override
    public Health health() {
        Health.Builder builder = outbox.configured() ? Health.up() : Health.down()
                .withDetail("missing", outbox.missingSettings());
        outbox.countByStatus().forEach(builder::withDetail);
        return builder.build();
    }
}
