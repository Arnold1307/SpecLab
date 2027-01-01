package de.acme.speclab.identity.application;

import de.acme.speclab.identity.domain.ApiToken;
import de.acme.speclab.identity.domain.AppUser;
import de.acme.speclab.identity.infrastructure.ApiTokenRepository;
import de.acme.speclab.identity.infrastructure.AppUserRepository;
import de.acme.speclab.shared.DomainRuleViolation;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ApiTokenServiceTest {

    @Mock
    private ApiTokenRepository tokenRepository;

    @Mock
    private AppUserRepository users;

    private ApiTokenService service;

    @BeforeEach
    void setUp() {
        service = new ApiTokenService(tokenRepository, users);
    }

    @Test
    void shouldCreateTokenWithValidScopes() {
        when(tokenRepository.save(any(ApiToken.class))).thenAnswer(inv -> inv.getArgument(0));

        var created = service.createToken(
                "CI Token",
                "tom",
                null,
                Set.of("workflow:read", "workflow:trigger"),
                Instant.now().plusSeconds(3600)
        );

        assertThat(created.rawToken()).startsWith("slk_");
        assertThat(created.token().getName()).isEqualTo("CI Token");
        assertThat(created.token().getCreatorPersonaId()).isEqualTo("tom");
        assertThat(created.token().getScopes()).containsExactlyInAnyOrder("workflow:read", "workflow:trigger");
        assertThat(created.token().getPrefix()).isEqualTo(created.rawToken().substring(0, 12));
        assertThat(created.token().getTokenHash()).isEqualTo(ApiTokenService.hashToken(created.rawToken()));
    }

    @Test
    void shouldAcceptSpecWriteScope() {
        when(tokenRepository.save(any(ApiToken.class))).thenAnswer(inv -> inv.getArgument(0));

        var created = service.createToken("Writer", "tom", null, Set.of("spec:read", "spec:write"), null);

        assertThat(created.token().getScopes()).containsExactlyInAnyOrder("spec:read", "spec:write");
    }

    @Test
    void shouldStrictlyProhibitWorkflowApproveScope() {
        assertThatThrownBy(() -> service.createToken(
                "Illegal Token",
                "tom",
                null,
                Set.of("workflow:read", "workflow:approve"),
                null
        ))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("Workflow gates cannot be approved via API tokens.");
    }

    @Test
    void shouldRejectInvalidScope() {
        assertThatThrownBy(() -> service.createToken(
                "Bad Scope Token",
                "tom",
                null,
                Set.of("superadmin:all"),
                null
        ))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("Ungültiger Scope");
    }

    @Test
    void shouldAuthenticateValidTokenAndRecordUsage() {
        String rawToken = "slk_0123456789abcdef0123456789abcdef0123456789abcdef";
        String hash = ApiTokenService.hashToken(rawToken);
        ApiToken token = new ApiToken(
                UUID.randomUUID(),
                "Active Token",
                hash,
                rawToken.substring(0, 12),
                "tom",
                null,
                Set.of("workflow:read"),
                Instant.now().plusSeconds(3600)
        );

        when(tokenRepository.findByTokenHash(hash)).thenReturn(Optional.of(token));
        when(tokenRepository.save(token)).thenReturn(token);

        Optional<ApiToken> authenticated = service.authenticate(rawToken);

        assertThat(authenticated).isPresent();
        assertThat(authenticated.get().getLastUsedAt()).isNotNull();
        verify(tokenRepository).save(token);
    }

    @Test
    void shouldRejectExpiredToken() {
        String rawToken = "slk_0123456789abcdef0123456789abcdef0123456789abcdef";
        String hash = ApiTokenService.hashToken(rawToken);
        ApiToken token = new ApiToken(
                UUID.randomUUID(),
                "Expired Token",
                hash,
                rawToken.substring(0, 12),
                "tom",
                null,
                Set.of("workflow:read"),
                Instant.now().minusSeconds(10) // expired
        );

        when(tokenRepository.findByTokenHash(hash)).thenReturn(Optional.of(token));

        Optional<ApiToken> authenticated = service.authenticate(rawToken);

        assertThat(authenticated).isEmpty();
    }

    @Test
    void shouldRejectTokenWhileCreatorAccountIsDisabled() {
        String rawToken = "slk_0123456789abcdef0123456789abcdef0123456789abcdef";
        String hash = ApiTokenService.hashToken(rawToken);
        ApiToken token = new ApiToken(UUID.randomUUID(), "CI", hash, rawToken.substring(0, 12), "tom", null,
                Set.of("workflow:read"), null);
        AppUser tom = new AppUser("tom", "hash", "tom", false);
        when(tokenRepository.findByTokenHash(hash)).thenReturn(Optional.of(token));
        when(users.findByPersonaId("tom")).thenReturn(Optional.of(tom));

        tom.setEnabled(false);
        assertThat(service.authenticate(rawToken)).isEmpty();

        tom.setEnabled(true);
        assertThat(service.authenticate(rawToken)).isPresent();
    }

    @Test
    void shouldRejectRevokedToken() {
        String rawToken = "slk_0123456789abcdef0123456789abcdef0123456789abcdef";
        String hash = ApiTokenService.hashToken(rawToken);
        ApiToken token = new ApiToken(
                UUID.randomUUID(),
                "Revoked Token",
                hash,
                rawToken.substring(0, 12),
                "tom",
                null,
                Set.of("workflow:read"),
                null
        );
        token.revoke();

        when(tokenRepository.findByTokenHash(hash)).thenReturn(Optional.of(token));

        Optional<ApiToken> authenticated = service.authenticate(rawToken);

        assertThat(authenticated).isEmpty();
    }

    @Test
    void shouldPreventUnauthorizedRevocation() {
        UUID id = UUID.randomUUID();
        ApiToken token = new ApiToken(
                id,
                "User Token",
                "dummyhash",
                "slk_prefix",
                "tom",
                null,
                Set.of("workflow:read"),
                null
        );

        when(tokenRepository.findById(id)).thenReturn(Optional.of(token));

        // lena is not creator and not org admin
        assertThatThrownBy(() -> service.revokeToken(id, "lena", false))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessageContaining("Keine Berechtigung");
    }

    @Test
    void shouldAllowOrgAdminToRevokeAnyToken() {
        UUID id = UUID.randomUUID();
        ApiToken token = new ApiToken(
                id,
                "User Token",
                "dummyhash",
                "slk_prefix",
                "tom",
                null,
                Set.of("workflow:read"),
                null
        );

        when(tokenRepository.findById(id)).thenReturn(Optional.of(token));
        when(tokenRepository.save(token)).thenReturn(token);

        service.revokeToken(id, "lena", true); // org admin

        assertThat(token.isRevoked()).isTrue();
        verify(tokenRepository).save(token);
    }

    @Test
    void specExportTokenWithoutProjectIsRejected() {
        assertThatThrownBy(() -> service.createToken("Export", "tom", null, Set.of("spec:export"), null))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessage("Der Scope spec:export braucht ein Projekt.");
    }

    @Test
    void ideaImportTokenWithoutProjectIsRejected() {
        assertThatThrownBy(() -> service.createToken("Import", "tom", null, Set.of("idea:import"), null))
                .isInstanceOf(DomainRuleViolation.class)
                .hasMessage("Der Scope idea:import braucht ein Projekt.");
    }
}
