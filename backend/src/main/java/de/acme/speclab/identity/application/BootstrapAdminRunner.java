package de.acme.speclab.identity.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.shared.Role;
import org.springframework.stereotype.Component;

/**
 * Creates the first admin account from environment variables when no account exists yet.
 * Runs on every start but only acts while the account table is empty, so it is idempotent.
 * Ordered before GoldenPathSeedRunner (@Order 100): the seed creates accounts and project
 * memberships, which must not run before the bootstrap admin's persona exists.
 */
@Component
@Order(50)
public class BootstrapAdminRunner implements ApplicationRunner {
    static final String USERNAME = "SPECLAB_BOOTSTRAP_ADMIN_USERNAME";
    static final String PASSWORD = "SPECLAB_BOOTSTRAP_ADMIN_PASSWORD";
    static final String PERSONA = "SPECLAB_BOOTSTRAP_ADMIN_PERSONA";

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminRunner.class);

    private final AccountService accounts;
    private final Personas personas;
    private final Environment env;

    public BootstrapAdminRunner(AccountService accounts, Personas personas, Environment env) {
        this.accounts = accounts;
        this.personas = personas;
        this.env = env;
    }

    @Override
    public void run(ApplicationArguments args) {
        String username = value(USERNAME);
        if (username == null || accounts.count() > 0) return;

        String password = value(PASSWORD);
        if (password == null) throw missing(PASSWORD);
        String persona = value(PERSONA);
        if (persona == null) throw missing(PERSONA);
        if (password.length() < AccountService.MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException(PASSWORD + " muss mindestens "
                + AccountService.MIN_PASSWORD_LENGTH + " Zeichen haben");
        }
        // A fresh database has no personas: provision the admin's persona so bootstrap works without manual seeding.
        personas.provisionIfAbsent(persona, username, Role.RE, "#4f46e5");
        try {
            accounts.create(username, password, persona, true);
        } catch (InvalidAccountInput e) {
            throw new IllegalStateException(PERSONA + ": " + e.getMessage(), e);
        }
        log.info("Bootstrap-Admin '{}' angelegt (Persona {})", username, persona);
    }

    private String value(String name) {
        String v = env.getProperty(name);
        return v == null || v.isBlank() ? null : v;
    }

    private static IllegalStateException missing(String name) {
        return new IllegalStateException(USERNAME + " ist gesetzt, aber " + name + " fehlt");
    }
}
