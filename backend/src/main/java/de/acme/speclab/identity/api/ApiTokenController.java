package de.acme.speclab.identity.api;

import de.acme.speclab.identity.application.ApiTokenService;
import de.acme.speclab.identity.domain.ApiToken;
import de.acme.speclab.persona.PersonaPrincipal;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tokens")
public class ApiTokenController {

    private final ApiTokenService tokenService;

    public ApiTokenController(ApiTokenService tokenService) {
        this.tokenService = tokenService;
    }

    public record CreateTokenRequest(
            @NotBlank String name,
            UUID projectId,
            @NotEmpty Set<String> scopes,
            Instant expiresAt
    ) {}

    public record CreatedTokenResponse(
            UUID id,
            String name,
            String prefix,
            String creatorPersonaId,
            UUID projectId,
            Set<String> scopes,
            Instant createdAt,
            Instant expiresAt,
            String token
    ) {
        public static CreatedTokenResponse of(ApiTokenService.CreatedApiToken created) {
            ApiToken t = created.token();
            return new CreatedTokenResponse(
                    t.getId(),
                    t.getName(),
                    t.getPrefix(),
                    t.getCreatorPersonaId(),
                    t.getProjectId(),
                    t.getScopes(),
                    t.getCreatedAt(),
                    t.getExpiresAt(),
                    created.rawToken()
            );
        }
    }

    public record TokenSummaryResponse(
            UUID id,
            String name,
            String prefix,
            String creatorPersonaId,
            UUID projectId,
            Set<String> scopes,
            Instant createdAt,
            Instant expiresAt,
            Instant lastUsedAt,
            Instant revokedAt
    ) {
        public static TokenSummaryResponse of(ApiToken t) {
            return new TokenSummaryResponse(
                    t.getId(),
                    t.getName(),
                    t.getPrefix(),
                    t.getCreatorPersonaId(),
                    t.getProjectId(),
                    t.getScopes(),
                    t.getCreatedAt(),
                    t.getExpiresAt(),
                    t.getLastUsedAt(),
                    t.getRevokedAt()
            );
        }
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public CreatedTokenResponse createToken(@Valid @RequestBody CreateTokenRequest req,
                                            @AuthenticationPrincipal PersonaPrincipal principal) {
        if (principal == null) {
            throw new AccessDeniedException("Nicht angemeldet");
        }
        var created = tokenService.createToken(
                req.name(),
                principal.personaId(),
                req.projectId(),
                req.scopes(),
                req.expiresAt()
        );
        return CreatedTokenResponse.of(created);
    }

    @GetMapping
    public List<TokenSummaryResponse> listTokens(@AuthenticationPrincipal PersonaPrincipal principal) {
        if (principal == null) {
            throw new AccessDeniedException("Nicht angemeldet");
        }
        return tokenService.listTokensForPersona(principal.personaId()).stream()
                .map(TokenSummaryResponse::of)
                .toList();
    }

    @DeleteMapping("/{tokenId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeToken(@PathVariable UUID tokenId,
                            @AuthenticationPrincipal PersonaPrincipal principal) {
        if (principal == null) {
            throw new AccessDeniedException("Nicht angemeldet");
        }
        boolean isOrgAdmin = (principal instanceof SpeclabPrincipal sp && sp.admin());
        tokenService.revokeToken(tokenId, principal.personaId(), isOrgAdmin);
    }
}
