package de.acme.speclab.identity.application;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import de.acme.speclab.persona.Personas;
import de.acme.speclab.project.application.ProjectService;
import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.mock.env.MockEnvironment;

/** Demo-Konten entstehen nur mit explizitem Opt-in (SPECLAB_DEMO_SEED=true). */
class GoldenPathSeedRunnerTest {

    @Test
    void seed_is_skipped_without_the_demo_opt_in() throws Exception {
        AccountService accounts = mock(AccountService.class);
        GoldenPathSeedRunner runner = new GoldenPathSeedRunner(
                mock(Personas.class), accounts, mock(ProjectService.class), new MockEnvironment());
        runner.run(mock(ApplicationArguments.class));
        verifyNoInteractions(accounts);
    }
}
