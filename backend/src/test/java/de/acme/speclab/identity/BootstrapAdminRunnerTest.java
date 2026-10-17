package de.acme.speclab.identity;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.application.BootstrapAdminRunner;
import de.acme.speclab.identity.domain.AppUser;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.identity.infrastructure.PasswordConfig;
import de.acme.speclab.persona.Personas;
import de.acme.speclab.persona.application.PersonaService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.Banner;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.MapPropertySource;
import org.springframework.core.env.StandardEnvironment;
import org.springframework.mock.env.MockEnvironment;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Same slice configuration as AccountServiceTest so the context is reused. Each test runs in a
// rolled-back transaction; the table is emptied first so "no accounts exist" holds.
@DataJpaTest
@Import({TestcontainersConfig.class, AccountService.class, PasswordConfig.class, PersonaService.class})
class BootstrapAdminRunnerTest {
    static final String USERNAME = "SPECLAB_BOOTSTRAP_ADMIN_USERNAME";
    static final String PASSWORD = "SPECLAB_BOOTSTRAP_ADMIN_PASSWORD";
    static final String PERSONA = "SPECLAB_BOOTSTRAP_ADMIN_PERSONA";

    @Autowired AccountService accounts;
    @Autowired AppUserRepository users;
    @Autowired Personas personas;

    @BeforeEach
    void noAccounts() {
        users.deleteAllInBatch();
        assertThat(accounts.count()).isZero();
    }

    private void run(MockEnvironment env) throws Exception {
        new BootstrapAdminRunner(accounts, personas, env).run(new DefaultApplicationArguments());
    }

    @Test void bootstrapCreatesAdminWhenNoAccountsExist() throws Exception {
        run(new MockEnvironment()
            .withProperty(USERNAME, "Admin")
            .withProperty(PASSWORD, "bootstrap-pw-1")
            .withProperty(PERSONA, "paul"));

        assertThat(accounts.count()).isEqualTo(1);
        AppUser admin = users.findByUsername("admin").orElseThrow();
        assertThat(admin.isAdmin()).isTrue();
        assertThat(admin.isEnabled()).isTrue();
        assertThat(admin.getPersonaId()).isEqualTo("paul");
        assertThat(accounts.authenticate("admin", "bootstrap-pw-1")).isPresent();
    }

    @Test void bootstrapIsIdempotentWhenAccountsExist() throws Exception {
        accounts.create("lena", "lena-pw-12345", "lena", false);
        run(new MockEnvironment()
            .withProperty(USERNAME, "admin")
            .withProperty(PASSWORD, "bootstrap-pw-1")
            .withProperty(PERSONA, "paul"));

        assertThat(accounts.count()).isEqualTo(1);
        assertThat(users.findByUsername("admin")).isEmpty();
    }

    @Test void bootstrapFailsFastWhenPasswordMissing() {
        assertThatThrownBy(() -> run(new MockEnvironment()
                .withProperty(USERNAME, "admin")
                .withProperty(PERSONA, "paul")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(PASSWORD);
        assertThat(accounts.count()).isZero();
    }

    @Test void bootstrapFailsFastWhenPersonaMissing() {
        assertThatThrownBy(() -> run(new MockEnvironment()
                .withProperty(USERNAME, "admin")
                .withProperty(PASSWORD, "bootstrap-pw-1")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(PERSONA);
        assertThat(accounts.count()).isZero();
    }

    @Test void bootstrapFailsFastWhenPasswordTooShort() {
        assertThatThrownBy(() -> run(new MockEnvironment()
                .withProperty(USERNAME, "admin")
                .withProperty(PASSWORD, "short-pw1")
                .withProperty(PERSONA, "paul")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(PASSWORD);
        assertThat(accounts.count()).isZero();
    }

    @Test void bootstrapDoesNothingWithoutUsername() throws Exception {
        run(new MockEnvironment());
        assertThat(accounts.count()).isZero();
    }

    // ApplicationRunners are invoked by SpringApplication.run, not by a context refresh, so an
    // ApplicationContextRunner would never call the runner. A minimal non-web SpringApplication
    // (no auto-configuration, AccountService stubbed with count 0) exercises the real startup path.
    @Test void startupFailsWhenOnlyUsernameIsSet() {
        // SpringApplication rethrows the runner's exception as is, so startup aborts with it.
        assertThatThrownBy(() -> startMinimalApp(Map.of(USERNAME, "admin")))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining(PASSWORD);
    }

    @Test void startupInDemoProfileIgnoresIncompleteBootstrapConfig() {
        try (ConfigurableApplicationContext ctx = startMinimalApp(Map.of(USERNAME, "admin"), "demo")) {
            assertThat(ctx.getBeansOfType(BootstrapAdminRunner.class)).isEmpty();
        }
    }

    private static ConfigurableApplicationContext startMinimalApp(Map<String, Object> props, String... profiles) {
        StandardEnvironment env = new StandardEnvironment();
        // Isolate from the developer's shell, which may export the bootstrap variables.
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_ENVIRONMENT_PROPERTY_SOURCE_NAME);
        env.getPropertySources().remove(StandardEnvironment.SYSTEM_PROPERTIES_PROPERTY_SOURCE_NAME);
        env.getPropertySources().addFirst(new MapPropertySource("bootstrap-test", props));
        env.setActiveProfiles(profiles);
        SpringApplication app = new SpringApplication(MinimalBootstrapConfig.class);
        app.setWebApplicationType(WebApplicationType.NONE);
        app.setEnvironment(env);
        app.setBannerMode(Banner.Mode.OFF);
        return app.run();
    }

    // Deliberately not @Configuration: a nested @Configuration would replace this test's @DataJpaTest
    // context configuration. A lite configuration class still processes @Import and @Bean.
    @Import(BootstrapAdminRunner.class)
    static class MinimalBootstrapConfig {
        @Bean Personas personas() {
            return Mockito.mock(Personas.class);
        }

        @Bean AccountService accountService() {
            AccountService stub = Mockito.mock(AccountService.class);
            Mockito.when(stub.count()).thenReturn(0L);
            return stub;
        }
    }

    @Test void bootstrapIsInactiveInDemoProfile() {
        Profile profile = BootstrapAdminRunner.class.getAnnotation(Profile.class);
        assertThat(profile).isNotNull();
        assertThat(profile.value()).containsExactly("!demo");
    }
}
