package de.acme.speclab.demo.api;

import de.acme.speclab.identity.application.DemoAccountSeeder;
import org.flywaydb.core.Flyway;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/**
 * "Demo zurücksetzen": exists only in the demo profile (elsewhere the route is 404) and requires ADMIN.
 * The clean also drops the Spring Session tables, so every session ends, including the caller's.
 * Only the demo profile sets {@code spring.flyway.clean-disabled: false}.
 */
@RestController
@RequestMapping("/api/demo")
@Profile("demo")
class DemoResetController {
    private final Flyway flyway;
    private final DemoAccountSeeder demoAccounts;

    DemoResetController(Flyway flyway, DemoAccountSeeder demoAccounts) {
        this.flyway = flyway;
        this.demoAccounts = demoAccounts;
    }

    @PostMapping("/reset")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    @PreAuthorize("hasRole('ADMIN')")
    public synchronized void reset() {
        flyway.clean();
        flyway.migrate();
        demoAccounts.seed();
    }
}
