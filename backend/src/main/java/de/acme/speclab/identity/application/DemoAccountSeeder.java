package de.acme.speclab.identity.application;

import de.acme.speclab.identity.infrastructure.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.modulith.NamedInterface;
import org.springframework.stereotype.Component;
import java.util.List;

/**
 * Demo profile only: creates the demo accounts {@code lena}, {@code tom}, {@code sara} and {@code paul}
 * (username = persona id), all with {@link #DEMO_PASSWORD}; only {@code lena} is admin. Runs at startup
 * and after every demo reset. Idempotent: an account is skipped when its username or persona is already taken.
 * Exposed as a named interface so the demo module's reset can call {@link #seed()}.
 */
@Component
@Profile("demo")
@NamedInterface("demo-accounts")
public class DemoAccountSeeder implements ApplicationRunner {
    public static final String DEMO_PASSWORD = "speclab-demo";
    static final List<String> DEMO_USERS = List.of("lena", "tom", "sara", "paul");
    static final String DEMO_ADMIN = "lena";

    private static final Logger log = LoggerFactory.getLogger(DemoAccountSeeder.class);

    private final AccountService accounts;
    private final AppUserRepository users;

    public DemoAccountSeeder(AccountService accounts, AppUserRepository users) {
        this.accounts = accounts;
        this.users = users;
    }

    @Override
    public void run(ApplicationArguments args) {
        seed();
    }

    public void seed() {
        for (String name : DEMO_USERS) {
            if (users.existsByUsername(name) || users.existsByPersonaId(name)) continue;
            accounts.create(name, DEMO_PASSWORD, name, DEMO_ADMIN.equals(name));
            log.info("Demo-Konto '{}' angelegt", name);
        }
    }
}
