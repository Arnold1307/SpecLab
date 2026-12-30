package de.acme.speclab.identity;

import de.acme.speclab.TestcontainersConfig;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.application.InvalidAccountInput;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.identity.infrastructure.PasswordConfig;
import de.acme.speclab.persona.application.PersonaService;
import de.acme.speclab.shared.DomainRuleViolation;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verify;

@DataJpaTest
@Import({TestcontainersConfig.class, AccountService.class, PasswordConfig.class, PersonaService.class})
class AccountServiceTest {
    @Autowired AccountService accounts;
    @Autowired AppUserRepository users;
    @MockitoSpyBean PasswordEncoder encoder;

    @Test void createNormalizesUsername() {
        var user = accounts.create("  Lena.Muster ", "pw-12345678", "lena", false);
        assertThat(user.getUsername()).isEqualTo("lena.muster");
        assertThat(user.getPasswordHash()).isNotEqualTo("pw-12345678").startsWith("$2");
    }

    @Test void duplicateUsernameIsRejected() {
        accounts.create("tom", "pw-12345678", "tom", false);
        assertThatThrownBy(() -> accounts.create("TOM", "pw-12345678", "sara", false))
            .isInstanceOf(DomainRuleViolation.class);
    }

    @Test void duplicatePersonaLinkIsRejected() {
        accounts.create("tom", "pw-12345678", "tom", false);
        assertThatThrownBy(() -> accounts.create("tom2", "pw-12345678", "tom", false))
            .isInstanceOf(DomainRuleViolation.class);
    }

    @Test void unknownPersonaIsRejected() {
        assertThatThrownBy(() -> accounts.create("ghost", "pw-12345678", "nobody", false))
            .isInstanceOf(InvalidAccountInput.class);
    }

    @Test void authenticateFailsIdenticallyForUnknownAndWrongPassword() {
        accounts.create("lena", "pw-12345678", "lena", false);
        assertThat(accounts.authenticate("nobody", "x")).isEmpty();
        assertThat(accounts.authenticate("lena", "wrong")).isEmpty();
        assertThat(accounts.authenticate(" LENA ", "pw-12345678")).isPresent();
    }

    // Timing side channel: unknown and disabled users must pay the same BCrypt cost as a wrong password.
    @Test void unknownUserStillRunsPasswordHashCheck() {
        clearInvocations(encoder);
        assertThat(accounts.authenticate("nobody", "x")).isEmpty();
        verify(encoder).matches(eq("x"), anyString());
    }

    @Test void disabledUserStillRunsPasswordHashCheck() {
        var user = accounts.create("lena", "pw-12345678", "lena", false);
        user.setEnabled(false);
        users.saveAndFlush(user);
        clearInvocations(encoder);
        assertThat(accounts.authenticate("lena", "pw-12345678")).isEmpty();
        verify(encoder).matches(eq("pw-12345678"), anyString());
    }

    @Test void disabledAccountCannotAuthenticate() {
        var user = accounts.create("lena", "pw-12345678", "lena", false);
        user.setEnabled(false);
        users.saveAndFlush(user);
        assertThat(accounts.authenticate("lena", "pw-12345678")).isEmpty();
    }

    @Test void lastEnabledAdminCannotBeDisabled() {
        users.deleteAllInBatch();
        var admin = accounts.create("paul", "pw-12345678", "paul", true);
        var other = accounts.create("tom", "pw-12345678", "tom", false);
        assertThatThrownBy(() -> accounts.setEnabled(admin.getId(), false))
            .isInstanceOf(DomainRuleViolation.class)
            .isNotInstanceOf(InvalidAccountInput.class);
        assertThat(users.findById(admin.getId()).orElseThrow().isEnabled()).isTrue();
        // Non-admins and re-enabling are unaffected.
        assertThat(accounts.setEnabled(other.getId(), false).isEnabled()).isFalse();
        assertThat(accounts.setEnabled(admin.getId(), true).isEnabled()).isTrue();
    }

    @Test void adminCanBeDisabledWhileAnotherEnabledAdminExists() {
        users.deleteAllInBatch();
        var paul = accounts.create("paul", "pw-12345678", "paul", true);
        accounts.create("sara", "pw-12345678", "sara", true);
        assertThat(accounts.setEnabled(paul.getId(), false).isEnabled()).isFalse();
    }

    @Test void countReflectsAccounts() {
        long before = accounts.count();
        accounts.create("paul", "pw-12345678", "paul", true);
        assertThat(accounts.count()).isEqualTo(before + 1);
    }
}
