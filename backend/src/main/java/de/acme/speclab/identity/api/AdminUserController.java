package de.acme.speclab.identity.api;

import de.acme.speclab.identity.application.AccountService;
import de.acme.speclab.identity.application.InvalidAccountInput;
import de.acme.speclab.identity.application.SessionRevocation;
import de.acme.speclab.identity.domain.AppUser;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.*;
import java.util.List;
import java.util.UUID;

/** Account administration. Access is restricted to ROLE_ADMIN by SecurityConfig ({@code /api/admin/**}). */
@RestController
@RequestMapping("/api/admin/users")
public class AdminUserController {
    private final AccountService accounts;
    private final SessionRevocation revocation;

    public AdminUserController(AccountService accounts, SessionRevocation revocation) {
        this.accounts = accounts;
        this.revocation = revocation;
    }

    public record AccountView(UUID id, String username, String personaId, boolean admin, boolean enabled) {
        static AccountView of(AppUser u) {
            return new AccountView(u.getId(), u.getUsername(), u.getPersonaId(), u.isAdmin(), u.isEnabled());
        }
    }
    public record CreateAccountRequest(String username, String password, String personaId, boolean admin) {}
    public record UpdateAccountRequest(Boolean enabled) {}

    @GetMapping
    public List<AccountView> list() {
        return accounts.list().stream().map(AccountView::of).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AccountView create(@RequestBody CreateAccountRequest body) {
        return AccountView.of(accounts.create(body.username(), body.password(), body.personaId(), body.admin()));
    }

    /** Disabling an account also ends all of its sessions. */
    @PatchMapping("/{id}")
    public AccountView update(@PathVariable UUID id, @RequestBody UpdateAccountRequest body) {
        if (body.enabled() == null) throw new InvalidAccountInput("Feld 'enabled' fehlt");
        AppUser user = accounts.setEnabled(id, body.enabled());
        if (!user.isEnabled()) revocation.revokeFor(id);
        return AccountView.of(user);
    }

    @ExceptionHandler(InvalidAccountInput.class)
    ProblemDetail invalid(InvalidAccountInput e) {
        return IdentityProblems.invalidInput(e);
    }
}
