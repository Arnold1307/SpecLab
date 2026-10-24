package de.acme.speclab.identity.api;

import de.acme.speclab.audit.ActorKind;
import de.acme.speclab.audit.AuditEvent;
import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.application.AuthProperties;
import de.acme.speclab.identity.application.InvalidAccountInput;
import de.acme.speclab.identity.application.LoginThrottle;
import de.acme.speclab.identity.application.SessionRevocation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.csrf.CsrfAuthenticationStrategy;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.web.ErrorResponseException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Login, current user and setup status. Logout is handled by Spring Security's LogoutFilter (see SecurityConfig). */
@RestController
public class AuthController {
    private final AccountService accounts;
    private final SessionRevocation revocation;
    private final AuthenticationManager authenticationManager;
    private final SecurityContextRepository contextRepository;
    private final CsrfAuthenticationStrategy csrfRotation;
    private final AuthProperties authProperties;
    private final Optional<ClientRegistrationRepository> clientRegistrations;
    private final ApplicationEventPublisher events;
    private final LoginThrottle loginThrottle;
    private final SecurityContextHolderStrategy contextHolder = SecurityContextHolder.getContextHolderStrategy();

    public AuthController(AccountService accounts, SessionRevocation revocation,
                          AuthenticationManager authenticationManager,
                          SecurityContextRepository contextRepository, CsrfTokenRepository csrfTokenRepository,
                          AuthProperties authProperties,
                          Optional<ClientRegistrationRepository> clientRegistrations,
                          ApplicationEventPublisher events, LoginThrottle loginThrottle) {
        this.accounts = accounts;
        this.revocation = revocation;
        this.authenticationManager = authenticationManager;
        this.contextRepository = contextRepository;
        this.csrfRotation = new CsrfAuthenticationStrategy(csrfTokenRepository);
        this.authProperties = authProperties;
        this.clientRegistrations = clientRegistrations;
        this.events = events;
        this.loginThrottle = loginThrottle;
    }

    public record StatusResponse(boolean accountsExist) {}
    public record LoginRequest(String username, String password) {}
    public record MeResponse(String personaId, String username, boolean admin, boolean auditor) {
        static MeResponse of(SpeclabPrincipal p) { return new MeResponse(p.personaId(), p.username(), p.admin(), p.auditor()); }
    }
    public record SsoProviderView(String id, String name, String loginUrl) {}
    public record SsoStatusResponse(boolean localLoginEnabled, List<SsoProviderView> providers) {}

    /** Public. Also materializes the XSRF-TOKEN cookie for the SPA. */
    @GetMapping("/api/auth/status")
    public StatusResponse status(CsrfToken csrf) {
        csrf.getToken();
        return new StatusResponse(accounts.count() > 0);
    }

    @GetMapping("/api/auth/sso/providers")
    public SsoStatusResponse getSsoProviders() {
        List<SsoProviderView> providers = new ArrayList<>();
        clientRegistrations.ifPresent(repo -> {
            if (repo instanceof Iterable<?> iterable) {
                for (Object item : iterable) {
                    if (item instanceof ClientRegistration cr) {
                        providers.add(new SsoProviderView(
                                cr.getRegistrationId(),
                                cr.getClientName() != null ? cr.getClientName() : cr.getRegistrationId(),
                                "/oauth2/authorization/" + cr.getRegistrationId()
                        ));
                    }
                }
            }
        });
        return new SsoStatusResponse(authProperties.isLocalLoginEnabled(), providers);
    }

    @PostMapping("/api/auth/login")
    public MeResponse login(@RequestBody LoginRequest body, HttpServletRequest req, HttpServletResponse res) {
        String throttleKey = loginThrottleKey(req, body.username());
        Optional<Duration> locked = loginThrottle.lockedFor(throttleKey);
        if (locked.isPresent()) {
            // A locked key gets no password check at all, so a correct password does not bypass the lock.
            res.setHeader(HttpHeaders.RETRY_AFTER, String.valueOf(Math.max(1, locked.get().toSeconds())));
            if (events != null) {
                events.publishEvent(new AuditEvent("anonymous", ActorKind.USER, null, "AUTH_LOGIN_FAILURE",
                        "USER", "anonymous", Map.of("reason", "THROTTLED")));
            }
            throw problem(HttpStatus.TOO_MANY_REQUESTS, "Zu viele Anmeldeversuche",
                    "Die Anmeldung ist vorübergehend gesperrt. Bitte später erneut versuchen.");
        }
        Authentication auth;
        try {
            auth = authenticationManager.authenticate(
                UsernamePasswordAuthenticationToken.unauthenticated(body.username(), body.password()));
        } catch (AuthenticationException e) {
            loginThrottle.recordFailure(throttleKey);
            if (events != null) {
                events.publishEvent(new AuditEvent(
                        "anonymous",
                        ActorKind.USER,
                        null,
                        "AUTH_LOGIN_FAILURE",
                        "USER",
                        "anonymous",
                        Map.of("reason", "BAD_CREDENTIALS")
                ));
            }
            // Same body for unknown user, wrong password and disabled account: no account enumeration.
            throw problem(HttpStatus.UNAUTHORIZED, "Anmeldung fehlgeschlagen", "Benutzername oder Passwort ist falsch.");
        }
        loginThrottle.reset(throttleKey);
        SpeclabPrincipal principal = (SpeclabPrincipal) auth.getPrincipal();
        if (!authProperties.isLocalLoginEnabled() && !principal.admin()) {
            if (events != null) {
                events.publishEvent(new AuditEvent(
                        principal.accountId().toString(),
                        ActorKind.USER,
                        null,
                        "AUTH_LOGIN_FAILURE",
                        "USER",
                        principal.accountId().toString(),
                        Map.of("reason", "LOCAL_LOGIN_DISABLED")
                ));
            }
            throw problem(HttpStatus.FORBIDDEN, "Lokale Anmeldung deaktiviert",
                    "Die lokale Anmeldung ist für reguläre Benutzer deaktiviert. Bitte verwende Single Sign-On.");
        }
        if (req.getSession(false) != null) req.changeSessionId(); // session fixation protection
        SecurityContext context = contextHolder.createEmptyContext();
        context.setAuthentication(auth);
        contextHolder.setContext(context);
        contextRepository.saveContext(context, req, res);
        // Invalidate the pre-login CSRF token and issue a fresh XSRF-TOKEN cookie in this response,
        // so the SPA can send its next unsafe request without another round trip.
        csrfRotation.onAuthentication(auth, req, res);
        if (req.getAttribute(CsrfToken.class.getName()) instanceof CsrfToken fresh) fresh.getToken();

        if (events != null) {
            events.publishEvent(new AuditEvent(
                    principal.accountId().toString(),
                    ActorKind.USER,
                    null,
                    "AUTH_LOGIN_SUCCESS",
                    "SESSION",
                    principal.accountId().toString(),
                    Map.of("authSource", "LOCAL")
            ));
        }
        return MeResponse.of(principal);
    }

    /** Public route that answers 401 itself; also materializes the XSRF-TOKEN cookie. */
    @GetMapping("/api/auth/me")
    public MeResponse me(@AuthenticationPrincipal SpeclabPrincipal principal, CsrfToken csrf) {
        csrf.getToken();
        if (principal == null) throw problem(HttpStatus.UNAUTHORIZED, "Nicht angemeldet", "Bitte melde dich an.");
        return MeResponse.of(principal);
    }

    public record PasswordChangeRequest(String currentPassword, String newPassword) {}

    /**
     * Authenticated (covered by {@code /api/**}). Wrong current password or a too-short new one: 400.
     * On success every other session of the account ends; the current one stays signed in.
     */
    @PostMapping("/api/auth/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void changePassword(@AuthenticationPrincipal SpeclabPrincipal principal,
                               @RequestBody PasswordChangeRequest body, HttpServletRequest req) {
        accounts.changePassword(principal.accountId(), body.currentPassword(), body.newPassword());
        // Revoke every other session so a stolen cookie stops working.
        revocation.revokeOthersFor(principal.accountId(), req.getSession(false).getId());
    }

    @ExceptionHandler(InvalidAccountInput.class)
    ProblemDetail invalid(InvalidAccountInput e) {
        return IdentityProblems.invalidInput(e);
    }

    /** Client address plus normalized username: see {@link LoginThrottle} for why the address is part of the key. */
    private static String loginThrottleKey(HttpServletRequest req, String username) {
        String normalized = username == null ? "" : username.strip().toLowerCase(Locale.ROOT);
        return req.getRemoteAddr() + "|" + normalized;
    }

    private static ErrorResponseException problem(HttpStatus status, String title, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setTitle(title);
        return new ErrorResponseException(status, pd, null);
    }
}
