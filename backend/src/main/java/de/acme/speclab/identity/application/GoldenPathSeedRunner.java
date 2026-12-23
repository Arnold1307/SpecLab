package de.acme.speclab.identity.application;

import de.acme.speclab.persona.Personas;
import de.acme.speclab.project.ProjectRole;
import de.acme.speclab.project.application.ProjectService;
import de.acme.speclab.shared.Role;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

/**
 * Golden Path (WS-05 T4): legt DEV/PO-Demo-Konten und Projektmitgliedschaften an.
 * Nur unter Profil {@code golden-path}; mit {@code prod} startet AiConfig bereits nicht.
 */
@Component
@Profile("golden-path")
@Order(100)
class GoldenPathSeedRunner implements ApplicationRunner {
    private static final Logger log = LoggerFactory.getLogger(GoldenPathSeedRunner.class);
    private static final UUID DEFAULT_PROJECT = UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final String DEFAULT_PASSWORD = "golden-path-demo";

    private final Personas personas;
    private final AccountService accounts;
    private final ProjectService projects;
    private final Environment env;

    GoldenPathSeedRunner(Personas personas, AccountService accounts, ProjectService projects, Environment env) {
        this.personas = personas;
        this.accounts = accounts;
        this.projects = projects;
        this.env = env;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (env.acceptsProfiles(Profiles.of("prod"))) {
            throw new IllegalStateException("Golden-Path-Seed darf nicht mit Profil 'prod' laufen.");
        }
        if (!env.getProperty("speclab.demo.seed", Boolean.class, false)) {
            log.info("Golden-Path-Seed übersprungen: speclab.demo.seed (SPECLAB_DEMO_SEED) ist nicht gesetzt.");
            return;
        }
        ensureAccount("tom", "Tom", Role.DEV, "#0ea5e9", EnumSet.of(ProjectRole.DEV));
        ensureAccount("paul", "Paul", Role.PO, "#16a34a", EnumSet.of(ProjectRole.PO));
        // Q-1: Gate 1 braucht einen Reviewer (getrennt von RE/DEV) und einen PO.
        ensureAccount("rita", "Rita", Role.REVIEWER, "#7c3aed", EnumSet.of(ProjectRole.REVIEWER));
        // Demo-Admin für Admin-Seiten (Benutzer, Webhooks, Einstellungen, Audit) – nur synthetische Daten.
        ensureAccount("admin", "Admin", Role.RE, "#b91c1c", EnumSet.of(ProjectRole.RE, ProjectRole.PROJECT_ADMIN), true);
        // Persona "1" is the golden-path RE/admin; provision it here too, because bootstrap is skipped
        // once any account exists (e.g. after a previous partial seed run on the same database).
        personas.provisionIfAbsent("1", "Golden Path RE", Role.RE, "#4f46e5");
        ensureMembership("1", EnumSet.of(ProjectRole.RE, ProjectRole.PROJECT_ADMIN));
        log.info("Golden-Path-Seed: Demo-Konten tom/paul/rita/admin und Projektrollen bereit");
    }

    private void ensureAccount(String id, String name, Role role, String color, Set<ProjectRole> projectRoles) {
        ensureAccount(id, name, role, color, projectRoles, false);
    }

    private void ensureAccount(String id, String name, Role role, String color, Set<ProjectRole> projectRoles, boolean admin) {
        personas.provisionIfAbsent(id, name, role, color);
        boolean exists = accounts.list().stream().anyMatch(u -> id.equals(u.getUsername()));
        if (!exists) {
            String password = env.getProperty("SPECLAB_GOLDEN_PATH_DEMO_PASSWORD", DEFAULT_PASSWORD);
            accounts.create(id, password, id, admin);
        }
        ensureMembership(id, projectRoles);
    }

    private void ensureMembership(String personaId, Set<ProjectRole> roles) {
        if (projects.findById(DEFAULT_PROJECT).isEmpty()) {
            throw new IllegalStateException("Standardprojekt fehlt für Golden-Path-Seed");
        }
        projects.addOrUpdateMembership(DEFAULT_PROJECT, personaId, roles, "GOLDEN_PATH");
    }
}
